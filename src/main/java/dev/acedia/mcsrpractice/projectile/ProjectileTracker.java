package dev.acedia.mcsrpractice.projectile;

import dev.acedia.mcsrpractice.McsrPracticeClient;
import dev.acedia.mcsrpractice.config.PracticeConfig;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.item.BowItem;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.registry.RegistryKey;
import net.minecraft.world.World;
import net.minecraft.server.world.ChunkHolder;
import net.minecraft.server.world.ServerWorld;
import dev.acedia.mcsrpractice.mixin.ServerChunkManagerInvoker;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.LongPredicate;
import java.util.function.Predicate;

/**
 * 統合サーバー側で、プレイヤーが撃った投射物を追跡する。
 * onSpawn / onTick / onCollision はサーバースレッドから呼ばれる。ゲームの挙動は一切変えない(観測だけ)。
 */
public final class ProjectileTracker {
    private static final Map<Integer, InFlight> IN_FLIGHT = new HashMap<>();
    private static volatile ShotResult latest;
    /** 飛行中の弾の確定弾道(不変リストを差し替える) */
    private static volatile List<Flight> flights = Collections.emptyList();
    /** クライアントが直前に表示していた予測 */
    private static volatile Shown shown;
    /** 自分が最後に撃った弾(着弾した後も残す。飛距離の表示用) */
    private static volatile Flight lastShot;
    private static volatile World viewWorld;
    private static volatile long viewEpoch;

    public static void onClientWorld(World world) {
        if (viewWorld != world) { viewWorld = world; viewEpoch++; shown = null; flights = Collections.emptyList(); lastShot = null; }
    }

    private static final long SHOWN_MAX_AGE_MS = 250L;
    private static final long IN_FLIGHT_MAX_AGE_MS = 30L * 60L * 1000L; // パールハングで長く止まることがある
    private static final float[] CROSSBOW_ANGLES = {0.0F, -10.0F, 10.0F};

    private ProjectileTracker() {
    }

    public static ShotResult latest() {
        return latest;
    }

    /** 今いるワールドで、自分が最後に撃った弾。なければ null */
    static Flight lastShot() {
        Flight f = lastShot;
        return f != null && f.epoch == viewEpoch && viewWorld != null && f.world.getRegistryKey() == viewWorld.getRegistryKey() ? f : null;
    }

    /** クイックロードした(サーバースレッド) */
    public static void forgetLastShot() {
        lastShot = null;
    }

    /** 飛行中の弾(着弾したもの・消えたもの・サーバーが止まって更新が途絶えたものは除く) */
    public static List<Flight> activeFlights() {
        List<Flight> all = flights;
        if (all.isEmpty()) {
            return all;
        }
        long now = System.currentTimeMillis();
        List<Flight> out = new ArrayList<>(all.size());
        for (Flight f : all) {
            if (f.epoch == viewEpoch && viewWorld != null && f.world.getRegistryKey() == viewWorld.getRegistryKey() && now - f.lastUpdateMs <= 2000L) {
                out.add(f);
            }
        }
        return out;
    }

    /** クライアントスレッドから: 今表示している予測を預ける(毎tick) */
    public static void publishShown(ProjectileKind kind, List<TrajectoryPath> paths) {
        shown = new Shown(System.currentTimeMillis(), kind, paths);
    }

    /**
     * 撃った瞬間に確定した弾道。弾に実際に乗った初速(乱数込み)から計算しているので、
     * モデル誤差が0なら実際の軌道そのもの。
     */
    public static final class Flight {
        public final int entityId;
        public final ProjectileKind kind;
        public final long startMs;
        public volatile TrajectoryPath path;
        public volatile List<Vec3d> observed = Collections.emptyList();
        public final TrajectoryPath shown;
        final ServerWorld world;
        /** 撃ったときのワールドの時刻(tick) */
        final long worldTime;
        final long epoch;
        public final ThrowerState thrower;
        /** サーバーtickごとに更新 */
        volatile long lastUpdateMs;
        /** パールハング中(エンティティが動かないチャンクで止まっている) */
        public volatile boolean hanging;
        /** 弾の今の位置 */
        public volatile Vec3d currentPos;
        /** 実際に落ちた場所。まだ落ちていなければ null */
        volatile Vec3d landedPos;
        /** 着弾したか、消えた */
        volatile boolean done;

        /** 投げた所からの横方向の飛距離。飛んでいる間は、今の速度のまま飛んで落ちる所まで。落ちる所がなければ NaN */
        double distance() {
            Vec3d to = landedPos != null ? landedPos : path.landingPos();
            if (to == null) {
                return Double.NaN;
            }
            Vec3d from = thrower.feetPos();
            return Math.sqrt((to.x - from.x) * (to.x - from.x) + (to.z - from.z) * (to.z - from.z));
        }

        Flight(int entityId, ProjectileKind kind, long startMs, TrajectoryPath path, ThrowerState thrower, Vec3d pos, ServerWorld world, TrajectoryPath shown) {
            this.world = world;
            this.worldTime = world == null ? 0L : world.getTime();
            this.epoch = viewEpoch;
            this.shown = shown;
            this.observed = Collections.singletonList(pos);
            this.entityId = entityId;
            this.kind = kind;
            this.startMs = startMs;
            this.lastUpdateMs = startMs;
            this.path = path;
            this.thrower = thrower;
            this.currentPos = pos;
        }
    }

    /** パールでテレポートした1秒後の実際の位置(パールクリップの答え合わせ) */
    public static final class ClipOutcome {
        public final long resultCreatedMs;
        public final Vec3d teleport;
        public final Vec3d after;

        ClipOutcome(long resultCreatedMs, Vec3d teleport, Vec3d after) {
            this.resultCreatedMs = resultCreatedMs;
            this.teleport = teleport;
            this.after = after;
        }
    }

    private static volatile ClipOutcome clipOutcome;
    private static PendingClip pendingClip;

    private static final class PendingClip {
        final ServerPlayerEntity player;
        final Vec3d teleport;
        final long resultCreatedMs;
        int ticksLeft = 20;

        PendingClip(ServerPlayerEntity player, Vec3d teleport, long resultCreatedMs) {
            this.player = player;
            this.teleport = teleport;
            this.resultCreatedMs = resultCreatedMs;
        }
    }

    /**
     * エンティティが動くチャンクの一覧(サーバー側で5tickごとに作る)。
     * パールハングの予測に使う。スポーンチャンクなど常に動くチャンクも含まれる
     */
    public static final class TickingSnapshot {
        public final RegistryKey<World> dimension;
        public final LongSet chunks;
        /** プレイヤーのいるチャンクから、動くチャンクが何チャンク先まで続いているか */
        public final int radius;
        public final int playerChunkX;
        public final int playerChunkZ;
        /** 描画距離に関係なく動き続けるチャンクか */
        final LongPredicate always;

        TickingSnapshot(RegistryKey<World> dimension, LongSet chunks, int radius, int playerChunkX, int playerChunkZ, LongPredicate always) {
            this.dimension = dimension;
            this.chunks = chunks;
            this.radius = radius;
            this.playerChunkX = playerChunkX;
            this.playerChunkZ = playerChunkZ;
            this.always = always;
        }

        public boolean isTicking(long chunk) {
            return chunks.contains(chunk);
        }
    }

    private static volatile TickingSnapshot ticking;
    private static final int SCAN_RADIUS = 34;

    public static TickingSnapshot ticking() {
        return ticking;
    }

    /** ServerChunkManager.shouldTickEntity と同じ判定(エンティティが動くチャンクか) */
    public static boolean isEntityTicking(ServerWorld world, long chunk) {
        return ((ServerChunkManagerInvoker) world.getChunkManager())
                .mcsrpractice$isFutureReady(chunk, ChunkHolder::getEntityTickingFuture);
    }

    /** ServerWorld.tick の最後に呼ばれる */
    public static void onServerTick(ServerWorld world) {
        try {
            long now = System.currentTimeMillis();
            // 飛行中の弾の状態(ハングしているか)
            Iterator<Map.Entry<Integer, InFlight>> it = IN_FLIGHT.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<Integer, InFlight> e = it.next();
                InFlight f = e.getValue();
                if (f.entity.world != world) {
                    continue;
                }
                Flight fl = findFlight(e.getKey());
                if (f.entity.removed || f.epoch != viewEpoch) {
                    it.remove();
                    removeFlight(e.getKey());
                    continue;
                }
                if (fl != null) {
                    Vec3d p = f.entity.getPos();
                    fl.currentPos = p;
                    fl.observed = Collections.unmodifiableList(new ArrayList<>(f.points));
                    LongPredicate tick = PracticeConfig.enableHang && f.kind == ProjectileKind.ENDER_PEARL
                            ? c -> isEntityTicking(world, c) : null;
                    fl.path = TrajectorySimulator.simulate(f.kind, world, p, f.entity.getVelocity(), f.entity,
                            TrajectorySimulator.hittableBy(f.entity.getOwner()), tick, PracticeConfig.maxSimTicks, true);
                    fl.hanging = f.kind == ProjectileKind.ENDER_PEARL && !isEntityTicking(world,
                            ChunkPos.toLong(MathHelper.floor(p.x) >> 4, MathHelper.floor(p.z) >> 4));
                    fl.lastUpdateMs = now;
                }
            }

            // パールクリップの答え合わせ(テレポート1秒後の位置)
            PendingClip pc = pendingClip;
            if (pc != null && pc.player.world == world && --pc.ticksLeft <= 0) {
                clipOutcome = new ClipOutcome(pc.resultCreatedMs, pc.teleport, pc.player.getPos());
                pendingClip = null;
            }

            // エンティティが動くチャンクの一覧
            ServerPlayerEntity p = PracticeConfig.enableHang && world.getTime() % 5 == 0
                    ? dev.acedia.mcsrpractice.state.ServerView.host(world) : null;
            if (p != null) {
                int pcx = MathHelper.floor(p.getX()) >> 4;
                int pcz = MathHelper.floor(p.getZ()) >> 4;
                LongSet set = new LongOpenHashSet();
                for (int dx = -SCAN_RADIUS; dx <= SCAN_RADIUS; dx++) {
                    for (int dz = -SCAN_RADIUS; dz <= SCAN_RADIUS; dz++) {
                        long c = ChunkPos.toLong(pcx + dx, pcz + dz);
                        if (isEntityTicking(world, c)) {
                            set.add(c);
                        }
                    }
                }
                int r = -1;
                while (r + 1 <= SCAN_RADIUS && set.contains(ChunkPos.toLong(pcx + r + 1, pcz))) {
                    r++;
                }
                ticking = new TickingSnapshot(world.getRegistryKey(), set, r, pcx, pcz, PearlHang.alwaysTicking(world));
            }
        } catch (Throwable t) {
            McsrPracticeClient.LOGGER.warn("Projectile tracking failed on server tick", t);
        }
    }

    private static Flight findFlight(int id) {
        for (Flight fl : flights) {
            if (fl.entityId == id) {
                return fl;
            }
        }
        return null;
    }

    /** ServerWorld.addEntity の先頭から呼ばれる */
    public static void onSpawn(Entity entity) {
        if (!(entity instanceof ProjectileEntity)) {
            return;
        }
        try {
            ProjectileEntity proj = (ProjectileEntity) entity;
            ProjectileKind kind = ProjectileKind.ofEntity(proj);
            Entity owner = proj.getOwner();
            if (kind == null || !(owner instanceof ServerPlayerEntity)) {
                return;
            }
            Vec3d vel = proj.getVelocity();
            if (vel.lengthSquared() < 1.0E-8) {
                return; // 読み込み直した弾など
            }
            long now = System.currentTimeMillis();
            pruneOld(now);

            ThrowerState thrower = ThrowerState.of(owner, ThrowerState.Source.SERVER);
            Vec3d spawn = proj.getPos();
            int maxTicks = PracticeConfig.maxSimTicks;
            Predicate<Entity> hittable = TrajectorySimulator.hittableBy(owner);

            final ServerWorld sw = proj.world instanceof ServerWorld ? (ServerWorld) proj.world : null;
            LongPredicate tick = sw != null && PracticeConfig.enableHang && kind == ProjectileKind.ENDER_PEARL
                    ? c -> isEntityTicking(sw, c) : null;
            TrajectoryPath model = TrajectorySimulator.simulate(kind, proj.world, spawn, vel, proj, hittable, tick, maxTicks, true);
            Vec3d idealVel = idealVelocity(kind, thrower, (LivingEntity) owner, vel);
            TrajectoryPath ideal = idealVel == null ? null
                    : TrajectorySimulator.simulate(kind, proj.world, spawn, idealVel, proj, hittable, maxTicks, true);

            InFlight f = new InFlight(proj, now, kind, thrower, ideal, model, pickShown(kind, model, now));
            f.points.add(spawn);
            IN_FLIGHT.put(proj.getEntityId(), f);

            List<Flight> next = new ArrayList<>(activeFlights());
            Flight flight = new Flight(proj.getEntityId(), kind, now, model, thrower, spawn, sw, f.shown);
            next.add(flight);
            flights = Collections.unmodifiableList(next);
            // マルチショットは、最初に出る真ん中の1本
            Flight last = lastShot;
            boolean volley = kind == ProjectileKind.CROSSBOW_ARROW && last != null && last.kind == kind && last.world == sw
                    && last.worldTime == flight.worldTime;
            if (sw != null && !volley && dev.acedia.mcsrpractice.state.ServerView.host(sw) == owner) {
                lastShot = flight;
            }
        } catch (Throwable t) {
            McsrPracticeClient.LOGGER.warn("Projectile tracking failed on spawn", t);
        }
    }

    /** 乱数なしの初速。発射時のサーバー側の状態から再計算する */
    private static Vec3d idealVelocity(ProjectileKind kind, ThrowerState t, LivingEntity owner, Vec3d actual) {
        switch (kind) {
            case BOW_ARROW: {
                // onStoppedUsing の中で呼ばれるので、まだ使用中の扱いになっている
                float pull = BowItem.getPullProgress(owner.getItemUseTime());
                return TrajectoryPhysics.fromRotation(t, 0.0F, pull * 3.0F, null, true);
            }
            case CROSSBOW_ARROW: {
                // マルチショットのどの1本かは、実際の向きに一番近いものを選ぶ
                Vec3d best = null;
                double bestD = Double.MAX_VALUE;
                for (float a : CROSSBOW_ANGLES) {
                    Vec3d v = TrajectoryPhysics.crossbow(t, a, kind.speed, null);
                    double d = v.squaredDistanceTo(actual);
                    if (d < bestD) {
                        bestD = d;
                        best = v;
                    }
                }
                return best;
            }
            case FISHING_BOBBER:
                return TrajectoryPhysics.bobber(t, null);
            default:
                return TrajectoryPhysics.fromRotation(t, kind.pitchOffset, kind.speed, null, true);
        }
    }

    private static TrajectoryPath pickShown(ProjectileKind kind, TrajectoryPath model, long now) {
        Shown s = shown;
        if (s == null || now - s.timeMs > SHOWN_MAX_AGE_MS || s.epoch != viewEpoch || !s.kind.samePhysics(kind)) {
            return null;
        }
        TrajectoryPath best = null;
        double bestD = Double.MAX_VALUE;
        for (TrajectoryPath p : s.paths) {
            if (p.landed() && model.landed()) {
                double d = p.endPos.squaredDistanceTo(model.endPos);
                if (d < bestD) {
                    bestD = d;
                    best = p;
                }
            }
        }
        return best != null ? best : s.paths.isEmpty() ? null : s.paths.get(0);
    }

    /** ThrownEntity / PersistentProjectileEntity の tick() の最後(移動後)に呼ばれる */
    public static void onTick(ProjectileEntity proj) {
        InFlight f = IN_FLIGHT.get(proj.getEntityId());
        if (f != null) {
            f.points.add(proj.getPos());
            f.ticks++;
        }
    }

    /** ProjectileEntity.onCollision の先頭(テレポートや刺さる処理より前)に呼ばれる */
    public static void onCollision(ProjectileEntity proj, HitResult hit) {
        // 矢・トライデントは飛んでいる間も毎tick「何にも当たらなかった(MISS)」結果で onCollision を呼ぶので除外する
        if (hit == null || hit.getType() == HitResult.Type.MISS) {
            return;
        }
        InFlight f = IN_FLIGHT.remove(proj.getEntityId());
        Flight shot = findFlight(proj.getEntityId());
        if (f != null && shot != null) {
            // TrajectoryPath.landingPos と同じ(パールはテレポート先、ポーションは割れる位置)
            shot.landedPos = f.kind == ProjectileKind.ENDER_PEARL || f.kind.isPotion() ? proj.getPos() : hit.getPos();
        }
        removeFlight(proj.getEntityId());
        if (f == null) {
            return;
        }
        try {
            Vec3d end = proj.getPos();
            Vec3d hitPos = hit.getPos();
            List<Vec3d> pts = new ArrayList<>(f.points);
            pts.add(hitPos);
            String entityKey = hit instanceof EntityHitResult
                    ? ((EntityHitResult) hit).getEntity().getType().getTranslationKey() : null;
            ShotResult r = new ShotResult(System.currentTimeMillis(), f.kind, f.thrower, end, hitPos, entityKey,
                    f.ticks, pts, f.ideal, f.model, f.shown);
            latest = r;
            if (f.kind == ProjectileKind.ENDER_PEARL && proj.getOwner() instanceof ServerPlayerEntity) {
                ServerPlayerEntity owner = (ServerPlayerEntity) proj.getOwner();
                pendingClip = new PendingClip(owner, end, r.createdMs);
                ThrowerState t = f.thrower;
            }
            if (PracticeConfig.csvLog && dev.acedia.mcsrpractice.DevHooks.logs()) {
                writeCsv(r);
            }
        } catch (Throwable t) {
            McsrPracticeClient.LOGGER.warn("Projectile tracking failed on collision", t);
        }
    }

    private static void removeFlight(int id) {
        List<Flight> cur = flights;
        for (Flight fl : cur) {
            if (fl.entityId == id) {
                fl.done = true;
                List<Flight> next = new ArrayList<>(cur);
                next.remove(fl);
                flights = Collections.unmodifiableList(next);
                return;
            }
        }
    }

    private static void pruneOld(long now) {
        Iterator<Map.Entry<Integer, InFlight>> it = IN_FLIGHT.entrySet().iterator();
        while (it.hasNext()) {
            if (now - it.next().getValue().startMs > IN_FLIGHT_MAX_AGE_MS) {
                it.remove();
            }
        }
    }

    private static final String CSV_HEADER = String.join(",",
            "time_ms", "kind", "end_actual", "end_model", "x", "y", "z", "yaw", "pitch", "vx", "vy", "vz", "on_ground",
            "ticks_actual", "ticks_ideal", "ticks_model",
            "actual_x", "actual_y", "actual_z",
            "ideal_x", "ideal_y", "ideal_z",
            "model_x", "model_y", "model_z",
            "shown_x", "shown_y", "shown_z",
            "err_ideal", "err_model", "err_shown");

    private static void writeCsv(ShotResult r) {
        try {
            Path dir = FabricLoader.getInstance().getGameDir().resolve("mcsrpractice");
            Files.createDirectories(dir);
            Path file = dir.resolve("trajectory_log.csv");
            StringBuilder sb = new StringBuilder();
            if (!Files.exists(file)) {
                sb.append(CSV_HEADER).append('\n');
            }
            ThrowerState t = r.thrower;
            sb.append(r.createdMs).append(',')
                    .append(r.kind.name().toLowerCase(Locale.ROOT)).append(',')
                    .append(r.actualHitEntityKey == null ? "block" : r.actualHitEntityKey).append(',')
                    .append(r.model.hitEntity() ? r.model.hitEntityKey : r.model.end.name().toLowerCase(Locale.ROOT)).append(',')
                    .append(n(t.x)).append(',').append(n(t.y)).append(',').append(n(t.z)).append(',')
                    .append(n(t.yaw)).append(',').append(n(t.pitch)).append(',')
                    .append(n(t.velocity.x)).append(',').append(n(t.velocity.y)).append(',').append(n(t.velocity.z)).append(',')
                    .append(t.onGround).append(',')
                    .append(r.actualTicks).append(',').append(r.ideal != null ? String.valueOf(r.ideal.ticks) : "").append(',')
                    .append(r.model.ticks).append(',')
                    .append(v(r.actualEnd)).append(',')
                    .append(v(r.ideal != null ? r.ideal.endPos : null)).append(',')
                    .append(v(r.model.endPos)).append(',')
                    .append(v(r.shown != null ? r.shown.endPos : null)).append(',')
                    .append(n(r.errorVsIdeal())).append(',').append(n(r.errorVsModel())).append(',').append(n(r.errorVsShown()))
                    .append('\n');
            Files.write(file, sb.toString().getBytes(StandardCharsets.UTF_8),
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (Exception e) {
            McsrPracticeClient.LOGGER.warn("Failed to write trajectory log", e);
        }
    }

    private static String n(double d) {
        return Double.isNaN(d) ? "" : String.format(Locale.ROOT, "%.6f", d);
    }

    private static String v(Vec3d p) {
        return p == null ? ",," : n(p.x) + "," + n(p.y) + "," + n(p.z);
    }

    private static final class Shown {
        final long timeMs;
        final long epoch = viewEpoch;
        final ProjectileKind kind;
        final List<TrajectoryPath> paths;

        Shown(long timeMs, ProjectileKind kind, List<TrajectoryPath> paths) {
            this.timeMs = timeMs;
            this.kind = kind;
            this.paths = paths;
        }
    }

    private static final class InFlight {
        final ProjectileEntity entity;
        final long epoch = viewEpoch;
        final long startMs;
        final ProjectileKind kind;
        final ThrowerState thrower;
        final TrajectoryPath ideal;
        final TrajectoryPath model;
        final TrajectoryPath shown;
        final List<Vec3d> points = new ArrayList<>();
        int ticks;

        InFlight(ProjectileEntity entity, long startMs, ProjectileKind kind, ThrowerState thrower, TrajectoryPath ideal, TrajectoryPath model,
                 TrajectoryPath shown) {
            this.entity = entity;
            this.startMs = startMs;
            this.kind = kind;
            this.thrower = thrower;
            this.ideal = ideal;
            this.model = model;
            this.shown = shown;
        }
    }
}
