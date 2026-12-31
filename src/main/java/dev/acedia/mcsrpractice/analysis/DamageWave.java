package dev.acedia.mcsrpractice.analysis;

import static dev.acedia.mcsrpractice.analysis.ExplosionDamage.*;
import static dev.acedia.mcsrpractice.analysis.DragonMotion.*;
import dev.acedia.mcsrpractice.config.PracticeConfig;
import dev.acedia.mcsrpractice.mixin.EnderDragonAccessor;
import dev.acedia.mcsrpractice.mixin.EntityAccessor;
import dev.acedia.mcsrpractice.mixin.LivingEntityAccessor;
import net.minecraft.block.BedBlock;
import net.minecraft.block.BlockState;
import net.minecraft.block.RespawnAnchorBlock;
import net.minecraft.block.enums.BedPart;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.boss.dragon.EnderDragonEntity;
import net.minecraft.entity.boss.dragon.EnderDragonPart;
import net.minecraft.entity.boss.dragon.phase.Phase;
import net.minecraft.item.BedItem;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RayTraceContext;

/**
 * 爆破ダメージの波。「今ベッド・リスポーンアンカーを爆破したら、ドラゴンに何ダメージ入るか」を毎tick計算し、
 * 心電図のように横に流れる波で見せる(表示は state/DamageWaveHud)。
 *
 * <pre>
 * 爆発の中心: クライアントで毎tick決める
 *   見ているブロックがベッド → 頭側のブロックの中心(バニラはベッドを消してから頭側で爆発させる)
 *   見ているブロックがリスポーンアンカー → そのブロックの中心
 *   ベッド・アンカーを持っていて、ブロックの面を見ている → 置いたときの位置(ベッドは足側 + 自分の向き = 頭側)
 * ダメージ: サーバー(内蔵)で毎tick、バニラの Explosion.collectBlocksAndDamageEntities と同じ式で、ドラゴンの部位ごとに
 *   w = 部位の位置(足元)と中心の距離 / 10(強さ5 × 2)。w <= 1 の部位だけ
 *   見え具合 = 部位の当たり判定の格子点から中心への光線が通る割合(バニラの getExposure と同じ格子。ただし爆発の前に
 *     消えるベッド・アンカー自身のブロックは遮らないものとして数える)
 *   ac = (1 - w) × 見え具合、ダメージ = (int)((ac² + ac) / 2 × 7 × 10 + 1)
 *   頭以外の部位は ダメージ / 4 + min(ダメージ, 1)(EnderDragonEntity.damagePart)。部位の中で一番大きいものが入る
 *   無敵時間の最初の10tick(timeUntilRegen > 10)は、前回のダメージを超えた分しか入らない
 *   死ぬ演出中は0
 * サンプルは tick T の終わりの位置で計算する。クリックはその次の tick の最初に処理されるので、「今押したら」の値になる。
 * シングルプレイのみ(サーバーのドラゴンと地形を使う)。
 *
 * 未来の予測: ドラゴンの動き(EnderDragonEntity.tickMovement)を同じ式で先の H tick 分だけ進め、各 tick の
 *   頭・首・胴・翼の位置でダメージを計算する。目標地点は今のフェーズの getTarget()。
 *   降下(LANDING)は目標が泉の真上で決まっているので、着地まで(着地後は止まる)ほぼそのまま当たる。
 *   旋回中・降下に向かう途中は、目標に10ブロック以内まで近づくと次の目標が乱数で決まるので、そこで予測を打ち切る。
 *   頭の高さは過去の高さの履歴(segmentCircularBuffer と同じ)から決まるので、サーバーの毎tickの高さを自分で覚えておく。
 *   向きの変化の速さ(非公開のフィールド)は、毎tickの向きの差から逆算する。
 *   今の tick で式から出した部位の位置と実際の位置の差を、未来の位置にも足して補正する。
 * </pre>
 */
public final class DamageWave {
    public static final DamageWave INSTANCE = new DamageWave();

    /** 波に残す tick 数(5秒) */
    public static final int N = 100;
    /** 頭に真上から当たったときの最大(ac = 1 → 71) */
    public static final float MAX = 71.0F;
    static final double POWER2 = 10.0D;
    static final int DYING = 9;

    // ---- クライアント → サーバー: 爆発の中心と、爆発の前に消えるブロック
    private volatile double[] target;
    private volatile int[] exclude;

    /** 未来の予測の長さ(2秒) */
    /**
     * 予測の長さ(10秒)。最大のダメージやベッドが壊される瞬間が5秒より先にあっても見落とさないように。
     * 最初の FULL tick は全部の部位、その先は頭だけ(軽くするため)。ベッドが壊される瞬間が見つかったらそこで打ち切る。
     * HUD に描くのは最初の5秒(DamageWaveHud.SHOW)
     */
    public static final int H = 200;
    static final int FULL = 40;
    static final int LANDING = 3;
    static final double DEG = 0.017453292F;
    /** サーバーの毎tickのドラゴンの高さ(古い順、最後が1つ前の tick の終わり) */
    private final double[] histY = new double[64];
    private int histLen;
    private float prevYaw = Float.NaN;
    private java.util.UUID histDragon;
    /** 先の H tick の「その tick に押したら入るダメージ」(-1 = 予測できない)。null = なし */
    public volatile float[] future;
    /** 予測の中でベッド(アンカー)が壊される tick(future の番号。-1 = 壊されない)。 */
    public volatile int destroyIdx = -1;
    /** 狙う瞬間(ベッドが壊される旋回の1つ前の旋回の一番強いところ)。future の番号、-1 = 今、-2 = なし。 */
    public volatile int markIdx = -2;
    private int predictedDestroy = -1;
    /** 予測の各 tick の頭と爆発の中心の距離(旋回の区切りに使う) */
    private final double[] predictedDist = new double[H];
    /** 音のカウント: onServerTick の回数、狙う tick、鳴らした拍(ビット) */
    private long tickCounter;
    // ---- 音: サーバーは「狙う tick の受付時間の始まり」を出し、クライアントが毎フレーム ms 単位で鳴らす
    /** 狙う tick の爆発になるクリックが届く時間の始まり(System.nanoTime)。0 = 鳴らさない */
    private volatile BeatCue beatCue;
    static final class BeatCue {
        final long windowNanos, targetTick;
        final float factor;
        BeatCue(long windowNanos, long targetTick, float factor) {
            this.windowNanos = windowNanos;
            this.targetTick = targetTick;
            this.factor = factor;
        }
    }
    private float audioFactor = 1.0F;
    private long lastInputPeriod = 50_000_000L;
    private long pressInputPeriod = 50_000_000L;

    public boolean pressInWindow(int offsetMs) {
        return WaveAudioTiming.withinInputWindow(offsetMs, pressInputPeriod);
    }
    /** クライアント側: 鳴らした拍(ビット)と、その対象の tick */
    private long playedFor = Long.MIN_VALUE;
    private long commitWin;
    private long cooldownUntil;
    private int beatsPlayed;
    private long lastIgnored = Long.MIN_VALUE;
    /** クライアントの tick の時刻(System.nanoTime。右クリックはクライアントの tick の中で処理される) */
    private volatile long clientTickNanos;
    private volatile float clientTickFactor = 1.0F;
    /** 直近の「高い音」の基準(押す範囲の真ん中、調整前)と、押した瞬間のずれ(ms) */
    private long lastGoCenter;
    public volatile int pressOffsetMs = Integer.MIN_VALUE;
    public volatile long pressOffsetAt;
    /** 右クリックした瞬間(ClientPlayerInteractionManagerMixin。クライアントの tick の中で処理された時刻) */
    public static volatile long clickNanos;
    /** サーバーの tick が始まった時刻(MinecraftServerMixin) */
    public static volatile long serverTickStartNanos;
    /** 記録用: 今の tick の始まり */
    long lastTickStartNanos;
    /** 右ボタンを押した本当の瞬間(MouseMixin) */
    public static volatile long pressNanos;
    /** ベッド・アンカーが爆発した時刻と、そのときの押した瞬間(サーバー → クライアント) */
    private volatile long explodedNanos;
    private volatile long explodedPress;
    private long lastExplodedSeen;
    /** 今のカウントの「押す範囲の真ん中」と高い音の時刻 */
    private long commitCenter;
    private long commitGo;
    /** 1つ前の tick の「今爆破したら」の値(山を過ぎたかの判定) */
    private float prevEff = -1.0F;

    // ---- サーバー → クライアント(古い順に書く。読む側は多少ずれても見た目だけの問題)
    private final float[] raw = new float[N];
    private final float[] eff = new float[N];
    private final boolean[] has = new boolean[N];
    private volatile int count;
    /** 最後に中心が決まっていた時刻(表示を出すかどうか) */
    public volatile long lastTargetMs;
    public volatile float dragonHealth = Float.NaN;
    public volatile boolean blockedNow;

    private DamageWave() {
    }

    // ------------------------------------------------------------ クライアント(毎tick)

    public void clientTick(MinecraftClient mc) {
        clientTickFactor = dev.acedia.mcsrpractice.speed.GameSpeed.factor();
        clientTickNanos = System.nanoTime();
        if (!PracticeConfig.damageWave || mc.player == null || mc.world == null || mc.getServer() == null) {
            target = null;
            return;
        }
        HitResult hr = mc.crosshairTarget;
        if (!(hr instanceof BlockHitResult) || hr.getType() != HitResult.Type.BLOCK) {
            target = null;
            return;
        }
        BlockHitResult bh = (BlockHitResult) hr;
        BlockPos pos = bh.getBlockPos();
        BlockState st = mc.world.getBlockState(pos);
        BlockPos head = null;
        BlockPos other = null;
        try {
            if (st != null && st.getBlock() instanceof BedBlock) {
                Direction facing = st.get(BedBlock.FACING);
                if (st.get(BedBlock.PART) == BedPart.HEAD) {
                    head = pos;
                    other = pos.offset(facing.getOpposite());
                } else {
                    head = pos.offset(facing);
                    other = pos;
                }
            } else if (st != null && st.getBlock() instanceof RespawnAnchorBlock) {
                head = pos;
            } else {
                ItemStack held = mc.player.getMainHandStack();
                Item item = held == null ? null : held.getItem();
                if (item instanceof BedItem) {
                    BlockPos foot = pos.offset(bh.getSide());
                    head = foot.offset(mc.player.getHorizontalFacing());
                    other = foot;
                } else if (item instanceof BlockItem && ((BlockItem) item).getBlock() instanceof RespawnAnchorBlock) {
                    head = pos.offset(bh.getSide());
                }
            }
        } catch (RuntimeException e) {
            head = null;
        }
        if (head == null) {
            target = null;
            return;
        }
        exclude = other == null ? new int[]{head.getX(), head.getY(), head.getZ()}
                : new int[]{head.getX(), head.getY(), head.getZ(), other.getX(), other.getY(), other.getZ()};
        target = new double[]{head.getX() + 0.5D, head.getY() + 0.5D, head.getZ() + 0.5D};
        lastTargetMs = System.currentTimeMillis();
    }

    // ------------------------------------------------------------ サーバー(毎tick、エンドだけ)

    public void onServerTick(ServerWorld w, EnderDragonEntity d) {
        double[] t = target;
        int[] ex = exclude;
        boolean ok = PracticeConfig.damageWave && d != null && t != null && ex != null;
        float rawDmg = 0.0F;
        float effDmg = 0.0F;
        boolean blocked = false;
        int invulNow = -1;
        if (ok) {
            try {
                Vec3d c = new Vec3d(t[0], t[1], t[2]);
                rawDmg = rawDamage(w, d, c, ex);
                if (OneCycleJudge.phaseOf(d) == DYING) {
                    rawDmg = 0.0F;
                }
                effDmg = rawDmg;
                int invul = ((EntityAccessor) d).mcsrpractice$getTimeUntilRegen();
                invulNow = invul;
                if (invul > 10) {
                    float last = ((LivingEntityAccessor) d).mcsrpractice$getLastDamageTaken();
                    effDmg = Math.max(0.0F, rawDmg - last);
                    blocked = true;
                }
                dragonHealth = d.getHealth();
            } catch (RuntimeException e) {
                ok = false;
            }
        }
        if (d == null) {
            dragonHealth = Float.NaN;
        }
        // 未来の予測(履歴は「1つ前の tick の終わり」まで。今の高さはこの後に足す)
        float[] fut = null;
        float yawAcc = 0.0F;
        if (d != null) {
            if (!d.getUuid().equals(histDragon)) {
                histDragon = d.getUuid();
                histLen = 0;
                prevYaw = Float.NaN;
            }
            yawAcc = Float.isNaN(prevYaw) ? 0.0F : (d.yaw - wrap(prevYaw)) * 10.0F;
            predictedDestroy = -1;
            if (ok && histLen >= 16) {
                try {
                    int invul = ((EntityAccessor) d).mcsrpractice$getTimeUntilRegen();
                    float last = ((LivingEntityAccessor) d).mcsrpractice$getLastDamageTaken();
                    fut = predict(w, d, new Vec3d(t[0], t[1], t[2]), ex, yawAcc, invul, last);
                } catch (RuntimeException e) {
                    fut = null;
                }
            }
            push(d.getY());
            prevYaw = d.yaw;
        } else {
            histLen = 0;
            prevYaw = Float.NaN;
            histDragon = null;
        }
        future = fut;
        if (fut == null) {
            zeroSafe = null;
            zeroMark = -1;
        }
        destroyIdx = fut == null ? -1 : predictedDestroy;
        int mark = -1;
        if (ok && fut != null && d != null && d.partHead != null) {
            double hx = d.partHead.getX() - t[0];
            double hy = d.partHead.getY() - t[1];
            double hz = d.partHead.getZ() - t[2];
            mark = safePass(effDmg, fut, destroyIdx, Math.sqrt(hx * hx + hy * hy + hz * hz), predictedDist);
            // zero cycle(旋回中)は「次の旋回でベッドが壊されない」中で一番強い tick
            if (OneCycleJudge.phaseOf(d) == HOLDING) {
                mark = zeroNow ? 0 : zeroMark >= 0 ? zeroMark + 1 : -1;
            }
        }
        markIdx = mark - 1;
        tickCounter++;
        long endNanos = System.nanoTime();
        lastTickStartNanos = serverTickStartNanos;
        // 山を過ぎた後の「残りの中で一番 = 今」は狙う瞬間ではない(ここで狙うと tick が1つずつ後ろにずれて
        // 高い音が遅れる)。今が1つ前より小さいなら、新しい狙いは出さない(カウント中のものはそのまま)
        int beatMark = mark;
        if (mark == 0 && ok && prevEff >= 0.0F && effDmg < prevEff) {
            beatMark = -1;
        }
        prevEff = ok ? effDmg : -1.0F;
        beats(d, ok, beatMark, beatMark >= 0 ? (beatMark == 0 ? effDmg : fut[beatMark - 1]) : 0.0F, endNanos);
        int i = count % N;
        raw[i] = rawDmg;
        eff[i] = effDmg;
        has[i] = ok;
        blockedNow = blocked;
        count = count + 1;
        // One Cycle の見本用の記録
        WaveRecorder.INSTANCE.tick(d, d == null ? -1 : OneCycleJudge.phaseOf(d), ok, rawDmg, effDmg, invulNow, markIdx, fut, t);
    }

    // ------------------------------------------------------------ 未来の予測

    private void push(double y) {
        if (histLen < 64) {
            histY[histLen++] = y;
        } else {
            System.arraycopy(histY, 1, histY, 0, 63);
            histY[63] = y;
        }
    }

    /** 予測用の高さの履歴(64個。足りない分は一番古い値で埋める) */
    private double[] historyCopy() {
        double[] ys = new double[64];
        int pad = 64 - histLen;
        for (int i = 0; i < 64; i++) {
            ys[i] = i < pad ? histY[0] : histY[i - pad];
        }
        return ys;
    }

    /** 旋回(HoldingPattern)のフェーズ番号 */
    static final int HOLDING = 0;
    /** zero cycle の「この tick に爆破したら次の旋回はどうなるか」を調べる範囲(今の旋回の、先の何 tick まで) */
    static final int SNAP = 40;
    /** zero cycle: 先の tick ごとの判定(0 = 調べていない、1 = 次の旋回も爆破できる、2 = 次の旋回でベッドが壊される)。 */
    public volatile byte[] zeroSafe;
    /** zero cycle: 狙う瞬間(future の番号、-1 = なし) */
    private int zeroMark = -1;
    /** zero cycle: 狙っている tick(tickCounter + future の番号)と、それが「今」になったか */
    private long zeroAbs = Long.MIN_VALUE;
    private boolean zeroNow;

    private float[] predict(ServerWorld w, EnderDragonEntity d, Vec3d c, int[] ex, float yawAcc, int invul, float last) {
        Phase ph = d.getPhaseManager().getCurrent();
        int id = ph.getType().getTypeId();
        float[] out = new float[H];
        java.util.Arrays.fill(out, -1.0F);
        java.util.Arrays.fill(predictedDist, Double.NaN);
        zeroSafe = null;
        zeroMark = -1;
        zeroNow = false;
        if (id == DYING) {
            java.util.Arrays.fill(out, 0.0F);
            return out;
        }
        boolean griefing = true;
        try {
            griefing = w.getGameRules().getBoolean(net.minecraft.world.GameRules.DO_MOB_GRIEFING);
        } catch (RuntimeException ignored) {
            // 読めなければ壊される前提
        }
        // アンカーはドラゴンに壊されない(dragon_immune。当たると遅くなるだけ)。
        boolean breakable = griefing && ex.length > 3;
        Sim s = new Sim();
        s.tgt = ph.getTarget();
        s.maxY = ph.getMaxYAcceleration();
        s.turn0 = ph.method_6847();
        s.sitting = ph.isSittingOrHovering();
        s.slowed = ((EnderDragonAccessor) d).mcsrpractice$isSlowedDownByBlock();
        s.id = id;
        s.x = d.getX();
        s.y = d.getY();
        s.z = d.getZ();
        Vec3d v0 = d.getVelocity();
        s.vx = v0.x;
        s.vy = v0.y;
        s.vz = v0.z;
        s.yaw = d.yaw;
        s.acc = yawAcc;
        // 向きの変化の速さが速度で変わるか(f = 横の速さ + 1)。LandingPhase: min(f, 40) / f。
        // 旋回(HoldingPattern など、AbstractPhase の既定)は 0.7 / min(f, 40) / f。定数として扱うと、
        // 20 tick 先から予測がずれる(40 tick 先で約 4 ブロック)
        s.turnKind = Math.abs(s.turn0 - speedTurn(s.vx, s.vz)) < 1.0E-4F ? 1
                : Math.abs(s.turn0 - defaultTurn(s.vx, s.vz)) < 1.0E-6F ? 2 : 0;
        s.ys = historyCopy();

        // 補正: 今の tick を式で出した位置と、実際の位置の差
        double[][] model = parts(s.x, s.y, s.z, s.yaw, s.acc, s.sitting, s.ys);
        double[][] off = new double[5][3];
        EnderDragonPart[] bp = d.getBodyParts();
        if (d.partHead != null) {
            off[0] = new double[]{d.partHead.getX() - model[0][0], d.partHead.getY() - model[0][1], d.partHead.getZ() - model[0][2]};
            off[1] = off[0];
        }
        if (bp != null) {
            for (EnderDragonPart p : bp) {
                Box b = p.getBoundingBox();
                if (b != null && b.maxX - b.minX > 4.5D) { // 胴(幅5)
                    off[2] = new double[]{p.getX() - model[2][0], p.getY() - model[2][1], p.getZ() - model[2][2]};
                }
            }
        }
        off[3] = off[2];
        off[4] = off[2];
        java.util.Map<Long, Boolean> cache = new java.util.HashMap<>();
        Sim[] snaps = id == HOLDING ? new Sim[SNAP] : null;

        for (int k = 0; k < H; k++) {
            if (!s.step()) {
                break; // 次の目標は乱数で決まるので、ここから先は予測しない
            }
            double[][] pp = s.pp;
            {
                double hx = pp[0][0] + off[0][0] - c.x;
                double hy = pp[0][1] + off[0][1] - c.y;
                double hz = pp[0][2] + off[0][2] - c.z;
                predictedDist[k] = Math.sqrt(hx * hx + hy * hy + hz * hz);
            }
            // ドラゴンの頭・首・胴がベッドのブロックに入ると壊される(destroyBlocks。mobGriefing のとき)。
            // その tick 以降は爆破できない
            if (breakable && overlapsTarget(pp, off, ex)) {
                predictedDestroy = k;
                break;
            }
            // 壊せないブロック(黒曜石の柱など)に当たると次の tick は 0.8 倍しか動かない(これがないと
            // 柱に当たった後から予測がずれる)
            s.slowed = slowedAt(w, pp, off, c, griefing, cache);
            float best = 0.0F;
            for (int i = 0; i < (k < FULL ? 5 : 1); i++) {
                double px = pp[i][0] + off[i][0];
                double py = pp[i][1] + off[i][1];
                double pz = pp[i][2] + off[i][2];
                best = Math.max(best, boxDamage(w, d, c, ex, px, py, pz, SIZE[i][0], SIZE[i][1], i == 0, best));
            }
            int inv = invul - (k + 1);
            out[k] = inv > 10 ? Math.max(0.0F, best - last) : best;
            if (snaps != null && k < SNAP) {
                snaps[k] = s.copy();
            }
        }
        if (snaps != null) {
            zeroCycle(w, d, c, ex, off, out, snaps, invul, breakable, griefing, cache);
        }
        return out;
    }

    /**
     * zero cycle(旋回中): 今の旋回の候補の tick ごとに「ここで爆破して +1 も入れたら、次の旋回でベッドが壊されないか」を調べる。
     * 爆破が早い = 押し上げが弱い = ドラゴンが低いまま → 次の旋回でベッドが壊される。遅い = 強く押し上げる = 高くなる。
     * +1 は無敵が明けてから 4 tick の中で一番強い tick に入れるとみなす。
     * 狙う瞬間 = 次の旋回も爆破できる候補の中で一番強い tick(全部だめなら一番強い tick)。
     */
    private void zeroCycle(ServerWorld w, EnderDragonEntity d, Vec3d c, int[] ex, double[][] off, float[] out, Sim[] snaps,
                           int invul, boolean breakable, boolean griefing, java.util.Map<Long, Boolean> cache) {
        // 今の旋回: 頭が近づいて、一番近いところから 5 ブロック以上離れるまで
        int passEnd = -1;
        double minD = Double.MAX_VALUE;
        for (int k = 0; k < SNAP && snaps[k] != null; k++) {
            double dd = predictedDist[k];
            if (Double.isNaN(dd)) {
                break;
            }
            minD = Math.min(minD, dd);
            if (minD < 8.0D && dd > minD + PASS_HYST) {
                passEnd = k;
                break;
            }
        }
        // 狙っていた tick が「今」になったら、そのまま今を狙う(候補は先の tick だけなので、ここで
        // 1つ後ろの tick に移ると、カウントの間隔がばらつく)
        if (zeroAbs != Long.MIN_VALUE && zeroAbs - tickCounter == -1) {
            zeroNow = true;
            return;
        }
        if (passEnd < 0) {
            return;
        }
        byte[] safe = new byte[H];
        int bestSafe = -1;
        int bestAny = -1;
        for (int k = 0; k < passEnd; k++) {
            if (out[k] < BEAT_MIN || snaps[k] == null) {
                continue;
            }
            if (bestAny < 0 || out[k] > out[bestAny]) {
                bestAny = k;
            }
            byte r = nextPass(w, d, c, ex, off, snaps[k].copy(), invul - (k + 1), breakable, griefing, cache);
            safe[k] = r;
            if (r == SAFE && (bestSafe < 0 || out[k] > out[bestSafe])) {
                bestSafe = k;
            }
        }
        zeroSafe = safe;
        int pick = bestSafe >= 0 ? bestSafe : bestAny;
        // 前に選んだ tick がまだ大丈夫で、一番強いのと 2 以内なら変えない(予測が少し動くたびに狙いが前後して、
        // カウントの間隔がばらつき、押すのが遅れていた)
        long prevK = zeroAbs == Long.MIN_VALUE ? -1L : zeroAbs - tickCounter;
        if (zeroAbs != Long.MIN_VALUE && prevK >= 0 && prevK < passEnd && safe[(int) prevK] == (bestSafe >= 0 ? 1 : safe[(int) prevK])
                && pick >= 0 && out[(int) prevK] >= out[pick] - 2.0F) {
            pick = (int) prevK;
        }
        zeroMark = pick;
        zeroAbs = pick >= 0 ? tickCounter + pick : Long.MIN_VALUE;
    }

    /** zeroSafe の値: 次の旋回も爆破できる / ベッドが壊される / 分からない(予測が途中で止まった) */
    static final byte SAFE = 1;
    static final byte UNSAFE = 2;
    static final byte UNKNOWN = 3;

    /**
     * 爆破(と +1)の後、次の旋回で爆破できるか(ベッドが壊される前に一番強いところを越える、または壊されない)。
     */
    static byte nextPass(ServerWorld w, EnderDragonEntity d, Vec3d c, int[] ex, double[][] off, Sim s, int inv,
                                      boolean breakable, boolean griefing, java.util.Map<Long, Boolean> cache) {
        s.knockback(w, c, ex, d);
        // +1: 無敵の残りが 10 を超えていれば 1発目でタイマーは戻らない、10 以下なら 20 に戻る
        int timer = inv > 10 ? inv : 20;
        int j0 = Math.max(1, timer - 10);
        Sim best = null;
        float bestV = -1.0F;
        for (int j = 1; j <= j0 + 3; j++) {
            if (!s.step()) {
                return UNKNOWN;
            }
            if (breakable && overlapsTarget(s.pp, off, ex)) {
                return UNSAFE;
            }
            s.slowed = slowedAt(w, s.pp, off, c, griefing, cache);
            if (j >= j0) {
                float v = headDamage(w, d, c, ex, s.pp, off);
                if (v > bestV) {
                    bestV = v;
                    best = s.copy();
                }
            }
        }
        if (best != null && bestV > 0.0F) {
            s = best;
            s.knockback(w, c, ex, d);
        }
        // 次の旋回: 一度 12 ブロックより離れてから近づき、一番強いところを越えるまで
        boolean left = false;
        float peak = 0.0F;
        boolean falling = false;
        for (int k = 0; k < 120; k++) {
            if (!s.step()) {
                return UNKNOWN;
            }
            double hx = s.pp[0][0] + off[0][0] - c.x;
            double hy = s.pp[0][1] + off[0][1] - c.y;
            double hz = s.pp[0][2] + off[0][2] - c.z;
            double dist = Math.sqrt(hx * hx + hy * hy + hz * hz);
            if (!left) {
                left = dist > 12.0D;
            }
            if (breakable && overlapsTarget(s.pp, off, ex)) {
                // 壊される前に一番強いところを越えていれば、その旋回でも爆破できる
                return left && falling && peak >= BEAT_MIN ? SAFE : UNSAFE;
            }
            s.slowed = slowedAt(w, s.pp, off, c, griefing, cache);
            if (left && dist < POWER2) {
                float v = headDamage(w, d, c, ex, s.pp, off);
                if (v > peak) {
                    peak = v;
                    falling = false;
                } else if (v < peak) {
                    falling = true;
                }
            }
            if (left && falling && dist > POWER2) {
                return SAFE; // 壊されずに次の旋回を越えた
            }
        }
        return UNKNOWN;
    }

    static float headDamage(ServerWorld w, Entity ctx, Vec3d c, int[] ex, double[][] pp, double[][] off) {
        return boxDamage(w, ctx, c, ex, pp[0][0] + off[0][0], pp[0][1] + off[0][1], pp[0][2] + off[0][2], 1.0D, 1.0D, true, 0.0F);
    }

    /** 頭(0)・首(1)・胴(2)の当たり判定が、ベッド(アンカー)のブロックに入るか(destroyBlocks と同じ floor の範囲) */
    static boolean overlapsTarget(double[][] pp, double[][] off, int[] ex) {
        for (int i = 0; i < 3; i++) {
            double px = pp[i][0] + off[i][0];
            double py = pp[i][1] + off[i][1];
            double pz = pp[i][2] + off[i][2];
            double hw = SIZE[i][0] / 2.0D;
            int x1 = MathHelper.floor(px - hw);
            int x2 = MathHelper.floor(px + hw);
            int y1 = MathHelper.floor(py);
            int y2 = MathHelper.floor(py + SIZE[i][1]);
            int z1 = MathHelper.floor(pz - hw);
            int z2 = MathHelper.floor(pz + hw);
            for (int j = 0; j + 2 < ex.length; j += 3) {
                if (ex[j] >= x1 && ex[j] <= x2 && ex[j + 1] >= y1 && ex[j + 1] <= y2 && ex[j + 2] >= z1 && ex[j + 2] <= z2) {
                    return true;
                }
            }
        }
        return false;
    }

    // ------------------------------------------------------------ 音でタイミングを教える

    /** 拍: 押す瞬間の 0.6・0.4・0.2 秒前に低い音、押す瞬間に高い音(音符ブロックのベル) */
    static final long[] BEAT_BEFORE_MS = {600, 400, 200, 0};
    static final float[] BEAT_PITCH = {0.7F, 0.84F, 1.0F, 1.5F};
    /** この値以上のダメージが見込めるときだけ鳴らす */
    static final float BEAT_MIN = 20.0F;

    /** 全体を 1 tick(50ms)遅らせる(そのままだと早く聞こえる)。細かい分は設定の調整で */
    static final long BASE_DELAY_MS = 50L;
    /** 音量(PositionedSoundInstance.master(音, 高さ) の音量 0.25 では小さいので、最大の 1.0 で鳴らす) */
    static final float BEAT_VOLUME = 1.0F;

    /**
     * サーバー(エンドの tick の終わり、時刻 endNanos): 狙う瞬間までの rem から、「狙う tick の状態で爆発するクリック」が
     * サーバーに届く時間の始まりを出す。
     * 内蔵サーバーはクリック(パケット)を tick と tick の間の待ち時間に処理する。tick の最中に届いたものはその tick の後に処理されるので、
     * tick T の始まりから T+1 の始まりまでに届いたクリックが「tick T の終わりの位置」で爆発する(記録の 81 発で確認:
     * tick T の終わりの 3ms 前〜42ms 後のクリックが T、47ms 後のものは T+1 だった)。
     */
    private void beats(EnderDragonEntity d, boolean ok, int mark, float best, long endNanos) {
        int phase = OneCycleJudge.phaseOf(d);
        if (!PracticeConfig.damageWaveSound || !ok || d == null || mark < 0 || best < BEAT_MIN
                || (phase != LANDING && phase != HOLDING)) {
            beatCue = null;
            return;
        }
        int rem = mark + 1;
        float factor = dev.acedia.mcsrpractice.speed.GameSpeed.factor();
        long tickNs = WaveAudioTiming.serverTickNanos(factor);
        // 受付時間は「狙う tick の始まり」から「次の tick の始まり」まで。
        // tick の終わりからにすると、クライアントの tick がサーバーの tick の最中に来る位置関係のとき、1つ後ろの tick に入る)
        long start = lastTickStartNanos;
        if (start == 0L || endNanos - start > tickNs || endNanos < start) {
            start = endNanos - 8_000_000L; // 測れなければ tick の長さ 8ms とみなす
        }
        beatCue = new BeatCue(start + (rem - 1) * tickNs, tickCounter + rem, factor);
    }

    /**
     * クライアント(毎フレーム): 拍を鳴らす。
     * 右クリックはクライアントの tick の中で処理されて、すぐサーバーに届く。なので受付時間の中に入るクライアントの tick c を求め、
     * その1つ前の tick から c までの間(50ms)に押せばよい → 高い音はその真ん中(c - 25ms)+ 調整(設定、ms)。
     * 低い音はその 0.6・0.4・0.2 秒前。狙う tick が2以上ずれたら数え直す。
     * 押した瞬間が分かったら、真ん中からのずれ(ms)を出す(±25ms 以内なら狙った tick に入っている)。
     */
    /** サーバー: ベッド・アンカーの爆発(ExplosionMixin。エンドだけ) */
    public void onExplosion(net.minecraft.world.explosion.Explosion ex) {
        try {
            net.minecraft.world.World w = ((dev.acedia.mcsrpractice.mixin.ExplosionAccessor) ex).mcsrpractice$getWorld();
            if (!(w instanceof ServerWorld) || w.getRegistryKey() != net.minecraft.world.World.END
                    || ex.getDamageSource() == null || !"badRespawnPoint".equals(ex.getDamageSource().getName())) {
                return;
            }
        } catch (RuntimeException e) {
            return;
        }
        explodedPress = pressNanos;
        explodedNanos = System.nanoTime();
        WaveRecorder.INSTANCE.boom();
    }

    /** 数えている途中の拍を捨てる */
    private void resetCount() {
        beatsPlayed = 0;
        playedFor = Long.MIN_VALUE;
        lastIgnored = Long.MIN_VALUE;
        commitWin = commitCenter = commitGo = lastGoCenter = 0L;
        cooldownUntil = 0L;
        pressOffsetMs = Integer.MIN_VALUE;
        lastExplodedSeen = explodedNanos;
    }

    public void frame(MinecraftClient mc) {
        long now = System.nanoTime();
        float factor = dev.acedia.mcsrpractice.speed.GameSpeed.factor();
        long tickNs = WaveAudioTiming.clientTickNanos(factor);
        if (mc.isPaused()) {
            // 一時停止中はサーバーが次のタイミングを出さない。前のものを捨てて、再開したら数え直す
            beatCue = null;
            resetCount();
            return;
        }
        if (factor != audioFactor) {
            // A count projected at the previous speed cannot be reused across a speed switch.
            audioFactor = factor;
            resetCount();
        }
        BeatCue cue = beatCue;
        if (WaveAudioTiming.expired(cue == null ? 0L : cue.windowNanos, now, tickNs)) {
            cue = null; // サーバーの tick が止まっている(ワールドを出た後など)
        }
        if (cue != null && cue.factor != factor) return; // wait for a server sample at this speed
        // 爆発した: 押したずれを出す / まだ先の拍は止める
        long exN = explodedNanos;
        if (exN != 0L && exN != lastExplodedSeen) {
            lastExplodedSeen = exN;
            onExploded(exN, explodedPress, now);
        }
        long ct = clientTickNanos;
        if (ct == 0L || clientTickFactor != factor || now < cooldownUntil) {
            return;
        }
        long win = cue == null ? 0L : cue.windowNanos;
        long target = cue == null ? Long.MIN_VALUE : cue.targetTick;
        // 1つの旋回につき1回のカウント: 鳴らし始めたら、狙う tick が3以内の動きなら追いかけ、
        // それより大きく飛んだ(別の旋回を指した)ら無視して、鳴らし始めたものを最後まで鳴らす。
        // 同じ tick の時刻のずれ(サーバーの遅れ)はいつでも追いかけるが、別の tick への変更は最後の低い音の後は受けない
        if (beatsPlayed == 0) {
            if (win == 0L) {
                return;
            }
            playedFor = target;
            commitWin = win;
        } else if (win != 0L && target == playedFor) {
            commitWin = win;
        } else if (win != 0L && target != Long.MIN_VALUE && playedFor != Long.MIN_VALUE && Math.abs(target - playedFor) <= 3 && (beatsPlayed & 4) == 0) {
            playedFor = target;
            commitWin = win;
        } else if (win != 0L && target != lastIgnored) {
            // 鳴らし始めた後に別の旋回へ飛んだ(無視する)
            lastIgnored = target;
        }
        win = commitWin;
        // 受付時間の始まり以降で最初のクライアントの tick
        long center = WaveAudioTiming.inputCenter(win, ct, tickNs);
        lastInputPeriod = tickNs;
        long go = center + BASE_DELAY_MS * 1_000_000L;
        commitCenter = center;
        commitGo = go;
        for (int i = 0; i < BEAT_BEFORE_MS.length; i++) {
            int bit = 1 << i;
            if ((beatsPlayed & bit) != 0) {
                continue;
            }
            long at = go - BEAT_BEFORE_MS[i] * 1_000_000L;
            if (now < at) {
                break; // まだ(後ろの拍もまだ)
            }
            beatsPlayed |= bit;
            if (i == BEAT_BEFORE_MS.length - 1) {
                // 高い音まで済んだら、1秒は次のカウントを始めない(同じ旋回で何度も鳴らないように)
                cooldownUntil = go + 1_000_000_000L;
                beatsPlayed = 0;
                playedFor = Long.MIN_VALUE;
                lastGoCenter = center;
            }
            if (now - at > 80_000_000L) {
                continue;
            }
            try {
                mc.getSoundManager().play(net.minecraft.client.sound.PositionedSoundInstance.master(
                        net.minecraft.sound.SoundEvents.BLOCK_NOTE_BLOCK_PLING, BEAT_PITCH[i], BEAT_VOLUME));
            } catch (RuntimeException ignored) {
                // 音が鳴らなくても表示は続ける
            }
        }
    }

    /**
     * 爆発した瞬間(クライアント側で気づいた時)。押したずれ = 右ボタンを押した本当の瞬間 - 押す範囲の真ん中。
     * 範囲の真ん中は、カウント中ならそのカウントのもの、終わった直後なら最後のもの。
     * 高い音より 0.1 秒以上前に爆発したら、残りの拍は鳴らさない(もう意味がないので)
     */
    private void onExploded(long exN, long press, long now) {
        long center = beatsPlayed != 0 ? commitCenter : lastGoCenter;
        if (press != 0L && exN - press >= 0L && exN - press < Math.max(200_000_000L, lastInputPeriod + 50_000_000L) && center != 0L
                && Math.abs(press - center) < Math.max(400_000_000L, lastInputPeriod * 2)) {
            pressInputPeriod = lastInputPeriod;
            pressOffsetMs = (int) Math.round((press - center) / 1.0E6D);
            pressOffsetAt = System.currentTimeMillis();
        }
        if (beatsPlayed != 0 && commitGo - exN > 100_000_000L) {
            beatsPlayed = 0;
            playedFor = Long.MIN_VALUE;
            cooldownUntil = now + 500_000_000L;
        }
    }

    /** 旋回の区切りの「遠ざかってから近づき始めた」判定の幅(ブロック) */
    static final double PASS_HYST = 5.0D;

    /**
     * 「ベッドが壊される旋回の1つ前の旋回」の一番強い瞬間を探す。
     * 旋回はダメージの山ではなく、頭と爆発の中心の距離で区切る(ダメージの山は谷が浅いと2つの旋回が1つに見えて、音が鳴らないことがあった)。
     * 距離が一番遠くなったところ(遠ざかる → 近づくに変わった点、5 ブロックの幅を持たせる)で区切る。
     * 記録で、1回の旋回の中で頭が2回近づく(一番近づいた 8 tick ほど後にもう一度、距離 2〜6 ブロックの往復)ことが分かったので、
     * 幅を 5 にしてこの2回を1つの旋回として扱う(旋回と旋回の間は 12 ブロックほど離れる)。
     * 最後の区間 = ベッドが壊される旋回。その中で壊される前に山を越えるならその山、そうでなければ1つ前の区間の中でダメージが
     * 一番大きい tick を返す(c の番号: 0 = 今)。
     * 壊されるのが予測の外、または区切りが1つもない(1つ前の旋回が予測の中にない)なら -1。
     * 壊されないとき(アンカー、またはモブによる破壊が OFF)は、予測の中で一番強い tick(unbrokenPeak)
     */
    static int safePass(float now, float[] fut, int destroyIdx, double distNow, double[] dist) {
        if (destroyIdx < 0) {
            return unbrokenPeak(now, fut);
        }
        int n = Math.min(fut.length, destroyIdx) + 1;
        float[] c = new float[n];
        double[] dd = new double[n];
        c[0] = now;
        dd[0] = distNow;
        for (int i = 1; i < n; i++) {
            c[i] = fut[i - 1] < 0 ? 0.0F : fut[i - 1];
            dd[i] = Double.isNaN(dist[i - 1]) ? dd[i - 1] : dist[i - 1];
        }
        java.util.List<Integer> cuts = new java.util.ArrayList<>();
        boolean receding = false;
        double ext = dd[0];
        int extIdx = 0;
        for (int i = 1; i < n; i++) {
            if (!receding) {
                if (dd[i] < ext) {
                    ext = dd[i];
                    extIdx = i;
                } else if (dd[i] > ext + PASS_HYST) {
                    receding = true;
                    ext = dd[i];
                    extIdx = i;
                }
            } else {
                if (dd[i] > ext) {
                    ext = dd[i];
                    extIdx = i;
                } else if (dd[i] < ext - PASS_HYST) {
                    cuts.add(extIdx);
                    receding = false;
                    ext = dd[i];
                    extIdx = i;
                }
            }
        }
        // 壊される旋回でも、壊される前に山を越える(一番強いところの後に下がってから壊される)なら、そこが最後の機会
        int lastStart = cuts.isEmpty() ? 0 : cuts.get(cuts.size() - 1);
        int m = lastStart;
        for (int i = lastStart; i < n; i++) {
            if (c[i] > c[m]) {
                m = i;
            }
        }
        if (m < n - 2 && c[m] >= BEAT_MIN) {
            return m;
        }
        if (cuts.isEmpty()) {
            return -1;
        }
        int end = cuts.get(cuts.size() - 1);
        int start = cuts.size() >= 2 ? cuts.get(cuts.size() - 2) : 0;
        int best = start;
        for (int i = start; i <= end; i++) {
            if (c[i] > c[best]) {
                best = i;
            }
        }
        return best;
    }

    /**
     * 壊されないときの狙い: 予測が続く範囲で一番強い tick(c の番号: 0 = 今)。
     * 予測が範囲の端(H tick 先)まで続いていて、その端が一番強いなら、まだ強くなるかもしれないので決めない(-1)。
     * 一番強くても BEAT_MIN に届かなければ -1
     */
    static int unbrokenPeak(float now, float[] fut) {
        int valid = fut.length;
        while (valid > 0 && fut[valid - 1] < 0) {
            valid--;
        }
        int best = 0;
        float bv = now;
        for (int i = 0; i < valid; i++) {
            if (fut[i] > bv) {
                bv = fut[i];
                best = i + 1;
            }
        }
        if (bv < BEAT_MIN) {
            return -1;
        }
        if (valid == fut.length && best >= valid - 1) {
            return -1;
        }
        return best;
    }

    /** AbstractPhase.method_6847 の既定: 0.7 / min(f, 40) / f */
    static float defaultTurn(double vx, double vz) {
        float f = (float) Math.sqrt(vx * vx + vz * vz) + 1.0F;
        float g = Math.min(f, 40.0F);
        return 0.7F / g / f;
    }

    static float speedTurn(double vx, double vz) {
        float f = (float) Math.sqrt(vx * vx + vz * vz) + 1.0F;
        float g = Math.min(f, 40.0F);
        return g / f;
    }

    /** 予測した位置の部位のダメージ(頭は細かく、他は格子を間引いて) */
    static float boxDamage(ServerWorld w, Entity ctx, Vec3d c, int[] ex, double px, double py, double pz,
                                   double width, double height, boolean head, float beat) {
        double dx = px - c.x;
        double dy = py - c.y;
        double dz = pz - c.z;
        double wd = Math.sqrt(dx * dx + dy * dy + dz * dz) / POWER2;
        if (wd > 1.0D || adjust(formula(1.0D - wd), head) <= beat) {
            return 0.0F;
        }
        Box b = new Box(px - width / 2, py, pz - width / 2, px + width / 2, py + height, pz + width / 2);
        double ac = (1.0D - wd) * exposure(w, c, b, ctx, ex, head ? 1 : 2);
        return adjust(formula(ac), head);
    }

    static float wrap(float deg) {
        float f = deg % 360.0F;
        if (f >= 180.0F) {
            f -= 360.0F;
        }
        if (f < -180.0F) {
            f += 360.0F;
        }
        return f;
    }

    static double wrapD(double deg) {
        double f = deg % 360.0D;
        if (f >= 180.0D) {
            f -= 360.0D;
        }
        if (f < -180.0D) {
            f += 360.0D;
        }
        return f;
    }

    // ------------------------------------------------------------ 表示用

    /** 古い順に n 個。値がない tick は -1(実際に入る値) */
    public float[] effective(int n) {
        return copy(eff, n);
    }

    /** 古い順に n 個。無敵時間を考えない値 */
    public float[] rawValues(int n) {
        return copy(raw, n);
    }

    private float[] copy(float[] src, int n) {
        int c = count;
        float[] out = new float[n];
        for (int k = 0; k < n; k++) {
            int idx = c - n + k;
            if (idx < 0 || c - idx > N) {
                out[k] = -1.0F;
                continue;
            }
            int i = idx % N;
            out[k] = has[i] ? src[i] : -1.0F;
        }
        return out;
    }
}
