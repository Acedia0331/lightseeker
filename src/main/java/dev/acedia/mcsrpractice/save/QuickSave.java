package dev.acedia.mcsrpractice.save;

import dev.acedia.mcsrpractice.Lang;
import dev.acedia.mcsrpractice.McsrPracticeClient;
import dev.acedia.mcsrpractice.config.PracticeConfig;
import dev.acedia.mcsrpractice.record.RunRecorder;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.boss.dragon.EnderDragonEntity;
import net.minecraft.entity.boss.dragon.EnderDragonPart;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.packet.s2c.play.HeldItemChangeS2CPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.LiteralText;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraft.world.chunk.WorldChunk;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * ⑦クイックセーブ・ロード。シングルプレイ(内蔵サーバー)専用。すべてサーバースレッドで行う。
 *
 * <pre>
 * セーブするもの:
 * - プレイヤー: ディメンション・位置・向き・速度・落下距離・体力・衝撃吸収・満腹度(隠し満腹度・消耗度)・経験値・
 *   燃焼・空気・ポーション効果・インベントリ・エンダーチェスト・選択スロット・乗っている乗り物
 * - チャンクごとのエンティティ(プレイヤーとドラゴン以外)とブロックエンティティ(チェストの中身など): 丸ごと NBT で(ChunkCopy)。
 *   セーブした時に読み込まれていたチャンクはその時に写す。読み込まれていなかったチャンクは、読み込まれていない間は何も
 *   変わらないので、セーブの後に初めて読み込まれた瞬間に写す
 * - ブロック: セーブの後に変わった場所を「元の状態」で覚えておく(World.setBlockState のフック)
 * - 別のディメンション(設定「別のディメンションも含める」が ON のとき): 同じく、ブロック・チャンクの写し
 * ロードすると、ブロック → チャンクごとのブロックエンティティ・エンティティ → プレイヤー の順に戻す。
 * ロードの時に読み込まれていないチャンクは、次に読み込まれた時に戻す(pending)。
 * 同じセーブに何度でも戻れる(ロード後は、セーブの状態が新しい基準になる)。
 *
 * 戻らないもの: 乱数(交易・ドロップ・スポナーの待ち時間などの乱数の状態)、ドラゴン、ワールドの時刻・天気、
 * 統計・進捗。
 * エンティティは作り直すので UUID が変わる(ピグリンの「誰に怒っているか」などは自分以外への参照が外れることがある)。
 * </pre>
 */
public final class QuickSave {
    public static final QuickSave INSTANCE = new QuickSave();
    /** ブロックの変更をこれ以上覚えない(爆発を繰り返した場合など) */
    private static final int MAX_BLOCKS = 300000;

    private static final class PlayerSnap {
        ServerWorld world;
        double x;
        double y;
        double z;
        float yaw;
        float pitch;
        Vec3d velocity;
        float fallDistance;
        float health;
        float absorption;
        CompoundTag hunger;
        int xpLevel;
        float xpProgress;
        int xpTotal;
        int fire;
        int air;
        List<CompoundTag> effects = new ArrayList<>();
        ListTag inventory;
        ListTag enderChest;
        int selectedSlot;
        /** 乗っていた乗り物(セーブした時の UUID。null = 乗っていない) */
        UUID vehicle;
        CombatSnapshot combat;
    }

    private static final class Snapshot {
        MinecraftServer server;
        PlayerSnap player;
        ServerWorld world;
        final Map<UUID, CombatSnapshot> combat = new HashMap<>();
        /** ピグリンが怒った理由(ロードで UUID が新しくなっても理由を引き継ぐ) */
        Map<UUID, dev.acedia.mcsrpractice.analysis.PiglinMonitor.Cause> piglinCauses = new HashMap<>();
        boolean entitiesSaved, blocksSaved, otherDimsSaved, igtSaved;
        long savedMs = System.currentTimeMillis();
        /** ピグリンと交易した回数(ロードで戻すと、交易品も同じ並びからやり直せる) */
        long barters;
        /** チャンクごとの写し(ワールドごと、ChunkPos.toLong) */
        final Map<ServerWorld, Map<Long, ChunkCopy>> chunks = new IdentityHashMap<>();
        /** ロードの後、見つけたら消すエンティティ(写したチャンクから、読み込まれていない所へ出ていったもの) */
        final Map<ServerWorld, java.util.Set<UUID>> doomed = new IdentityHashMap<>();
    }

    /** チャンクの、セーブした時の中身 */
    private static final class ChunkCopy {
        final List<CompoundTag> entities = new ArrayList<>();
        final Map<BlockPos, CompoundTag> blockEntities = new HashMap<>();
        /** 今このチャンクの分として世界にいるエンティティ(ロードで作り直すと UUID が変わる) */
        final java.util.Set<UUID> live = new java.util.HashSet<>();
        /** ロードした時に読み込まれていなかった: 次に読み込まれた時に戻す */
        boolean pending;
    }

    /** 変わる前の状態 */
    private static final class Original {
        final BlockState state;
        final CompoundTag blockEntity;

        Original(BlockState state, CompoundTag blockEntity) {
            this.state = state;
            this.blockEntity = blockEntity;
        }
    }

    private Snapshot snap;
    /** ワールドごとの、セーブ後に変わったブロックの元の状態 */
    private final Map<World, LinkedHashMap<BlockPos, Original>> changes = new IdentityHashMap<>();
    private int changeCount;
    private boolean overflow;
    private boolean restoring;

    /** ロード直後、ハートの表示を点滅・揺れなしで合わせる(サーバーのスレッドが入れて、HUD の描画が読む) */
    private static volatile float hudHealthTarget = Float.NaN;
    private static volatile long hudResetUntil;

    private QuickSave() {
    }

    // ------------------------------------------------------------ クライアントからの入口

    public static void requestSave(MinecraftServer server, UUID player) {
        server.execute(() -> {
            ServerPlayerEntity p = server.getPlayerManager().getPlayer(player);
            if (p != null) {
                INSTANCE.save(p);
            }
        });
    }

    public static void requestLoad(MinecraftServer server, UUID player) {
        server.execute(() -> {
            ServerPlayerEntity p = server.getPlayerManager().getPlayer(player);
            if (p != null) {
                INSTANCE.load(p);
            }
        });
    }

    /**
     * InGameHud.renderStatusBars の最初に呼ばれる。ロードしてから体力がセーブの値に届くまで(最大2秒)、
     * バニラのハートの点滅(体力が変わったときの白い点滅・減った分の白いハート)を毎フレーム打ち消す。
     * 届いたフレームでもう一度打ち消して終わり。その後の本当の被弾は普通に点滅する。
     */
    public static void settleHearts(net.minecraft.client.gui.hud.InGameHud hud) {
        float target = hudHealthTarget;
        if (Float.isNaN(target)) {
            return;
        }
        net.minecraft.client.MinecraftClient mc = net.minecraft.client.MinecraftClient.getInstance();
        PlayerEntity p = mc.player;
        if (p == null || System.currentTimeMillis() > hudResetUntil) {
            hudHealthTarget = Float.NaN;
            return;
        }
        int now = (int) Math.ceil(p.getHealth());
        dev.acedia.mcsrpractice.mixin.InGameHudAccessor acc = (dev.acedia.mcsrpractice.mixin.InGameHudAccessor) hud;
        acc.mcsrpractice$setRenderHealthValue(now);
        acc.mcsrpractice$setLastHealthValue(now);
        acc.mcsrpractice$setHeartJumpEndTick(0L);
        acc.mcsrpractice$setLastHealthCheckTime(System.nanoTime() / 1000000L); // Util.getMeasuringTimeMs と同じ時計
        p.hurtTime = 0; // 体力が下がる向きのロードで画面が揺れないように
        if (Math.abs(p.getHealth() - target) < 0.01F) {
            hudHealthTarget = Float.NaN;
        }
    }

    // ------------------------------------------------------------ ブロックの変更の記録(World.setBlockState の最初)

    public void onSetBlockState(World world, BlockPos pos) {
        Snapshot sn = snap;
        if (restoring || sn == null || overflow || world.isClient || !sn.blocksSaved || (world != sn.world && !sn.otherDimsSaved) || world.getServer() != sn.server) {
            return;
        }
        LinkedHashMap<BlockPos, Original> map = changes.computeIfAbsent(world, w -> new LinkedHashMap<>());
        if (map.containsKey(pos)) {
            return; // 最初の状態だけ覚える
        }
        if (changeCount >= MAX_BLOCKS) {
            overflow = true;
            return;
        }
        BlockPos key = pos.toImmutable();
        BlockState old = world.getBlockState(key);
        BlockEntity be = world.getBlockEntity(key);
        map.put(key, new Original(old, be == null ? null : be.toTag(new CompoundTag())));
        changeCount++;
    }

    // ------------------------------------------------------------ セーブの後に読み込まれたチャンク・開けたチェスト

    private static boolean covers(Snapshot sn, World w) {
        return w instanceof ServerWorld && w.getServer() == sn.server && (w == sn.world || sn.otherDimsSaved);
    }

    /** WorldChunk.setLoadedToWorld(true) の最初(サーバーのスレッド)。エンティティはまだ世界に入っていない */
    public void onChunkLoaded(WorldChunk chunk) {
        Snapshot sn = snap;
        // ロードの途中に読み込まれたチャンクも、読み込まれていなかった間は変わっていないので写しを取ってよい
        if (sn == null || !covers(sn, chunk.getWorld())) {
            return;
        }
        ServerWorld w = (ServerWorld) chunk.getWorld();
        net.minecraft.util.math.ChunkPos cp = chunk.getPos();
        long key = cp.toLong();
        Map<Long, ChunkCopy> m = sn.chunks.computeIfAbsent(w, k -> new HashMap<>());
        ChunkCopy lc = m.get(key);
        if (lc == null) {
            m.put(key, capture(chunk, sn.entitiesSaved, null));
        } else if (lc.pending) {
            final ChunkCopy pend = lc;
            later(w.getServer(), () -> {
                // 読み込んですぐ外れたチャンクは、次に読み込まれた時まで待つ
                if (snap == sn && pend.pending && w.getChunkManager().getWorldChunk(cp.x, cp.z, false) != null) {
                    Map<UUID, Entity> restored = new HashMap<>();
                    applyCopy(sn, w, cp, pend, restored);
                    dev.acedia.mcsrpractice.analysis.PiglinMonitor.INSTANCE.restoreCauses(sn.piglinCauses, restored);
                }
            });
        }
        java.util.Set<UUID> doom = sn.doomed.get(w);
        if (doom != null && !doom.isEmpty()) {
            later(w.getServer(), () -> {
                WorldChunk c = w.getChunkManager().getWorldChunk(cp.x, cp.z, false);
                if (c == null) {
                    return;
                }
                for (Entity e : entitiesIn(c)) {
                    if (doom.remove(e.getUuid())) {
                        e.remove();
                    }
                }
            });
        }
    }

    /**
     * 後で(次に溜まった仕事を片付けるときに)サーバーのスレッドで動かす。execute はサーバーのスレッドからだとその場で動くので、
     * チャンクを読み込んでいる最中にそのチャンクのエンティティを探して止まってしまう
     */
    private static void later(MinecraftServer server, Runnable r) {
        server.send(new net.minecraft.server.ServerTask(server.getTicks(), r));
    }

    /** チャンクの中身を写す。combat があれば、戦闘の状態(無敵時間など)も覚える */
    private static ChunkCopy capture(WorldChunk chunk, boolean entities, Map<UUID, CombatSnapshot> combat) {
        ChunkCopy lc = new ChunkCopy();
        if (entities) {
            for (net.minecraft.util.collection.TypeFilterableList<Entity> section : chunk.getEntitySectionArray()) {
                for (Entity e : section) {
                    if (!savable(e) || e.hasVehicle()) {
                        continue;
                    }
                    CompoundTag tag = new CompoundTag();
                    if (e.saveToTag(tag)) {
                        lc.entities.add(tag);
                        rememberLive(e, lc.live);
                        if (combat != null) {
                            rememberCombat(e, combat);
                        }
                    }
                }
            }
        }
        // 読み込んだばかりのチャンクのブロックエンティティは、まだ作られずタグのままのものがある
        for (BlockPos pos : chunk.getBlockEntityPositions()) {
            CompoundTag tag = chunk.getPackedBlockEntityTag(pos);
            if (tag != null) {
                lc.blockEntities.put(pos.toImmutable(), tag.copy());
            }
        }
        return lc;
    }

    private static void rememberLive(Entity e, java.util.Set<UUID> live) {
        live.add(e.getUuid());
        for (Entity passenger : e.getPassengerList()) {
            rememberLive(passenger, live);
        }
    }

    /**
     * チャンクの中のエンティティ(プレイヤーとドラゴン以外)。World.getEntities は周りのチャンクも見に行き、
     * 読み込み中のチャンクがあると読み込み終わるまで待つ(戻すのが 1 チャンク 8ms ほどかかっていた原因)ので、
     * チャンクが持っている分だけを見る
     */
    private static List<Entity> entitiesIn(WorldChunk chunk) {
        List<Entity> out = new ArrayList<>();
        for (net.minecraft.util.collection.TypeFilterableList<Entity> section : chunk.getEntitySectionArray()) {
            for (Entity e : section) {
                if (savable(e)) {
                    out.add(e);
                }
            }
        }
        return out;
    }

    /**
     * 写したチャンクを、写しの状態に戻す(読み込まれているときだけ呼ぶ)。作り直したエンティティの数。
     * restored があれば、セーブした時の UUID → 作り直したエンティティ を入れる(乗り物・戦闘の相手のつなぎ直しに使う)
     */
    private int applyCopy(Snapshot sn, ServerWorld w, net.minecraft.util.math.ChunkPos cp, ChunkCopy lc, Map<UUID, Entity> restored) {
        boolean was = restoring;
        restoring = true;
        int n = 0;
        try {
            restoreBlockEntities(w, lc.blockEntities);
            if (sn.entitiesSaved) {
                doom(sn, w, lc);
                WorldChunk chunk = w.getChunkManager().getWorldChunk(cp.x, cp.z, false);
                if (chunk != null) {
                    for (Entity e : entitiesIn(chunk)) {
                        e.remove();
                    }
                }
                for (CompoundTag t : lc.entities) {
                    Entity e = EntityType.loadEntityWithPassengers(t.copy(), w, ent -> {
                        CombatSnapshot state = sn.combat.get(ent.getUuid());
                        if (state != null && ent instanceof net.minecraft.entity.LivingEntity) {
                            state.restore((net.minecraft.entity.LivingEntity) ent);
                        }
                        if (restored != null) {
                            restored.put(ent.getUuid(), ent);
                        }
                        ent.setUuid(UUID.randomUUID());
                        return w.tryLoadEntity(ent) ? ent : null;
                    });
                    if (e != null) {
                        rememberLive(e, lc.live);
                        n++;
                    }
                }
            }
            lc.pending = false;
        } finally {
            restoring = was;
        }
        return n;
    }

    /** このチャンクの分として世界にいるエンティティを消す。読み込まれていない所にいるものは、見つけた時に消す */
    private static void doom(Snapshot sn, ServerWorld w, ChunkCopy lc) {
        for (UUID id : lc.live) {
            Entity e = w.getEntity(id);
            if (e != null) {
                e.remove();
            } else {
                sn.doomed.computeIfAbsent(w, k -> new java.util.HashSet<>()).add(id);
            }
        }
        lc.live.clear();
    }

    // ------------------------------------------------------------ セーブ

    private void save(ServerPlayerEntity p) {
        if (!PracticeConfig.quickSaveEnabled) {
            return;
        }
        if (p.isDead()) {
            p.sendMessage(new LiteralText(Lang.t("§c死んでいる間はセーブできません")), true);
            return;
        }
        try {
            Snapshot s = new Snapshot();
            s.piglinCauses = dev.acedia.mcsrpractice.analysis.PiglinMonitor.INSTANCE.copyCauses();
            s.server = p.getServer();
            s.world = p.getServerWorld();
            s.entitiesSaved = PracticeConfig.qsEntities;
            s.blocksSaved = PracticeConfig.qsBlocks;
            s.otherDimsSaved = PracticeConfig.qsOtherDims;
            s.igtSaved = PracticeConfig.qsRestoreIgt;
            s.player = snapPlayer(p);
            if (p.getRootVehicle() != p) {
                s.player.vehicle = p.getRootVehicle().getUuid();
            }
            s.barters = dev.acedia.mcsrpractice.seed.BarterRandom.index(s.server);
            // 今読み込まれているチャンクを全部写す(これ以外は、セーブの後に初めて読み込まれた時に写す)
            int entityCount = 0;
            int blockEntityCount = 0;
            for (ServerWorld w : s.server.getWorlds()) {
                if (!covers(s, w)) {
                    continue;
                }
                Map<Long, ChunkCopy> m = new HashMap<>();
                for (net.minecraft.server.world.ChunkHolder h
                        : ((dev.acedia.mcsrpractice.mixin.ChunkStorageInvoker) w.getChunkManager().threadedAnvilChunkStorage).mcsrpractice$entryIterator()) {
                    WorldChunk chunk = h.getWorldChunk();
                    if (chunk == null) {
                        continue;
                    }
                    ChunkCopy c = capture(chunk, s.entitiesSaved, s.combat);
                    m.put(chunk.getPos().toLong(), c);
                    entityCount += c.entities.size();
                    blockEntityCount += c.blockEntities.size();
                }
                s.chunks.put(w, m);
            }
            snap = s;
            changes.clear();
            changeCount = 0;
            overflow = false;
            RunRecorder.INSTANCE.serverEvent("quicksave", "", "", "");
            net.minecraft.client.MinecraftClient.getInstance().execute(() -> IgtRestore.onSaved(s.igtSaved));
            p.sendMessage(new LiteralText(Lang.t("§bクイックセーブ §7(エンティティ %s / ブロックエンティティ %s)",
                    entityCount, blockEntityCount)), true);
        } catch (RuntimeException e) {
            McsrPracticeClient.LOGGER.error("Quick save failed", e);
            p.sendMessage(new LiteralText(Lang.t("§cクイックセーブに失敗しました(ログを見てください)")), true);
        }
    }

    private static boolean savable(Entity e) {
        return !(e instanceof PlayerEntity) && !(e instanceof EnderDragonEntity) && !(e instanceof EnderDragonPart);
    }

    private static PlayerSnap snapPlayer(ServerPlayerEntity p) {
        PlayerSnap s = new PlayerSnap();
        s.world = p.getServerWorld();
        s.x = p.getX();
        s.y = p.getY();
        s.z = p.getZ();
        s.yaw = p.yaw;
        s.pitch = p.pitch;
        s.velocity = p.getVelocity();
        s.fallDistance = p.fallDistance;
        s.health = p.getHealth();
        s.absorption = p.getAbsorptionAmount();
        s.hunger = new CompoundTag();
        p.getHungerManager().toTag(s.hunger);
        s.xpLevel = p.experienceLevel;
        s.xpProgress = p.experienceProgress;
        s.xpTotal = p.totalExperience;
        s.fire = p.getFireTicks();
        s.air = p.getAir();
        for (StatusEffectInstance e : p.getStatusEffects()) {
            s.effects.add(e.toTag(new CompoundTag()));
        }
        s.inventory = p.inventory.serialize(new ListTag());
        s.enderChest = p.getEnderChestInventory().getTags();
        s.selectedSlot = p.inventory.selectedSlot;
        s.combat = CombatSnapshot.capture(p);
        return s;
    }

    private static void rememberCombat(Entity e, Map<UUID, CombatSnapshot> saved) {
        if (e instanceof net.minecraft.entity.LivingEntity) saved.put(e.getUuid(), CombatSnapshot.capture((net.minecraft.entity.LivingEntity)e));
        for (Entity passenger : e.getPassengerList()) rememberCombat(passenger, saved);
    }

    // ------------------------------------------------------------ ロード

    private void load(ServerPlayerEntity p) {
        if (!PracticeConfig.quickSaveEnabled) {
            return;
        }
        Snapshot s = snap;
        if (s == null || s.server != p.getServer()) {
            p.sendMessage(new LiteralText(Lang.t("§cこのワールドのクイックセーブがありません")), true);
            return;
        }
        if (p.isDead()) {
            p.sendMessage(new LiteralText(Lang.t("§c死んだ後はリスポーンしてからロードしてください")), true);
            return;
        }
        restoring = true;
        int blocks = 0;
        int entities = 0;
        Map<UUID, Entity> restored = new HashMap<>();
        try {
            // 0. 戻る場所の周り(5 × 5 チャンク)を読み込んでおく(プレイヤーと乗り物、近くのモブをすぐ戻せるように)。
            // ほかの読み込まれていないチャンクは、ここでは読み込まず、次に読み込まれた時に戻す
            int ccx = ((int) Math.floor(s.player.x)) >> 4;
            int ccz = ((int) Math.floor(s.player.z)) >> 4;
            for (int cx = ccx - 2; cx <= ccx + 2; cx++) {
                for (int cz = ccz - 2; cz <= ccz + 2; cz++) {
                    s.player.world.getChunk(cx, cz);
                }
            }
            // 1. ブロック(別のディメンションの分は「別のディメンションも含める」が ON のときだけ)
            for (Map.Entry<World, LinkedHashMap<BlockPos, Original>> en : changes.entrySet()) {
                World w = en.getKey();
                if (w != s.world && !s.otherDimsSaved) {
                    continue;
                }
                for (Map.Entry<BlockPos, Original> b : en.getValue().entrySet()) {
                    restoreBlock(w, b.getKey(), b.getValue().state, b.getValue().blockEntity);
                    blocks++;
                }
            }
            dev.acedia.mcsrpractice.seed.BarterRandom.setIndex(s.server, s.barters);
            // 2. チャンクごとのブロックエンティティ・エンティティ(エンティティは作り直し、UUID は新しくする)
            if (s.entitiesSaved) {
                p.stopRiding();
            }
            for (Map.Entry<ServerWorld, Map<Long, ChunkCopy>> en : new ArrayList<>(s.chunks.entrySet())) {
                ServerWorld w = en.getKey();
                if (!covers(s, w)) {
                    continue;
                }
                for (Map.Entry<Long, ChunkCopy> c : new ArrayList<>(en.getValue().entrySet())) {
                    net.minecraft.util.math.ChunkPos cp = new net.minecraft.util.math.ChunkPos(c.getKey());
                    if (w.getChunkManager().getWorldChunk(cp.x, cp.z, false) != null) {
                        entities += applyCopy(s, w, cp, c.getValue(), restored);
                    } else {
                        if (s.entitiesSaved) {
                            doom(s, w, c.getValue());
                        }
                        c.getValue().pending = true;
                    }
                }
            }
            Entity newVehicle = s.player.vehicle == null ? null : restored.get(s.player.vehicle);
            for (Map.Entry<UUID, Entity> en : restored.entrySet()) {
                CombatSnapshot state = s.combat.get(en.getKey());
                if (state != null) state.restoreReferences((net.minecraft.entity.LivingEntity)en.getValue(), restored, s.server);
            }
            dev.acedia.mcsrpractice.analysis.PiglinMonitor.INSTANCE.restoreCauses(s.piglinCauses, restored);
            // 4. プレイヤー
            restorePlayer(p, s.player, newVehicle);
            s.player.combat.restoreReferences(p, restored, s.server);
            p.networkHandler.sendPacket(new net.minecraft.network.packet.s2c.play.HealthUpdateS2CPacket(p.getHealth(), p.getHungerManager().getFoodLevel(), p.getHungerManager().getSaturationLevel()));
            ClientCombatRestore.send(p, s.player.combat);

            // ロードした状態が新しい基準
            changes.clear();
            changeCount = 0;
            overflow = false;
            dev.acedia.mcsrpractice.state.EyeCertainty.INSTANCE.reset();
            dev.acedia.mcsrpractice.projectile.ProjectileTracker.forgetLastShot();
            RunRecorder.INSTANCE.serverEvent("quickload", "", String.valueOf(blocks), String.valueOf(entities));
            // クライアント: ハートの表示を一瞬で合わせる・SpeedRunIGT のタイマーを戻す
            hudHealthTarget = s.player.health;
            hudResetUntil = System.currentTimeMillis() + 2000L;
            net.minecraft.client.MinecraftClient mc = net.minecraft.client.MinecraftClient.getInstance();
            mc.execute(() -> IgtRestore.onLoaded(mc, s.igtSaved));
            p.sendMessage(new LiteralText(Lang.t("§bクイックロード §7(ブロック %s / エンティティ %s)", blocks, entities)), true);
        } catch (RuntimeException e) {
            McsrPracticeClient.LOGGER.error("Quick load failed", e);
            p.sendMessage(new LiteralText(Lang.t("§cクイックロードに失敗しました(ログを見てください)")), true);
        } finally {
            restoring = false;
        }
    }

    /** ブロックは変わっていないが中身が変わったブロックエンティティを、セーブした中身に戻す */
    private static void restoreBlockEntities(ServerWorld w, Map<BlockPos, CompoundTag> saved) {
        for (Map.Entry<BlockPos, CompoundTag> en : saved.entrySet()) {
            BlockEntity be = w.getBlockEntity(en.getKey());
            if (be == null) {
                continue;
            }
            String id = en.getValue().getString("id");
            if (!id.equals(be.toTag(new CompoundTag()).getString("id"))) {
                continue;
            }
            BlockState st = w.getBlockState(en.getKey());
            be.fromTag(st, en.getValue().copy());
            be.markDirty();
            w.updateListeners(en.getKey(), st, st, 3);
        }
    }

    private static void restoreBlock(World w, BlockPos pos, BlockState state, CompoundTag beTag) {
        // 今あるチェストなどの中身は捨てる(置き換えたときに中身がばらまかれないように)
        BlockEntity cur = w.getBlockEntity(pos);
        if (cur instanceof Inventory) {
            ((Inventory) cur).clear();
        }
        // 2 = クライアントに送る / 16 = 周りの形の更新をしない / 32 = ドロップしない
        w.setBlockState(pos, state, 2 | 16 | 32);
        if (beTag != null) {
            BlockEntity be = w.getBlockEntity(pos);
            if (be != null) {
                be.fromTag(state, beTag.copy());
                be.markDirty();
                w.updateListeners(pos, state, state, 3);
            }
        }
    }

    private static void restorePlayer(ServerPlayerEntity p, PlayerSnap s, Entity vehicle) {
        p.clearActiveItem();
        p.stopRiding();
        if (p.getServerWorld() != s.world) {
            p.teleport(s.world, s.x, s.y, s.z, s.yaw, s.pitch);
        } else {
            p.networkHandler.requestTeleport(s.x, s.y, s.z, s.yaw, s.pitch);
        }
        p.setVelocity(s.velocity);
        p.velocityModified = true;
        p.fallDistance = s.fallDistance;
        p.setHealth(s.health);
        p.setAbsorptionAmount(s.absorption);
        p.getHungerManager().fromTag(s.hunger.copy());
        p.experienceProgress = s.xpProgress;
        p.totalExperience = s.xpTotal;
        p.setExperienceLevel(s.xpLevel); // 経験値バーをクライアントに送り直させる
        p.setFireTicks(s.fire);
        p.setAir(s.air);
        p.clearStatusEffects();
        for (CompoundTag t : s.effects) {
            StatusEffectInstance e = StatusEffectInstance.fromTag(t);
            if (e != null) {
                p.addStatusEffect(e);
            }
        }
        p.inventory.deserialize(s.inventory.copy());
        p.getEnderChestInventory().readTags(s.enderChest.copy());
        p.inventory.selectedSlot = s.selectedSlot;
        p.networkHandler.sendPacket(new HeldItemChangeS2CPacket(s.selectedSlot));
        p.playerScreenHandler.sendContentUpdates();
        p.currentScreenHandler.sendContentUpdates();
        s.combat.restore(p);
        p.hurtTime = 0;
        if (vehicle != null) {
            p.startRiding(vehicle, true);
        }
    }
}
