package dev.acedia.mcsrpractice.state;

import dev.acedia.mcsrpractice.config.PracticeConfig;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.gen.feature.StructureFeature;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 要塞の特定率(Boat Ninja)。
 *
 * <pre>
 * 「今アイを投げて正しく測ったら、何%の確率で正しいエンド要塞を特定できるか」を出す。
 * 計算は StrongholdRanker.certainty1 / certainty2(Ninjabrain Bot と同じ考え方で lightseeker 用に書いたもの)。
 * 正しく測る = 測った角度の誤差が、設定の標準偏差の正規分布に収まる(ボート測量が使えるときはボートσ)。
 *
 * 測る角度 = 測る位置(画面の位置)から見た、アイが止まる位置(サーバー側の投げた位置から要塞へ12ブロック)の向き(measuredYaw)。
 *        投げた位置と測る位置がずれている(desync・投げた後に動いた)と、アイは近いので向きが大きく変わり、確率が下がる。
 * 1投目: まだ投げていなければ、サーバーの位置から投げて今の位置で測った場合。歩いている間は、止まって投げた場合(ずれなし)。
 *        投げた後は、F3+C で測った位置(まだ測っていなければ今の位置)から見た場合。
 *        測らないままアイが消えたら、投げた瞬間の画面の位置で測ったものとする。
 * 2投目: 1投目を投げた後、今の位置から2投目を投げて今の位置で測った場合(1投目は測った位置、測っていなければ投げた瞬間の画面の位置)。
 *        2投目を投げた後は、その測った位置(まだなら今の位置)。3投目を投げたら、それを新しい1投目にする。
 *        表示するのは、1投目のアイが消えて(割れた・落ちた)、1投目の位置から横に 1 ブロック以上動いたあと(showSecond)。
 * 2投目を F3+C で測って、そのアイが消えたら: 2投目の数字だけにする(finished)。20 秒たったら投げる前に戻す。
 * 要塞の位置: 今の位置から一番近い要塞(アイの行き先と同じ求め方。サーバーのスレッドで探し、16 ブロック動いたら探し直す)。
 * 計算は重いので別のスレッドで、5 tick ごと。シングルプレイのオーバーワールドだけ。
 * </pre>
 */
public final class EyeCertainty {
    public static final EyeCertainty INSTANCE = new EyeCertainty();

    /** 1投目・2投目の確率(0〜1)。分からなければ NaN */
    public volatile double first = Double.NaN;
    public volatile double second = Double.NaN;
    /** アイコンを出すか */
    public boolean visible;
    /** 2投目の確率を出すか(1投目のアイが消えて、横に動いたあと。2投目を投げたあとも出し続ける) */
    public boolean showSecond;
    /** 2投目を出すのに必要な、1投目の位置からの横の距離(ブロック) */
    private static final double SECOND_MOVE = 1.0D;
    /** 2投目を測ってアイが消えたか(2投目の数字だけを出す) */
    public boolean finished;
    private long finishedMs;
    /** 2投目の数字だけを出しておく時間(補正回数を残す時間と同じ) */
    static final long FINISHED_MS = 20000L;
    /** finished の間に計算しておく、投げる前に戻したときの1投目の確率 */
    private volatile double next = Double.NaN;

    private static final long THROW_KEEP_MS = 5 * 60 * 1000L;
    private static final ExecutorService POOL = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "lightseeker-eye-certainty");
        t.setDaemon(true);
        return t;
    });
    private final AtomicBoolean busy = new AtomicBoolean();

    /** 投げた1回分 */
    private static final class Throw {
        /** アイが出た位置(サーバー側) */
        final double tx, tz;
        /** 投げた瞬間の画面の位置。分からなければアイが出た位置 */
        final double cx, cz;
        final net.minecraft.entity.Entity eye;
        final BlockPos stronghold;
        final World world;
        final long ms;
        double mx = Double.NaN, mz = Double.NaN;
        boolean logged;

        Throw(net.minecraft.entity.Entity eye, BlockPos stronghold, World world, double cx, double cz) {
            this.tx = eye.getX();
            this.tz = eye.getZ();
            this.cx = Double.isNaN(cx) ? tx : cx;
            this.cz = Double.isNaN(cz) ? tz : cz;
            this.eye = eye;
            this.stronghold = stronghold;
            this.world = world;
            this.ms = System.currentTimeMillis();
        }

        boolean measured() {
            return !Double.isNaN(mx);
        }

        /** (x,z) で測ったときの角度 */
        double yawFrom(double x, double z) {
            return measuredYaw(x, z, tx, tz, stronghold.getX(), stronghold.getZ());
        }
    }

    private volatile Throw firstThrow;

    /** 1 投目を投げたか(1 つ目の数字は、投げた後は灰色にしない) */
    public boolean thrown() {
        return firstThrow != null;
    }

    /** 2 投目を投げたか(2 つ目の数字も、投げた後は灰色にしない) */
    public boolean secondThrown() {
        return secondThrow != null;
    }
    private volatile Throw secondThrow;

    private volatile BlockPos nearest;
    private volatile BlockPos nearestFrom;
    private volatile World nearestWorld;
    /** 要塞を探しているワールド(サーバーが止まって探し終わらなくても、次のワールドではまた探せるように) */
    private volatile ServerWorld locating;
    private int cooldown;
    /** 歩いている間の見分け(止まってから MOVE_TICKS たつまで。サーバーに位置が届くのを待つ分) */
    private static final int MOVE_TICKS = 3;
    private double lastX = Double.NaN, lastZ = Double.NaN;
    private int moveTicks;
    /** 投げるたびに増やす。前の投げで計算した数字を出さない */
    private volatile int generation;
    private int shownGeneration;

    private EyeCertainty() {
    }

    /** アイの行き先が決まったとき(BoatEye.onServerEyeTarget から。サーバーのスレッド)。cx,cz = 投げた瞬間の画面の位置(分からなければ NaN) */
    public void onThrow(net.minecraft.entity.Entity eye, BlockPos stronghold, double cx, double cz) {
        World world = eye.world;
        Throw t = new Throw(eye, stronghold.toImmutable(), world, cx, cz);
        Throw f = firstThrow;
        boolean fresh = f != null && f.world == world && t.ms - f.ms < THROW_KEEP_MS;
        if (fresh && secondThrow == null) {
            secondThrow = t;
        } else {
            firstThrow = t;
            secondThrow = null;
        }
        generation++;
    }

    /** 投げた記録を消す(クイックロード。サーバーのスレッド) */
    public void reset() {
        firstThrow = null;
        secondThrow = null;
        generation++;
    }

    /** F3+C で測ったとき(まだ測っていない一番新しい投げに、その位置を入れる)。ほかのディメンションで測った位置は使わない */
    public void onMeasure(World world, double x, double z) {
        Throw t = secondThrow != null ? secondThrow : firstThrow;
        if (t != null && t.world == world && !t.measured() && System.currentTimeMillis() - t.ms < 60000L) {
            t.mx = x;
            t.mz = z;
        }
    }

    public void tick(MinecraftClient mc) {
        ClientPlayerEntity p = mc.player;
        ServerWorld sw = ServerView.world(mc);
        if (!PracticeConfig.eyeCertainty || p == null || sw == null || mc.world.getRegistryKey() != World.OVERWORLD) {
            visible = false;
            showSecond = false;
            finished = false;
            first = Double.NaN;
            second = Double.NaN;
            return;
        }
        Throw f = firstThrow;
        if (f != null && (f.world != sw || System.currentTimeMillis() - f.ms > THROW_KEEP_MS)) {
            firstThrow = null;
            secondThrow = null;
            f = null;
        }
        Throw s = secondThrow;
        boolean done = f != null && s != null && s.measured() && s.eye.removed;
        if (done && !finished) {
            finishedMs = System.currentTimeMillis();
            next = Double.NaN;
        } else if (done && System.currentTimeMillis() - finishedMs >= FINISHED_MS) {
            firstThrow = null;
            secondThrow = null;
            f = null;
            done = false;
            first = next;
            second = Double.NaN;
        }
        finished = done;
        visible = f != null || BoatEye.eyeAtHand(p);
        if (f == null) {
            showSecond = false;
        } else if (s != null) {
            showSecond = true; // 1投目のアイが消える前に投げても出す
        } else {
            double ox = f.measured() ? f.mx : f.tx, oz = f.measured() ? f.mz : f.tz;
            double dx = p.getX() - ox, dz = p.getZ() - oz;
            showSecond = f.eye.removed && dx * dx + dz * dz >= SECOND_MOVE * SECOND_MOVE;
        }
        if (!visible) {
            return;
        }
        double stepX = p.getX() - lastX, stepZ = p.getZ() - lastZ;
        lastX = p.getX();
        lastZ = p.getZ();
        // 0.03 ブロック未満の動きはサーバーに送られず、ずれとして残るので、歩いたことにしない
        if (stepX * stepX + stepZ * stepZ > 9.0E-4D) {
            moveTicks = MOVE_TICKS;
        } else if (moveTicks > 0) {
            moveTicks--;
        }
        locate(sw, p.getBlockPos());
        final int now = generation;
        if (now != shownGeneration) {
            shownGeneration = now;
            cooldown = 0;
        }
        if (--cooldown > 0 || !busy.compareAndSet(false, true)) {
            return;
        }
        cooldown = 5;
        final double px = p.getX(), pz = p.getZ();
        // アイはサーバーの位置から出るので、「今投げたら」の投げる位置はそこ
        // サーバー側のプレイヤーの位置を直接使う(鉄ブーツと同じ)
        net.minecraft.server.network.ServerPlayerEntity serverPlayer = ServerView.player(mc);
        // 歩いている間は、サーバーに位置が届くまでの差が必ずあるので、ずれに数えない
        final boolean synced = serverPlayer == null || moveTicks > 0;
        final double sx = synced ? px : serverPlayer.getX(), sz = synced ? pz : serverPlayer.getZ();
        final Throw t1 = f, t2 = f == null ? null : secondThrow;
        final boolean after = done;
        final BlockPos near = nearestWorld == sw ? nearest : null;
        // 標準偏差は「測量方法」で選んだもの
        final boolean boat = PracticeConfig.boatMeasure;
        final double sigma = boat ? PracticeConfig.nbBoatStd : PracticeConfig.nbStd;
        POOL.execute(() -> {
            try {
                double[] v = compute(px, pz, sx, sz, t1, t2, near, sigma);
                if (generation != now) {
                    return; // 計算している間に次を投げた
                }
                first = v[0];
                second = v[1];
                logIfMeasured(t1, t2, boat, sigma);
                if (after) {
                    next = fresh(px, pz, sx, sz, near, sigma);
                }
            } catch (RuntimeException e) {
                first = Double.NaN;
                second = Double.NaN;
            } finally {
                busy.set(false);
            }
        });
    }

    /** まだ投げていないとき: サーバーの位置(sx,sz)から投げて、今の位置で測る(位置を送っていない分だけずれる) */
    private static double fresh(double px, double pz, double sx, double sz, BlockPos near, double sigma) {
        return near == null ? Double.NaN : StrongholdRanker.certainty1(px, pz,
                measuredYaw(px, pz, sx, sz, near.getX(), near.getZ()), sigma, chunk(near));
    }

    /** {1投目, 2投目} */
    private static double[] compute(double px, double pz, double sx, double sz, Throw t1, Throw t2, BlockPos near, double sigma) {
        if (t1 == null) {
            return new double[]{fresh(px, pz, sx, sz, near, sigma), Double.NaN};
        }
        // 1投目を測った位置(まだなら投げた瞬間の画面の位置)
        double o1x = t1.measured() ? t1.mx : t1.cx;
        double o1z = t1.measured() ? t1.mz : t1.cz;
        // まだ測っていなくてアイが残っている間は、今の位置で測った場合
        boolean here = !t1.measured() && !t1.eye.removed;
        double fx = here ? px : o1x, fz = here ? pz : o1z;
        double first = StrongholdRanker.certainty1(fx, fz, t1.yawFrom(fx, fz), sigma, chunk(t1.stronghold));
        double yaw1 = t1.yawFrom(o1x, o1z);
        double second = Double.NaN;
        if (t2 != null) {
            boolean here2 = !t2.measured() && !t2.eye.removed;
            double o2x = t2.measured() ? t2.mx : here2 ? px : t2.cx;
            double o2z = t2.measured() ? t2.mz : here2 ? pz : t2.cz;
            second = StrongholdRanker.certainty2(o1x, o1z, yaw1, sigma, o2x, o2z, t2.yawFrom(o2x, o2z), sigma,
                    chunk(t1.stronghold));
        } else if (near != null) {
            second = StrongholdRanker.certainty2(o1x, o1z, yaw1, sigma, px, pz,
                    measuredYaw(px, pz, sx, sz, near.getX(), near.getZ()), sigma, chunk(t1.stronghold));
        }
        return new double[]{first, second};
    }

    /**
     * F3+C で測った直後の確率を1回だけ記録する(Ninjabrain Bot の表示と比べるため)。
     * .minecraft/mcsrpractice/eye_certainty_log.csv
     */
    private void logIfMeasured(Throw t1, Throw t2, boolean boat, double sigma) {
        Throw t = t2 != null ? t2 : t1;
        if (!dev.acedia.mcsrpractice.DevHooks.logs()) {
            return;
        }
        if (t == null || !t.measured() || t.logged) {
            return;
        }
        t.logged = true;
        try {
            java.nio.file.Path dir = net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir().resolve("mcsrpractice");
            java.nio.file.Files.createDirectories(dir);
            java.nio.file.Path f = dir.resolve("eye_certainty_log.csv");
            boolean header = !java.nio.file.Files.exists(f);
            double dx = t.stronghold.getX() - t.mx, dz = t.stronghold.getZ() - t.mz;
            try (java.io.BufferedWriter w = java.nio.file.Files.newBufferedWriter(f, java.nio.charset.StandardCharsets.UTF_8,
                    java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND)) {
                if (header) {
                    w.write("time,throw,boat,sigma,throw_x,throw_z,measure_x,measure_z,stronghold_x,stronghold_z,distance,first,second\n");
                }
                w.write(String.format(java.util.Locale.ROOT, "%s,%d,%s,%s,%.2f,%.2f,%.2f,%.2f,%d,%d,%.0f,%s,%s\n",
                        java.time.LocalDateTime.now().withNano(0), t == t2 ? 2 : 1, boat, sigma, t.tx, t.tz, t.mx, t.mz,
                        t.stronghold.getX(), t.stronghold.getZ(), Math.sqrt(dx * dx + dz * dz),
                        pct(first), pct(second)));
            }
        } catch (Exception e) {
            dev.acedia.mcsrpractice.McsrPracticeClient.LOGGER.warn("Failed to write eye certainty log", e);
        }
    }

    private static String pct(double v) {
        return Double.isNaN(v) ? "" : String.format(java.util.Locale.ROOT, "%.1f", v * 100);
    }

    /**
     * (mx,mz) から見た、アイが止まる位置の向き。アイは (tx,tz) から出て、要塞 (sx,sz) へ12ブロック進んだ所で止まる
     * (12ブロック以内なら要塞の位置。EyeOfEnderEntity.moveTowards)
     */
    static double measuredYaw(double mx, double mz, double tx, double tz, double sx, double sz) {
        double dx = sx - tx, dz = sz - tz;
        double len = Math.sqrt(dx * dx + dz * dz);
        double k = len > 0 ? BoatEye.eyeTravelDistance(dx, dz) / len : 0.0D;
        return StrongholdRanker.yawTo(mx, mz, tx + dx * k, tz + dz * k);
    }

    private static long chunk(BlockPos s) {
        return StrongholdRanker.pack(s.getX() >> 4, s.getZ() >> 4);
    }

    /** 今の位置から一番近い要塞(アイの行き先と同じ求め方)を、サーバーのスレッドで探す */
    private void locate(ServerWorld sw, BlockPos from) {
        BlockPos last = nearestFrom;
        if (nearestWorld == sw && last != null && last.getSquaredDistance(from) < 16 * 16) {
            return;
        }
        if (locating == sw) {
            return;
        }
        locating = sw;
        final BlockPos at = from.toImmutable();
        sw.getServer().execute(() -> {
            try {
                nearest = sw.getChunkManager().getChunkGenerator().locateStructure(sw, StructureFeature.STRONGHOLD, at, 100, false);
                nearestFrom = at;
                nearestWorld = sw;
            } catch (RuntimeException e) {
                nearest = null;
            } finally {
                if (locating == sw) {
                    locating = null;
                }
            }
        });
    }
}
