package dev.acedia.mcsrpractice.analysis;

import dev.acedia.mcsrpractice.config.PracticeConfig;
import dev.acedia.mcsrpractice.mixin.MobSpawnerLogicAccessor;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.MobSpawnerBlockEntity;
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
 * - 試すとき: スポナーの 1x1x1 を spawnRange(4) 広げた範囲に同じ種類が maxNearbyEntities(6) 以上いれば、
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
        public final long ms = System.currentTimeMillis();

        /** 緑 = 動いている / 赤 = 周りが満杯で湧かない / 灰 = 遠すぎて止まっている */
        public int color() {
            return !playerInRange ? 0xFF808080 : nearby >= maxNearby ? 0xFFFF4040 : 0xFF40E060;
        }
    }

    public volatile Snapshot current;
    private int cooldown;

    private SpawnerMonitor() {
    }

    /** ServerWorldMixin から毎tick(サーバースレッド) */
    public void onServerTick(ServerWorld world, ServerPlayerEntity player) {
        if (player == null || player.world != world) {
            return;
        }
        if (--cooldown > 0) {
            return;
        }
        cooldown = 2;
        int pcx = player.getBlockPos().getX() >> 4;
        int pcz = player.getBlockPos().getZ() >> 4;
        MobSpawnerBlockEntity best = null;
        double bestD = 24.0D * 24.0D;
        for (int cx = pcx - 1; cx <= pcx + 1; cx++) {
            for (int cz = pcz - 1; cz <= pcz + 1; cz++) {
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
                s.nearby = world.getEntities(type.get(), box, e -> !e.isSpectator()).size();
                if (type.get() == EntityType.BLAZE && r == SpawnSpace.RANGE
                        && PracticeConfig.spawnerMode == PracticeConfig.DisplayLevel.ICON) {
                    s.open = SpawnSpace.measure(world, s.pos);
                }
            }
        }
        current = s;
    }
}
