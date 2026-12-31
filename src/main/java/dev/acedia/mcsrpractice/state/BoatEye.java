package dev.acedia.mcsrpractice.state;

import dev.acedia.mcsrpractice.McsrPracticeClient;
import dev.acedia.mcsrpractice.config.PracticeConfig;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EyeOfEnderEntity;
import net.minecraft.entity.vehicle.BoatEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.io.BufferedWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Locale;

/**
 * 精密角度とボート測量(②)。
 *
 * <pre>
 * 仕組み(デコンパイル済みソース + Ninjabrain Bot のソースより):
 * - マウス: d = 感度*0.6+0.2、1カウントで yaw += d^3 * 8 * 0.15 (float に丸めて足す)
 * - ボートの向きはスポーンパケットで 1/256 回転(1.40625°)単位に丸められる。
 *   ClientPlayerEntity.startRiding がボートに乗った瞬間に yaw = ボートの向き にする
 *   → 乗った瞬間の yaw は 1.40625 の倍数。以後マウスを動かすと「倍数 + n × 1カウント」だけを取る
 * - F3+C は yaw を小数2桁で書き出す。Ninjabrain はボートの角度と感度から、2桁の値を
 *   「ボート角度 + round((値 - ボート角度) / 1カウント) × 1カウント」に戻して正確な yaw を得る
 * - 感度 0.07446537 なら 1カウント = 0.0175781248° ≒ 1.40625/80。倍数がすべて float で正確に表せるので、
 *   何回動かしても格子からずれない
 * - Ninjabrain は最後に 0.000824 × sin(角度+45°) を引く(エンティティ移動パケットの丸めの補正)
 * - 縦長解像度のピクセル補正: 1px = atan(2·tan(15°)/高さ) / cos(pitch) 度 (FOV 30 前提)
 * - アイは要塞の (チャンク×16 + 8) を向く(1.19 未満)。サーバー側で moveTowards に渡される座標を読む
 * </pre>
 */
public final class BoatEye {
    public static final BoatEye INSTANCE = new BoatEye();

    public enum BoatStatus {
        NONE("§7未登録"),
        VALID("§a緑"),
        ERROR("§c赤");

        public final String label;

        BoatStatus(String label) {
            this.label = label;
        }
    }

    /** ボートのアイコンの色 = 今この瞬間にアイを投げて測量できるか */
    public enum Readiness {
        GRAY(new int[]{150, 150, 150}, "ボート角度が未登録"),
        BLUE(new int[]{70, 140, 255}, "乗った直後。F3+C でボート角度を登録"),
        GREEN(new int[]{70, 230, 90}, "今投げてよい"),
        /** 前の黄(位置が未送信だが 0.5px 未満)も赤にまとめた。今投げて正しく測れないものは全部赤 */
        RED(new int[]{255, 60, 60}, "動いている / 位置が未送信 / デシンク / 角度NG");

        public final int[] rgb;
        public final String meaning;

        Readiness(int[] rgb, String meaning) {
            this.rgb = rgb;
            this.meaning = meaning;
        }
    }

    public Readiness readiness = Readiness.GRAY;
    /** 自分(乗っていれば乗り物)が水平に動いているか */
    public boolean moving;
    private double prevX = Double.NaN;
    private double prevZ = Double.NaN;
    /** 今投げたら、アイの見た目が何pxずれるか(位置のずれから) */
    public double predictedPx;

    /** Readiness must use this tick's angle even while the expensive ranking panel is cached. */
    private boolean currentAngleOk(float yaw, double sensitivity) {
        double offset = latticeOffset(yaw, boatAngle, stepDegrees(sensitivity));
        return boatStatus == BoatStatus.VALID && !Double.isNaN(offset) && Math.abs(offset) < 0.02D;
    }

    /**
     * 角度ができているか(コンパス)。起点は、ボートに乗ったならそのボートの角度、一度も乗っていなければ 0°
     * (Ninjabrain の「緑(角度 0)」と同じ考え方)。今の yaw がその起点からマウスの刻みに乗っていれば OK。
     * ネザーポータル・パールで 360° 単位で巻き戻されても向きは同じなので、360° ずらした値も見る
     */
    private boolean angleFromOrigin(float yaw, double sensitivity) {
        if (boatStatus == BoatStatus.ERROR) {
            return false;
        }
        float origin = boatStatus == BoatStatus.VALID ? boatAngle : 0.0F;
        double step = stepDegrees(sensitivity);
        for (int k = -4; k <= 4; k++) {
            double counts = ((double) yaw + 360.0D * k - origin) / step;
            if (Math.abs(counts - Math.round(counts)) < 0.02D) {
                return true;
            }
        }
        return false;
    }

    /**
     * 今投げたら、アイが画面の位置から出るか(鉄ブーツ。投げた後の判定と同じ物差し)。
     * アイはサーバー側のプレイヤーの位置から出るので、画面の位置とサーバーの位置を直接比べる。
     * ずれが、12 ブロック先のアイの見た目で 0.5px 未満なら OK(投げた後の「ごくわずかなずれ」と同じ)
     */
    private static boolean throwWouldSync(MinecraftClient mc, BlockPos stronghold) {
        net.minecraft.server.network.ServerPlayerEntity sp = ServerView.player(mc);
        if (sp == null) {
            return true;
        }
        double ox = sp.getX() - mc.player.getX();
        double oz = sp.getZ() - mc.player.getZ();
        if (ox * ox + oz * oz < 1.0E-12D) {
            return true;
        }
        double yaw = Math.toRadians(mc.player.yaw);
        double dx = stronghold == null ? -Math.sin(yaw) : stronghold.getX() - mc.player.getX();
        double dz = stronghold == null ? Math.cos(yaw) : stronghold.getZ() - mc.player.getZ();
        double len = Math.sqrt(dx * dx + dz * dz);
        if (len <= 0) {
            return false;
        }
        double lateral = (ox * dz - oz * dx) / len;
        double along = (ox * dx + oz * dz) / len;
        double distance = stronghold == null ? 12.0D : eyeTravelDistance(dx, dz);
        return withinStd(Math.sqrt(ox * ox + oz * oz), apparentPixels(Math.abs(lateral), distance + along));
    }

    /**
     * 同期のずれが測量に影響しないか。アイの見た目の向きのずれが、今の測量方法の標準偏差の 0.1 倍未満なら OK。
     * (までの「0.5px 未満」は、縦長解像度 16384 で 0.00094°。ボート測量の標準偏差 0.0007° の 1.3 倍あり、
     * ボート測量では影響が出る大きさだった。通常の測量の 0.03° に対しては 0.03 倍で影響はない)
     */
    private static boolean withinStd(double offsetBlocks, double apparentPx) {
        if (offsetBlocks < 1.0E-6D) {
            return true;
        }
        if (Double.isNaN(apparentPx)) {
            return false;
        }
        double std = PracticeConfig.boatMeasure ? PracticeConfig.nbBoatStd : PracticeConfig.nbStd;
        return apparentPx * pixelDegrees(0.0D) < 0.1D * std;
    }

    /** 同期できているか(鉄ブーツ)・角度ができているか(コンパス)。null = 分からない */
    public Boolean syncOk;
    public boolean angleOk;
    /** 投げた後は、投げた瞬間の同期と「投げてから動いていないか」で決める(F3+C で測るまで) */
    private Target frozenTarget;
    private boolean frozen;
    private boolean movedSinceThrow;
    /** 投げてから F3+C までに、これより時間がたったら投げた後の判定をやめる */
    private static final long FROZEN_MS = 30000L;

    private static double latticeOffset(float yaw, float origin, double step) {
        double counts = (yaw - origin) / step;
        return counts - Math.round(counts);
    }

    private void updateReadiness(MinecraftClient mc) {
        SyncMonitor sm = SyncMonitor.INSTANCE;
        // 動いている間は、アイの出る位置と F3+C の位置がずれるので測れない
        net.minecraft.entity.Entity body = mc.player.getVehicle() != null ? mc.player.getVehicle() : mc.player;
        double mx = body.getX() - prevX;
        double mz = body.getZ() - prevZ;
        moving = !Double.isNaN(prevX) && mx * mx + mz * mz > 1.0E-8D;
        prevX = body.getX();
        prevZ = body.getZ();
        double yaw = Math.toRadians(mc.player.yaw);
        Target target = currentTarget(mc);
        double dx = target == null ? -Math.sin(yaw) : target.stronghold.getX() - (mc.player.getX() - sm.unsentX);
        double dz = target == null ? Math.cos(yaw) : target.stronghold.getZ() - (mc.player.getZ() - sm.unsentZ);
        double len = Math.sqrt(dx * dx + dz * dz);
        double lateral = len > 0 ? (-sm.unsentX * dz + sm.unsentZ * dx) / len : 0;
        double along = len > 0 ? (-sm.unsentX * dx - sm.unsentZ * dz) / len : 0;
        double distance = target == null ? 12.0D : eyeTravelDistance(dx, dz);
        predictedPx = apparentPixels(lateral, distance + along);
        // 位置を送っていないかは横(x・z)だけで見る(y だけのずれは横の角度に効かない)
        boolean unsentHorizontal = sm.unsentX * sm.unsentX + sm.unsentZ * sm.unsentZ > 1.0E-12D;
        boolean syncNg = moving || sm.persistentServerDiff() || unsentHorizontal;
        // 鉄ブーツ(同期)とコンパス(角度)
        angleOk = angleFromOrigin(mc.player.yaw, mc.options.mouseSensitivity);
        Target thrown = target;
        if (thrown != null && thrown != frozenTarget && thrown.sync != null) {
            frozenTarget = thrown;
            frozen = true;
            movedSinceThrow = false;
        }
        if (frozen && (lastMeasurementMs > frozenTarget.ms || System.currentTimeMillis() - frozenTarget.ms > FROZEN_MS)) {
            frozen = false;
        }
        if (frozen && moving) {
            movedSinceThrow = true;
        }
        if (mc.getServer() == null) {
            syncOk = null; // マルチプレイは非対応
        } else if (frozen) {
            syncOk = withinStd(frozenTarget.offset, frozenTarget.apparentPx) && !movedSinceThrow;
        } else {
            syncOk = !moving && throwWouldSync(mc, target == null ? null : target.stronghold);
        }
        // 「ボートの角度」「同期」を別々に ON/OFF できる。OFF のものは色に入れない
        boolean angleCheck = PracticeConfig.boatMeasure && PracticeConfig.boatAngleCheck;
        boolean syncShown = PracticeConfig.boatSyncCheck && syncNg;
        if (!angleCheck) {
            // 通常の測量・ボートの角度を見ないとき
            readiness = syncShown ? Readiness.RED : Readiness.GREEN;
        } else if (boatStatus == BoatStatus.NONE
                || (awaitingRegistration && mc.player.getVehicle() instanceof BoatEntity)
                || syncShown || !currentAngleOk(mc.player.yaw, mc.options.mouseSensitivity)) {
            readiness = Readiness.RED;
        } else {
            readiness = Readiness.GREEN;
        }
    }

    /** 投げたときに同期していたか */
    public enum EyeSync {
        /** 画面の位置 = アイの出た位置 */
        SYNCED("§a", "同期", new int[]{80, 255, 110}),
        /** ずれているが、アイの見た目の向きへの影響は 0.5px 未満 */
        SLIGHT("§e", "わずかにずれ", new int[]{255, 220, 60}),
        /** アイの見た目の向きが 0.5px 以上ずれる */
        DESYNC("§c", "デシンク", new int[]{255, 50, 50});

        public final String color;
        public final String label;
        public final int[] rgb;

        EyeSync(String color, String label, int[] rgb) {
            this.color = color;
            this.label = label;
            this.rgb = rgb;
        }
    }

    /** サーバー側で決まったアイの行き先と、投げたときの同期状態 */
    public static final class Target {
        public final BlockPos stronghold;
        public final int eyeId;
        public final double eyeX;
        public final double eyeZ;
        /** 投げた(右クリックした)瞬間の画面上の自分の位置 */
        public final double clientX;
        public final double clientZ;
        public final World serverWorld;
        public final long ms;
        /** アイの出た位置 - 画面上の位置 (水平の距離) */
        public final double offset;
        /** 要塞方向に対して横向きのずれ(右が+) */
        public final double lateral;
        /** 12ブロック先まで飛んだアイの見た目の向きのずれ(px) */
        public final double apparentPx;
        public final EyeSync sync;

        Target(BlockPos stronghold, int eyeId, double eyeX, double eyeZ, double clientX, double clientZ, World serverWorld) {
            this.stronghold = stronghold;
            this.eyeId = eyeId;
            this.eyeX = eyeX;
            this.eyeZ = eyeZ;
            this.clientX = clientX;
            this.clientZ = clientZ;
            this.serverWorld = serverWorld;
            this.ms = System.currentTimeMillis();
            if (Double.isNaN(clientX)) {
                offset = Double.NaN;
                lateral = Double.NaN;
                apparentPx = Double.NaN;
                sync = null;
                return;
            }
            double ox = eyeX - clientX;
            double oz = eyeZ - clientZ;
            offset = Math.sqrt(ox * ox + oz * oz);
            double dx = stronghold.getX() - eyeX;
            double dz = stronghold.getZ() - eyeZ;
            double len = Math.sqrt(dx * dx + dz * dz);
            // 進行方向 (dx,dz) に対する横のずれ。yaw が増える向き(右)を +
            lateral = len > 0 ? (ox * dz - oz * dx) / len * -1.0D : 0.0D;
            // 画面の位置から見ると、12ブロック先のアイは lateral/12 ラジアンだけ横に見える
            double along = len > 0 ? (ox * dx + oz * dz) / len : 0.0D;
            apparentPx = apparentPixels(lateral, eyeTravelDistance(dx, dz) + along);
            if (offset < 1.0E-6D) {
                sync = EyeSync.SYNCED;
            } else if (apparentPx < 0.5D) {
                sync = EyeSync.SLIGHT;
            } else {
                sync = EyeSync.DESYNC;
            }
        }
    }

    /** 右クリックした瞬間の記録(クライアントスレッド) */
    private static volatile double[] lastUse;
    private static volatile long lastUseMs;
    /** 最近投げたアイ(色つきの枠用) */
    private static final java.util.List<Target> RECENT = new java.util.concurrent.CopyOnWriteArrayList<>();

    public static void onUseItem(net.minecraft.entity.player.PlayerEntity player, net.minecraft.util.Hand hand) {
        net.minecraft.item.ItemStack stack = player.getStackInHand(hand);
        if (stack != null && stack.getItem() == net.minecraft.item.Items.ENDER_EYE) {
            lastUse = new double[]{player.getX(), player.getZ()};
            lastUseMs = System.currentTimeMillis();
        }
    }

    /** 飛んでいるアイと、投げたときの同期状態(10秒以内) */
    public static java.util.List<Target> recentEyes() {
        long now = System.currentTimeMillis();
        RECENT.removeIf(t -> now - t.ms > 10000L);
        return RECENT;
    }

    /** 今のワールドの、このエンティティに対応する投げたアイ。別ワールドの記録や同じIDの別のエンティティは返さない */
    public static Target eyeTargetFor(MinecraftClient mc, Entity e) {
        if (mc == null || mc.world == null || !(e instanceof EyeOfEnderEntity)) {
            return null;
        }
        World serverWorld = ServerView.world(mc);
        if (serverWorld == null) {
            return null;
        }
        for (Target t : recentEyes()) {
            if (t.eyeId == e.getEntityId() && t.serverWorld == serverWorld && t.sync != null) {
                return t;
            }
        }
        return null;
    }

    /** ある向き・位置で F3+C を押したときの Ninjabrain の結果の予想 */
    public static final class Analysis {
        public float yaw;
        public float pitch;
        public double x2;
        public double z2;
        public double f3cYaw;
        /** Ninjabrain が F3+C の2桁から戻す yaw (ボートが緑のとき) */
        public double reconstructed;
        public boolean usesBoat;
        /** 戻した yaw と本当の yaw の差 */
        public double reconstructError;
        /** Ninjabrain の補正(sin)を引いた後の角度 */
        public double nbAngle;
        public double pxDeg;
        public double step;
        public double stepPx;
        /** 格子(ボート角度 + n カウント)からのずれ(カウント単位)。ボート未登録なら NaN */
        public double latticeOffsetCounts = Double.NaN;

        // 要塞がわかっているとき
        public boolean hasTarget;
        public double trueYaw;
        public double distance;
        /** 補正なしの誤差(Ninjabrain の角度 - 本当の方向) */
        public double error;
        /** 誤差をなくすのに必要なピクセル補正(小数) と、入れるべき整数 */
        public double neededPx;
        public int bestCorrection;
        public double errorAfterBest;
        /** 見えているアイの方向(クライアントのアイエンティティ)と、見た目どおりに補正した場合 */
        public boolean hasVisibleEye;
        public double visibleYaw;
        public double visiblePx;
        public int visibleCorrection;
        public double errorAfterVisible;
        /** 1位の候補が正しいか(補正なし / 見た目で補正 / 最適補正) */
        public Boolean hitRaw;
        public Boolean hitVisible;
        public Boolean hitBest;
        public double probRaw = Double.NaN;
        /** この位置・感度・ボート状態での的中率(補正なし / px補正あり) */
        public double rateRaw = Double.NaN;
        public double rateCorrected = Double.NaN;
        /** アイの行き先がチャンクの (8,8) でない場合の差 */
        public int offX;
        public int offZ;
    }

    private static volatile Target target;

    private Entity lastVehicle;
    public BoatStatus boatStatus = BoatStatus.NONE;
    public float boatAngle;
    public String boatSource = "";
    public float mountYaw = Float.NaN;
    private boolean awaitingRegistration;

    /** 最後に F3+C を押したときの結果 */
    public Analysis lastMeasurement;
    public long lastMeasurementMs;
    /** 今 F3+C を押したら */
    public Analysis live;
    private int liveCooldown;
    /** 入力が同じ間だけ的中率を再利用する。 */
    private long rateComputedMs;
    private String rateKey = "";
    private double cachedRateRaw = Double.NaN;
    private double cachedRateCorrected = Double.NaN;

    /** 角度の基準(キーで設定) */

    private BoatEye() {
    }

    // ---------------------------------------------------------------- 入力

    public static void onServerEyeTarget(EyeOfEnderEntity eye, BlockPos pos) {
        double cx = Double.NaN;
        double cz = Double.NaN;
        double[] use = lastUse;
        if (use != null && System.currentTimeMillis() - lastUseMs < 2000L) {
            cx = use[0];
            cz = use[1];
            lastUse = null;
        }
        Target t = new Target(pos.toImmutable(), eye.getEntityId(), eye.getX(), eye.getZ(), cx, cz, eye.world);
        target = t;
        EyeCertainty.INSTANCE.onThrow(eye, pos, cx, cz);
        RECENT.add(t);
        while (RECENT.size() > 16) {
            RECENT.remove(0);
        }
    }

    /** 最後に投げたアイ(補正回数を残す間、次のアイを投げたかを見る) */
    public static Object lastThrow() {
        return target;
    }

    /** 今のワールドで有効な要塞の行き先(シングルプレイでアイを投げた後だけ) */
    public static Target currentTarget(MinecraftClient mc) {
        Target t = target;
        if (t == null || mc.world == null || mc.world.getRegistryKey() != World.OVERWORLD) {
            return null;
        }
        return ServerView.world(mc) == t.serverWorld ? t : null;
    }

    public void tick(MinecraftClient mc) {
        ClientPlayerEntity p = mc.player;
        if (p == null) {
            lastVehicle = null;
            return;
        }
        EyeCertainty.INSTANCE.tick(mc); // 要塞の特定率
        Entity v = p.getVehicle();
        if (v instanceof BoatEntity && v != lastVehicle) {
            // startRiding でボートの向きに揃えられた直後の yaw
            mountYaw = p.yaw;
            register(parse2(p.yaw), "乗った瞬間");
            awaitingRegistration = true;
        }
        if (lastVehicle instanceof BoatEntity && v != lastVehicle) {
            leftBoatMs = System.currentTimeMillis();
        }
        lastVehicle = v;

        if (!(PracticeConfig.boatIcon() || PracticeConfig.boatCorrectionShown()) || !panelVisible(mc)) {
            live = null;
            // 特定率を灰色にするかは同期で決めるので、アイコンを出さないときも同期だけは見る
            if (PracticeConfig.eyeCertainty) {
                updateReadiness(mc);
            } else {
                syncOk = null;
            }
            return;
        }
        if (--liveCooldown <= 0 || live == null) {
            liveCooldown = 4;
            live = analyze(mc, p.yaw, p.pitch, p.getX(), p.getZ(), true);
        }
        updateReadiness(mc);
    }

    /** ボートを降りた時刻 */
    private long leftBoatMs = Long.MIN_VALUE / 2;
    /** ボートを降りた後・アイを投げた後・F3+C で測った後に、アイコンを出しておく時間 */
    private static final long SHOW_AFTER_MS = 20000L;

    /** エンダーアイがホットバーかオフハンドにあるか */
    static boolean eyeAtHand(ClientPlayerEntity p) {
        if (p.getOffHandStack().getItem() == net.minecraft.item.Items.ENDER_EYE) {
            return true;
        }
        for (int i = 0; i < 9; i++) {
            if (p.inventory.getStack(i).getItem() == net.minecraft.item.Items.ENDER_EYE) {
                return true;
            }
        }
        return false;
    }

    /** アイコンを出す条件: ボートに乗っている / 降りてから 20 秒 / アイを投げてから 20 秒 / F3+C で測ってから 20 秒 */
    public boolean panelVisible(MinecraftClient mc) {
        if (mc.player == null) {
            return false;
        }
        if (PracticeConfig.boatMeasure && mc.player.getVehicle() instanceof BoatEntity) {
            return true;
        }
        // オーバーワールドで、エンダーアイがホットバー(オフハンドも)にある間(どちらの測量方法でも)
        if (mc.world != null && mc.world.getRegistryKey() == World.OVERWORLD && eyeAtHand(mc.player)) {
            return true;
        }
        long now = System.currentTimeMillis();
        Target t = currentTarget(mc);
        return now - leftBoatMs < SHOW_AFTER_MS
                || (t != null && now - t.ms < SHOW_AFTER_MS)
                || (lastMeasurement != null && now - lastMeasurementMs < SHOW_AFTER_MS);
    }

    public void onF3C(MinecraftClient mc) {
        ClientPlayerEntity p = mc.player;
        if (p == null) {
            return;
        }
        if (PracticeConfig.boatMeasure && awaitingRegistration && p.getVehicle() instanceof BoatEntity) {
            // ボートに乗って最初の F3+C = Ninjabrain のボート角度の登録
            register(parse2(p.yaw), "F3+C");
            awaitingRegistration = false;
            return;
        }
        awaitingRegistration = false;
        EyeCertainty.INSTANCE.onMeasure(ServerView.world(mc), p.getX(), p.getZ());
        Analysis a = analyze(mc, p.yaw, p.pitch, p.getX(), p.getZ(), false);
        lastMeasurement = a;
        lastMeasurementMs = System.currentTimeMillis();
        log(a);
    }

    // ---------------------------------------------------------------- 計算

    /** Ninjabrain の SetBoatAngleAction と同じ判定 */
    private void register(double angle, String source) {
        boatSource = source;
        if (Math.abs(angle) > 360.0D) {
            boatStatus = BoatStatus.ERROR;
            return;
        }
        float candidate = angle >= 0 ? Math.round(angle / 1.40625D) * 1.40625F : Math.round(angle / 0.140625D) * 0.140625F;
        double rounded = Math.round(candidate * 100.0F) / 100.0D;
        if (Math.abs(rounded - angle) > PracticeConfig.nbBoatErrorLimit) {
            boatStatus = BoatStatus.ERROR;
            return;
        }
        boatAngle = candidate;
        boatStatus = BoatStatus.VALID;
    }

    /** マウス1カウントあたりの yaw の変化(MouseHandler / Entity.turn と同じ式) */
    public static double stepDegrees(double sensitivity) {
        double d = sensitivity * 0.6000000238418579D + 0.20000000298023224D;
        return d * d * d * 8.0D * 0.15D;
    }

    /** Ninjabrain の縦長解像度のピクセル補正1回分の角度 */
    public static double pixelDegrees(double pitch) {
        double h = Math.max(1, PracticeConfig.nbResolutionHeight);
        return Math.toDegrees(Math.atan(2.0D * Math.tan(Math.toRadians(15.0D)) / h)) / Math.cos(Math.toRadians(pitch));
    }

    /** Horizontal destination chosen by EyeOfEnderEntity.moveTowards in 1.16.1. */
    static double eyeTravelDistance(double dx, double dz) {
        double length = Math.sqrt(dx * dx + dz * dz);
        float vanillaLength = net.minecraft.util.math.MathHelper.sqrt(dx * dx + dz * dz);
        return vanillaLength > 12.0F ? length * 12.0D / vanillaLength : length;
    }

    static double apparentPixels(double lateral, double forward) {
        return Math.toDegrees(Math.atan2(Math.abs(lateral), forward)) / pixelDegrees(0.0D);
    }

    private static double sinCorrection(double alpha) {
        return 0.000824D * Math.sin((alpha + 45.0D) * Math.PI / 180.0D);
    }

    public static String fmt2(double v) {
        return String.format(Locale.ROOT, "%.2f", v);
    }

    private static double parse2(double v) {
        return Double.parseDouble(fmt2(v));
    }

    public Analysis analyze(MinecraftClient mc, float yaw, float pitch, double x, double z, boolean withRates) {
        Analysis a = new Analysis();
        double sens = mc.options.mouseSensitivity;
        a.yaw = yaw;
        a.pitch = pitch;
        a.x2 = parse2(x);
        a.z2 = parse2(z);
        a.f3cYaw = parse2(yaw);
        a.step = stepDegrees(sens);
        a.pxDeg = pixelDegrees(parse2(pitch));
        a.stepPx = a.step / a.pxDeg;
        a.usesBoat = PracticeConfig.boatMeasure && boatStatus == BoatStatus.VALID; // 通常の測量ではボート角度から戻さない
        if (a.usesBoat) {
            // BoatEnderEyeThrow.getPreciseBoatHorizontalAngle と同じ
            double pre = sens * (double) 0.6F + (double) 0.2F;
            pre = pre * pre * pre * 8.0D;
            double minInc = pre * 0.15D;
            a.reconstructed = (float) (boatAngle + Math.round((a.f3cYaw - boatAngle) / minInc) * minInc);
            a.latticeOffsetCounts = latticeOffset(yaw, boatAngle, a.step);
        } else {
            a.reconstructed = a.f3cYaw;
        }
        a.reconstructError = a.reconstructed - yaw;
        a.nbAngle = a.reconstructed - sinCorrection(a.reconstructed);

        Target t = currentTarget(mc);
        if (t == null) {
            return a;
        }
        a.hasTarget = true;
        double sx = t.stronghold.getX();
        double sz = t.stronghold.getZ();
        a.offX = Math.floorMod(t.stronghold.getX(), 16) - StrongholdRanker.CHUNK_OFFSET;
        a.offZ = Math.floorMod(t.stronghold.getZ(), 16) - StrongholdRanker.CHUNK_OFFSET;
        a.trueYaw = StrongholdRanker.yawTo(a.x2, a.z2, sx, sz);
        double dx = sx - a.x2;
        double dz = sz - a.z2;
        a.distance = Math.sqrt(dx * dx + dz * dz);
        a.error = StrongholdRanker.wrap(a.nbAngle - a.trueYaw);
        a.neededPx = -a.error / a.pxDeg;
        a.bestCorrection = (int) Math.round(a.neededPx);
        a.errorAfterBest = a.error + a.bestCorrection * a.pxDeg;

        EyeOfEnderEntity eye = visibleEye(mc);
        if (eye != null && mc.player != null) {
            a.hasVisibleEye = true;
            a.visibleYaw = StrongholdRanker.yawTo(mc.player.getX(), mc.player.getZ(), eye.getX(), eye.getZ());
            a.visiblePx = StrongholdRanker.wrap(a.visibleYaw - yaw) / a.pxDeg;
            a.visibleCorrection = (int) Math.round(a.visiblePx);
            a.errorAfterVisible = a.error + a.visibleCorrection * a.pxDeg;
        }

        long trueChunk = StrongholdRanker.pack(t.stronghold.getX() >> 4, t.stronghold.getZ() >> 4);
        long[] cands = StrongholdRanker.candidates(a.x2, a.z2, a.trueYaw, 6000.0D);
        double sigma = PracticeConfig.boatMeasure ? PracticeConfig.nbBoatStd : PracticeConfig.nbStd;
        StrongholdRanker.Top raw = StrongholdRanker.top(cands, a.x2, a.z2, a.nbAngle, sigma);
        if (raw != null) {
            a.hitRaw = raw.chunk == trueChunk;
            a.probRaw = raw.probability;
        }
        StrongholdRanker.Top best = StrongholdRanker.top(cands, a.x2, a.z2, a.nbAngle + a.bestCorrection * a.pxDeg, sigma);
        a.hitBest = best != null && best.chunk == trueChunk;
        if (a.hasVisibleEye) {
            StrongholdRanker.Top vis = StrongholdRanker.top(cands, a.x2, a.z2, a.nbAngle + a.visibleCorrection * a.pxDeg, sigma);
            a.hitVisible = vis != null && vis.chunk == trueChunk;
        }

        // 的中率: 本当の方向 + (F3+C から戻すときの誤差) + (照準の合わせ残し: 一様分布)
        String key = t.stronghold + "|" + x + "|" + z + "|" + yaw + "|" + pitch + "|" + sens
                + "|" + boatStatus + "|" + boatAngle + "|" + PracticeConfig.nbResolutionHeight
                + "|" + a.x2 + "|" + a.z2 + "|" + a.trueYaw + "|" + a.reconstructError
                + "|" + a.step + "|" + a.usesBoat + "|" + a.pxDeg + "|" + sigma;
        boolean stale = !key.equals(rateKey);
        if (!withRates || stale || Double.isNaN(cachedRateRaw)) {
            double bias = a.reconstructError;
            double wRaw = a.usesBoat ? a.step : Math.max(a.step, 0.01D);
            a.rateRaw = StrongholdRanker.hitRate(cands, a.x2, a.z2, a.trueYaw, bias, wRaw, sigma, trueChunk, 32);
            a.rateCorrected = StrongholdRanker.hitRate(cands, a.x2, a.z2, a.trueYaw, bias, a.pxDeg, sigma, trueChunk, 32);
            if (withRates) {
                rateComputedMs = System.currentTimeMillis();
                rateKey = key;
                cachedRateRaw = a.rateRaw;
                cachedRateCorrected = a.rateCorrected;
            }
        } else {
            a.rateRaw = cachedRateRaw;
            a.rateCorrected = cachedRateCorrected;
        }
        return a;
    }

    /** 飛んでいるアイのうち一番新しいもの(64ブロック以内) */
    private static EyeOfEnderEntity visibleEye(MinecraftClient mc) {
        if (mc.world == null || mc.player == null) {
            return null;
        }
        EyeOfEnderEntity best = null;
        for (Entity e : mc.world.getEntities()) {
            if (e instanceof EyeOfEnderEntity && e.squaredDistanceTo(mc.player) < 64.0D * 64.0D) {
                if (best == null || e.getEntityId() > best.getEntityId()) {
                    best = (EyeOfEnderEntity) e;
                }
            }
        }
        return best;
    }

    // ---------------------------------------------------------------- 記録

    private static void log(Analysis a) {
        if (!PracticeConfig.csvLog || !dev.acedia.mcsrpractice.DevHooks.logs()) {
            return;
        }
        try {
            Path dir = FabricLoader.getInstance().getGameDir().resolve("mcsrpractice");
            Files.createDirectories(dir);
            Path f = dir.resolve("boat_eye_log.csv");
            boolean header = !Files.exists(f);
            try (BufferedWriter w = Files.newBufferedWriter(f, StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND)) {
                if (header) {
                    w.write("time_ms,boat,yaw,f3c_yaw,reconstructed,true_yaw,distance,error_deg,needed_px,best_px,"
                            + "visible_px,hit_raw,hit_visible,hit_best,rate_raw,rate_corrected\n");
                }
                w.write(String.format(Locale.ROOT, "%d,%s,%.6f,%.2f,%.6f,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s\n",
                        System.currentTimeMillis(), a.usesBoat, a.yaw, a.f3cYaw, a.reconstructed,
                        a.hasTarget ? String.format(Locale.ROOT, "%.6f", a.trueYaw) : "",
                        a.hasTarget ? String.format(Locale.ROOT, "%.1f", a.distance) : "",
                        a.hasTarget ? String.format(Locale.ROOT, "%.6f", a.error) : "",
                        a.hasTarget ? String.format(Locale.ROOT, "%.2f", a.neededPx) : "",
                        a.hasTarget ? String.valueOf(a.bestCorrection) : "",
                        a.hasVisibleEye ? String.format(Locale.ROOT, "%.2f", a.visiblePx) : "",
                        a.hitRaw == null ? "" : a.hitRaw, a.hitVisible == null ? "" : a.hitVisible,
                        a.hitBest == null ? "" : a.hitBest,
                        Double.isNaN(a.rateRaw) ? "" : String.format(Locale.ROOT, "%.3f", a.rateRaw),
                        Double.isNaN(a.rateCorrected) ? "" : String.format(Locale.ROOT, "%.3f", a.rateCorrected)));
            }
        } catch (Exception e) {
            McsrPracticeClient.LOGGER.warn("Failed to write boat eye log", e);
        }
    }
}
