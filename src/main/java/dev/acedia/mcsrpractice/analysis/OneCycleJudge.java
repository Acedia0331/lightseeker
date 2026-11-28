package dev.acedia.mcsrpractice.analysis;

import dev.acedia.mcsrpractice.config.PracticeConfig;
import dev.acedia.mcsrpractice.mixin.EntityAccessor;
import dev.acedia.mcsrpractice.mixin.ExplosionAccessor;
import dev.acedia.mcsrpractice.record.RunRecorder;
import net.minecraft.entity.boss.dragon.EnderDragonEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.world.World;
import net.minecraft.world.explosion.Explosion;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * One cycle のタイミング判定(音ゲー風)。
 *
 * <pre>
 * One cycle: ドラゴンが降りてくる最中(LANDING)、頭がベッド(アンカー)の上を通過する瞬間に1回の旋回で1回爆破する。
 * 着地しきると(SITTING_*)50ダメージを超えた時点で飛び去り失敗。残り体力が少なければ同じ旋回で 10tick 後にもう1回(+1)。
 *
 * ノーツ = 爆発の中心と頭の当たり判定の位置(爆発のダメージ計算に使う位置)が一番近くなる tick。
 *   爆発のダメージは (1 - 距離/(強さ*2)) で決まるので、頭が一番近い tick = 頭に一番ダメージが入る tick。
 *   頭の位置はサーバーで毎tick記録しておき、爆発の 10tick 後に前後を見て判定する(ノーツが爆発より後 = EARLY も分かる)。
 *   ずれ = 爆発した tick - ノーツの tick。0 PERFECT / ±1 GREAT / ±2 以上 EARLY・LATE。
 *
 * ms: クライアントでブロックを右クリックした瞬間(System.nanoTime。内蔵サーバーと同じ時計)と、サーバーの各 tick の処理が終わった瞬間から、
 *   「理想の瞬間」とのずれを ms で出す。理想の瞬間 = 頭が一番近づく瞬間を tick の中まで(放物線で)求めて、実際の時間に直したもの。
 *   判定(PERFECT など)はダメージを決める tick のまま。ms は同じ tick の中でどれだけ早い・遅いかまで分かる補足。
 *
 * +1(前の爆発が当たってから 15tick 以内): ノーツ = 無敵が解ける tick(当たってからちょうど10tick後)。
 *   ずれ = 10 - 爆発した瞬間の無敵時間。無敵中(マイナス)でダメージ 0 なら BLOCKED。
 *
 * 対象はダメージの種類が badRespawnPoint の爆発(ベッド・リスポーンアンカー)だけ。サーバー(内蔵)のスレッドで動く。
 * </pre>
 */
public final class OneCycleJudge {
    public static final OneCycleJudge INSTANCE = new OneCycleJudge();

    /** PhaseType の id */
    private static final int LANDING = 3;
    private static final int SITTING_FLAMING = 5;
    private static final int SITTING_SCANNING = 6;
    private static final int SITTING_ATTACKING = 7;
    private static final int DYING = 9;

    private static final int HISTORY = 64;
    private static final int LOOK_AHEAD = 10;
    private static final int LOOK_BACK = 20;

    public enum Grade {
        PERFECT("PERFECT", 0xFFE040),
        GREAT("GREAT", 0x60E0FF),
        EARLY("EARLY", 0x6090FF),
        LATE("LATE", 0xFF6060),
        BLOCKED("BLOCKED", 0x9090A0),
        MISS("MISS", 0x909090);

        public final String label;
        public final int color;

        Grade(String label, int color) {
            this.label = label;
            this.color = color;
        }
    }

    /** 判定結果(クライアントが読む) */
    public static final class Result {
        public final Grade grade;
        /** ずれ(tick)。マイナス = 早い */
        public final int offset;
        /** 見た範囲の端まで行ってもノーツが見つからなかった(実際のずれはもっと大きい) */
        public final boolean beyond;
        /** +1 の判定 */
        public final boolean plusOne;
        public final float damage;
        public final boolean killed;
        /** クリックのずれ(ms)。マイナス = 早い。クリックが取れなかったときは NO_MS */
        public int msOffset = NO_MS;
        public final long ms = System.currentTimeMillis();

        Result(Grade grade, int offset, boolean beyond, boolean plusOne, float damage, boolean killed) {
            this.grade = grade;
            this.offset = offset;
            this.beyond = beyond;
            this.plusOne = plusOne;
            this.damage = damage;
            this.killed = killed;
        }
    }

    private static final class Shot {
        long tick;
        double x;
        double y;
        double z;
        float power;
        EnderDragonEntity dragon;
        float healthBefore;
        int invulBefore;
        float damage;
        boolean killed;
        /** 右クリックした瞬間(System.nanoTime)。0 = 取れなかった */
        long clickNanos;
    }

    public static final int NO_MS = Integer.MIN_VALUE;
    /** クライアントがブロックを右クリックした瞬間(ClientPlayerInteractionManager.interactBlock の最初) */
    public static volatile long clickNanos;

    // ---- サーバーのスレッドだけが触る
    private ServerWorld world;
    private final long[] histTick = new long[HISTORY];
    private final double[][] histHead = new double[HISTORY][];
    /** その tick の処理が終わった瞬間(System.nanoTime)。この後から次の tick の終わりまでのクリックは、この tick の状態で爆発する */
    private final long[] histNanos = new long[HISTORY];
    private int lastPhase = -1;
    /** 今いるドラゴン(入れ替わったら「ドラゴン出現」) */
    private java.util.UUID lastDragon;
    private Shot current;
    private final List<Shot> pending = new ArrayList<>();
    /** 前に当たった爆発の tick(+1 の判定用) */
    private long lastHitTick;
    private boolean hasLastHit;
    private long sessionStartTick = Long.MIN_VALUE;

    private void resetLastHit(long now) { hasLastHit = false; lastHitTick = 0L; sessionStartTick = now; }

    // ---- クライアントが読む(差し替えだけ)
    /** 今の降下(LANDING が始まってから)の判定。新しいものが後ろ */
    public volatile List<Result> results = Collections.emptyList();
    /** 着地してしまった時刻(0 = していない) */
    public volatile long landedMs;
    /** 今の降下が始まった時刻 */
    public volatile long sessionMs;

    private OneCycleJudge() {
    }

    // ------------------------------------------------------------ 毎tick(ServerWorld.tick の最後)

    public void onServerTick(ServerWorld w) {
        if (w.getRegistryKey() != World.END) {
            return;
        }
        List<EnderDragonEntity> dragons = w.getAliveEnderDragons();
        EnderDragonEntity d = dragons == null || dragons.isEmpty() ? null : dragons.get(0);
        long now = w.getTime();
        if (world != w) {
            world = w;
            java.util.Arrays.fill(histHead, null);
            pending.clear();
            lastPhase = -1;
            resetLastHit(now);
            lastDragon = null;
        }
        // 新しいドラゴンが出た(エンドに入った・練習マップが出し直した)。ミッションの「ドラゴン出現」
        java.util.UUID uuid = d == null ? null : d.getUuid();
        if (uuid != null && !uuid.equals(lastDragon)) {
            dev.acedia.mcsrpractice.mission.MissionManager.INSTANCE.event("dragon", "spawn", "", "");
            lastPhase = -1;
        }
        lastDragon = uuid;
        // 爆破ダメージの波(判定の ON/OFF とは別)
        DamageWave.INSTANCE.onServerTick(w, d);
        int phase = d == null ? -1 : phaseOf(d);
        // フェーズの変化はミッション(Zero cycle / One cycle の成否)にも使うので、判定が OFF でも出す
        if (phase != lastPhase && phase >= 0) {
            dev.acedia.mcsrpractice.mission.MissionManager.INSTANCE.event("dragon", phaseName(phase), String.valueOf(lastPhase), "");
        }
        if (!PracticeConfig.damageWave) {
            lastPhase = phase;
            return;
        }
        int slot = (int) Math.floorMod(now, (long) HISTORY);
        histTick[slot] = now;
        histNanos[slot] = System.nanoTime();
        histHead[slot] = d == null ? null : new double[]{d.partHead.getX(), d.partHead.getY(), d.partHead.getZ()};

        if (phase == LANDING && lastPhase != LANDING) {
            // 降下の始まり(スナップ): 判定の列をリセット
            results = Collections.emptyList();
            landedMs = 0L;
            sessionMs = System.currentTimeMillis();
            resetLastHit(now);
        }
        if (lastPhase == LANDING && isSitting(phase)) {
            landedMs = System.currentTimeMillis();
            RunRecorder.INSTANCE.serverEvent("onecycle", "landed", "", "");
        }
        lastPhase = phase;

        for (java.util.Iterator<Shot> it = pending.iterator(); it.hasNext(); ) {
            Shot s = it.next();
            if (now >= s.tick + LOOK_AHEAD || d == null) {
                it.remove();
                judge(s);
            }
        }
    }

    private static boolean isSitting(int phase) {
        return phase == SITTING_FLAMING || phase == SITTING_SCANNING || phase == SITTING_ATTACKING;
    }

    /** ミッション用のフェーズの名前 */
    private static String phaseName(int phase) {
        switch (phase) {
            case 2:
                return "approach";
            case LANDING:
                return "landing";
            case 4:
                return "takeoff";
            case SITTING_FLAMING:
            case SITTING_SCANNING:
            case SITTING_ATTACKING:
                return "sit";
            case DYING:
                return "dying";
            default:
                return "fly";
        }
    }

    static int phaseOf(EnderDragonEntity d) {
        try {
            return d.getPhaseManager().getCurrent().getType().getTypeId();
        } catch (RuntimeException e) {
            return -1;
        }
    }

    // ------------------------------------------------------------ 爆発の前後(Explosion.collectBlocksAndDamageEntities)

    public void beforeExplosion(Explosion ex) {
        current = null;
        if (!PracticeConfig.damageWave) {
            return;
        }
        ExplosionAccessor acc = (ExplosionAccessor) ex;
        World w = acc.mcsrpractice$getWorld();
        if (!(w instanceof ServerWorld) || w.getRegistryKey() != World.END) {
            return;
        }
        DamageSource src = ex.getDamageSource();
        if (src == null || !"badRespawnPoint".equals(src.getName())) {
            return;
        }
        List<EnderDragonEntity> dragons = ((ServerWorld) w).getAliveEnderDragons();
        if (dragons == null || dragons.isEmpty()) {
            return;
        }
        Shot s = new Shot();
        s.tick = w.getTime();
        s.x = acc.mcsrpractice$getX();
        s.y = acc.mcsrpractice$getY();
        s.z = acc.mcsrpractice$getZ();
        s.power = acc.mcsrpractice$getPower();
        s.dragon = dragons.get(0);
        s.healthBefore = s.dragon.getHealth();
        s.invulBefore = ((EntityAccessor) s.dragon).mcsrpractice$getTimeUntilRegen();
        long click = clickNanos;
        long age = System.nanoTime() - click;
        if (click != 0L && age >= 0L && age < 500_000_000L) {
            s.clickNanos = click;
            clickNanos = 0L;
        }
        current = s;
    }

    public void afterExplosion(Explosion ex) {
        Shot s = current;
        current = null;
        if (s == null) {
            return;
        }
        s.damage = Math.max(0.0F, s.healthBefore - s.dragon.getHealth());
        s.killed = phaseOf(s.dragon) == DYING;
        pending.add(s);
    }

    // ------------------------------------------------------------ 判定

    private void judge(Shot s) {
        if (s.tick < sessionStartTick) return; // A pending shot from the previous descent cannot re-arm +1.
        boolean plusOne = hasLastHit && s.tick >= lastHitTick && s.tick - lastHitTick >= 0L && s.tick - lastHitTick <= 15L;
        Result r;
        if (plusOne) {
            int offset = 10 - s.invulBefore;
            Grade g = s.invulBefore > 10 && s.damage <= 0.0F ? Grade.BLOCKED : grade(offset);
            r = new Result(g, offset, false, true, s.damage, s.killed);
            r.msOffset = msOffset(s, lastHitTick + 10L, 0.0D);
        } else {
            r = headPass(s);
        }
        if (r == null) {
            return;
        }
        if (s.damage > 0.0F) {
            lastHitTick = s.tick;
            hasLastHit = true;
        }
        List<Result> next = new ArrayList<>(results);
        next.add(r);
        results = Collections.unmodifiableList(next);
        WaveRecorder.INSTANCE.judge(r);
        RunRecorder.INSTANCE.serverEvent("onecycle", r.grade.label, String.valueOf(r.offset),
                String.format(java.util.Locale.ROOT, "%.1f%s", r.damage, r.plusOne ? " +1" : ""));
    }

    /** 頭が爆発の中心に一番近づいた tick を探して、爆発の tick とのずれを出す */
    private Result headPass(Shot s) {
        double here = dist(s, s.tick);
        if (Double.isNaN(here)) {
            return null; // 頭の位置の記録が無い(ワールドを移った直後など)。判定しない
        }
        // 前と後ろの両方を、近づく間だけ1tickずつたどる。前後とも爆発の tick より近いときは、一番近い所が近い向きを選ぶ
        Walk back = walk(s, here, -1, LOOK_BACK);   // もっと前に近かった = 遅い
        Walk ahead = walk(s, here, 1, LOOK_AHEAD);  // もっと後に近づく = 早い
        Walk w = back.dist <= ahead.dist ? back : ahead;
        long best = w.tick;
        double bestD = w.dist;
        boolean beyond = w.beyond;
        int offset = (int) (s.tick - best);
        boolean reachable = bestD <= s.power * 2.0F;
        Grade g = s.damage <= 0.0F && !reachable ? Grade.MISS : grade(offset);
        Result r = new Result(g, offset, beyond, false, s.damage, s.killed);
        if (!beyond) {
            r.msOffset = msOffset(s, best, subTick(s, best));
        }
        return r;
    }

    /** headPass の片方の向きの結果。近づかなければ爆発の tick のまま */
    private static final class Walk {
        long tick;
        double dist;
        boolean beyond;
    }

    /** 爆発の tick から dir の向きに、頭の距離が縮む間だけたどる。limit tick 先まで縮み続けたら beyond */
    private Walk walk(Shot s, double here, int dir, int limit) {
        Walk w = new Walk();
        w.tick = s.tick;
        w.dist = here;
        for (long t = s.tick + dir; ; t += dir) {
            double d = dist(s, t);
            if (Double.isNaN(d) || d >= w.dist) {
                break;
            }
            w.tick = t;
            w.dist = d;
            if (Math.abs(t - s.tick) >= limit) {
                w.beyond = true;
                break;
            }
        }
        return w;
    }

    /**
     * 頭が一番近づく瞬間の tick の中での位置(-0.5〜0.5)。
     * 短い間の頭の動きはほぼ直線なので、距離の2乗は時間の2次式になる。前後3つの tick に放物線を当てて頂点を出す
     */
    private double subTick(Shot s, long b) {
        double a = dist(s, b - 1);
        double m = dist(s, b);
        double c = dist(s, b + 1);
        if (Double.isNaN(a) || Double.isNaN(m) || Double.isNaN(c)) {
            return 0.0D;
        }
        a *= a;
        m *= m;
        c *= c;
        double den = a - 2.0D * m + c;
        if (den <= 1.0E-9D) {
            return 0.0D;
        }
        return Math.max(-0.5D, Math.min(0.5D, (a - c) / (2.0D * den)));
    }

    /**
     * クリックのずれ(ms)。tick b の状態で爆発するのは、tick b の処理が終わってから tick b+1 の処理が終わるまでの間のクリック。
     * その間(約50ms)の真ん中 + sub × 間の長さ を理想の瞬間とする(sub = 0 なら ±25ms 以内が同じ tick)
     */
    private int msOffset(Shot s, long b, double sub) {
        if (s.clickNanos == 0L) {
            return NO_MS;
        }
        int slot = (int) Math.floorMod(b, (long) HISTORY);
        int next = (int) Math.floorMod(b + 1L, (long) HISTORY);
        if (histTick[slot] != b) {
            return NO_MS;
        }
        long start = histNanos[slot];
        long len = histTick[next] == b + 1L ? histNanos[next] - start : 50_000_000L;
        if (len <= 0L || len > 1_000_000_000L) {
            len = 50_000_000L;
        }
        double ideal = start + (0.5D + sub) * len;
        return (int) Math.round((s.clickNanos - ideal) / 1_000_000.0D);
    }

    private double dist(Shot s, long tick) {
        int slot = (int) Math.floorMod(tick, (long) HISTORY);
        double[] h = histHead[slot];
        if (h == null || histTick[slot] != tick) {
            return Double.NaN;
        }
        double dx = h[0] - s.x;
        double dy = h[1] - s.y;
        double dz = h[2] - s.z;
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    private static Grade grade(int offset) {
        int a = Math.abs(offset);
        if (a == 0) {
            return Grade.PERFECT;
        }
        if (a <= 1) {
            return Grade.GREAT;
        }
        return offset < 0 ? Grade.EARLY : Grade.LATE;
    }
}
