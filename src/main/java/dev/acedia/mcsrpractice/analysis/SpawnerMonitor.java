package dev.acedia.mcsrpractice.analysis;

import dev.acedia.mcsrpractice.config.PracticeConfig;
import dev.acedia.mcsrpractice.mixin.MobSpawnerLogicAccessor;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.MobSpawnerBlockEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.world.MobSpawnerLogic;
import net.minecraft.world.chunk.WorldChunk;

import java.util.Optional;

/**
 * 近くのスポナーの状態(⑤)。サーバースレッドで読んで、クライアントには写しを渡す。
 *
 * <pre>
 * MobSpawnerLogic.update (1.16.1, サーバー):
 * - プレイヤーが requiredPlayerRange(16) 以内にいないと何もしない(待ち時間も減らない)
 * - spawnDelay が 0 より大きければ 1 減らして終わり。0 になった tick にスポーンを試す
 * - 試すとき: スポナーの 1x1x1 を spawnRange(4) 広げた範囲に同じクラスの mob が maxNearbyEntities(6) 以上いれば、
 *   何も出さずに待ち時間を引き直す(200〜800tick)
 * - spawnCount(4) 回、スポナーの周り(水平 ±4、上下 -1〜+1)に置けるか試す
 * </pre>
 */
public final class SpawnerMonitor {
    public static final SpawnerMonitor INSTANCE = new SpawnerMonitor();

    /** クライアントに渡す写し */
    public static final class Snapshot {
        public BlockPos pos;
        public String entityName = "";
        public int spawnDelay;
        public int minDelay;
        public int maxDelay;
        public int spawnCount;
        public int maxNearby;
        public int nearby;
        public int requiredRange;
        public boolean playerInRange;
        public double distance;
        /** 今ブレイズが湧ける場所の割合(0〜1)。ブレイズ以外は NaN */
        public double open = Double.NaN;
        public ServerWorld world;

        /** 緑 = 動いている / 赤 = 周りが満杯で湧かない / 灰 = 遠すぎて止まっている */
        public int color() {
            return SpawnerRenderer.color(playerInRange, nearby >= maxNearby);
        }
    }

    public volatile Snapshot current;
    private int cooldown;
    /** 表示する距離(ブロック)と、その中を全部見るのに必要なチャンク数 */
    private static final double RANGE = 24.0D;
    private static final int CHUNKS = 2;
    /** mob の種類 → クラス。バニラは種類ではなくクラスで数える(ゾンビなら、ハスクや村人ゾンビも入る) */
    private static final java.util.Map<EntityType<?>, Class<? extends Entity>> CLASSES = new java.util.HashMap<>();

    /** スポナーの周りにいる、湧く mob と同じ仲間の数(MobSpawnerLogic.update の maxNearbyEntities と比べる数) */
    private static int nearby(ServerWorld world, EntityType<?> type, Box box) {
        Class<? extends Entity> kind = CLASSES.get(type);
        if (kind == null) {
            Entity sample = type.create(world);
            if (sample == null) {
                return 0;
            }
            kind = sample.getClass();
            CLASSES.put(type, kind);
        }
        return world.getNonSpectatingEntities(kind, box).size();
    }

    private SpawnerMonitor() {
    }

    /** ServerWorldMixin から毎tick(サーバースレッド) */
    public void onServerTick(ServerWorld world, ServerPlayerEntity player) {
        if (player == null || player.world != world) {
            return;
        }
        if (PracticeConfig.spawnerMode != PracticeConfig.DisplayLevel.ICON) {
            current = null;
            return;
        }
        if (--cooldown > 0) {
            return;
        }
        cooldown = 2;
        int pcx = player.getBlockPos().getX() >> 4;
        int pcz = player.getBlockPos().getZ() >> 4;
        MobSpawnerBlockEntity best = null;
        double bestD = RANGE * RANGE;
        for (int cx = pcx - CHUNKS; cx <= pcx + CHUNKS; cx++) {
            for (int cz = pcz - CHUNKS; cz <= pcz + CHUNKS; cz++) {
                WorldChunk chunk = world.getChunkManager().getWorldChunk(cx, cz, false);
                if (chunk == null) {
                    continue;
                }
                for (BlockEntity be : chunk.getBlockEntities().values()) {
                    if (be instanceof MobSpawnerBlockEntity) {
                        BlockPos bp = be.getPos();
                        double d = player.squaredDistanceTo(bp.getX() + 0.5D, bp.getY() + 0.5D, bp.getZ() + 0.5D);
                        if (d < bestD) {
                            bestD = d;
                            best = (MobSpawnerBlockEntity) be;
                        }
                    }
                }
            }
        }
        if (best == null) {
            current = null;
            return;
        }
        MobSpawnerLogic logic = best.getLogic();
        MobSpawnerLogicAccessor acc = (MobSpawnerLogicAccessor) logic;
        Snapshot s = new Snapshot();
        s.world = world;
        s.pos = best.getPos().toImmutable();
        s.spawnDelay = acc.mcsrpractice$getSpawnDelay();
        s.minDelay = acc.mcsrpractice$getMinSpawnDelay();
        s.maxDelay = acc.mcsrpractice$getMaxSpawnDelay();
        s.spawnCount = acc.mcsrpractice$getSpawnCount();
        s.maxNearby = acc.mcsrpractice$getMaxNearbyEntities();
        s.requiredRange = acc.mcsrpractice$getRequiredPlayerRange();
        s.playerInRange = acc.mcsrpractice$isPlayerInRange();
        s.distance = Math.sqrt(bestD);
        Identifier id = acc.mcsrpractice$getEntityId();
        if (id != null) {
            Optional<EntityType<?>> type = EntityType.get(id.toString());
            if (type.isPresent()) {
                s.entityName = type.get().getName().getString();
                int r = acc.mcsrpractice$getSpawnRange();
                Box box = new Box(s.pos.getX(), s.pos.getY(), s.pos.getZ(),
                        s.pos.getX() + 1, s.pos.getY() + 1, s.pos.getZ() + 1).expand(r);
                s.nearby = nearby(world, type.get(), box);
                if (type.get() == EntityType.BLAZE && r == SpawnSpace.RANGE) {
                    s.open = SpawnSpace.measure(world, s.pos);
                }
            }
        }
        current = s;
    }
}
