package dev.acedia.mcsrpractice.gui.ui;

import dev.acedia.mcsrpractice.gui.ui.MobModels.Who;
import dev.acedia.mcsrpractice.gui.ui.UiModel.Preview;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Identifier;

/**
 * ゴーストブロック(カード ghost)の見本。8×6、横から見たネザーラックのトンネル。
 *
 * <pre>
 * 金のツルハシでネザーラックを一瞬で掘りながら、右へダッシュで掘り進む(1 列 = 頭の高さ → 1tick 後に足の高さ)。
 * 掘るのは体の前の面から空いたマスを 1 つ挟んだ列。引っかかってからは掘るのをやめる。
 * 足の高さの 1 ブロックだけ、見た目では掘れて消えたのに、サーバーには残っている(ゴーストブロック)。
 * - クライアントにはブロックがないので、ダッシュのまま入ろうとする
 * - サーバーは動いた先がブロックと重なるので元の位置へ戻す(ServerPlayNetworkHandler.onPlayerMove)
 *   → ブロックの手前で、入りかけては戻されるのを繰り返して進めない(引っかかる)
 * - 掘ってから約0.5秒(SyncMonitor: 5tick ごとに 3 回続けて食い違い)で、そのマスに紫の枠
 * 枠は StateRenderer と同じ紫(255, 60, 255)・濃さ 200、ブロックの 0.02 内側。横から見ると正方形になる。
 * 人は本物のプレイヤーのモデル(MobModels.biped)。脚と腕の振りは BipedEntityModel.setAngles のダッシュ
 * (limbDistance 1: 脚 1.4・腕 1.0、1 歩 = 0.6662 rad/tick)、掘る腕は method_29353 の振り
 * (掘っている間は swingHand で 3tick ごとに振り直す)。
 * </pre>
 */
final class GhostBlockPreview {
    private GhostBlockPreview() {
    }

    private static final int COLS = 8, ROWS = 6;
    private static final int H = ROWS * 16;
    private static final Identifier NETHERRACK = new Identifier("minecraft", "block/netherrack");
    private static final ItemStack PICKAXE = new ItemStack(Items.GOLDEN_PICKAXE);

    /** 1 ループ(ms) */
    private static final long PERIOD = 4400L;
    /** ダッシュの速さ(ブロック/秒)。0.2806 ブロック/tick */
    private static final double SPEED = 5.612;
    /** 最初の位置(足元の中心、ブロック) */
    private static final double START = 1.0;
    /** ゴーストブロックの列(足の高さの段) */
    private static final int GHOST = 8;
    /** プレイヤーの半分の幅(0.3 ブロック)。ゴーストブロックの手前で止まる位置 */
    private static final double STOP = GHOST - 0.3;
    /** 入りかけて戻される深さ(1tick に進む分)と、戻される間隔 */
    private static final double JITTER = 0.28;
    private static final long JITTER_MS = 100L;
    /**
     * 列 c は、足元の中心が c - 1.3 まで来たら掘る(頭の高さ)。足の高さはその 1tick 後。
     * 体の前の面(中心 + 0.3)と掘るブロックの間に、空いたマスを 1 つ挟む
     */
    private static final double REACH = 1.3;
    private static final long LOWER_AFTER = 50L;
    /** 掘ってから枠が出るまで(SyncMonitor: 5tick ごとに比べて 3 回続けて違ったら) */
    private static final long OUTLINE_AFTER = 600L;
    /** 画面の左端から、プレイヤーまで(ブロック) */
    private static final double CAMERA_LEAD = 3.0;
    /** トンネルの床の高さ(下から 2 段が床、その上の 2 段がトンネル、上の 2 段が天井) */
    private static final int FLOOR_ROWS = 2;
    private static final float FEET = H - FLOOR_ROWS * 16;
    /** StateRenderer.GHOST(255, 60, 255)・濃さ 200 */
    private static final int GHOST_COLOR = 0xC8FF3CFF;
    /** トンネルの奥の壁(手前の断面より暗く) */
    private static final int BACK_SHADE = 0x99000000;

    /** 時刻 t(ms)に、何も邪魔がなければいる位置 */
    private static double free(long t) {
        return START + SPEED * t / 1000.0;
    }

    /** 引っかかった時刻 */
    private static final long STUCK_AT = (long) Math.ceil((STOP - START) / SPEED * 1000.0);

    /** クライアントで見えている位置(引っかかってからは、手前で入りかけては戻される) */
    private static double clientX(long t) {
        if (t < STUCK_AT) {
            return free(t);
        }
        double phase = ((t - STUCK_AT) % JITTER_MS) / (double) JITTER_MS;
        return STOP + JITTER * phase;
    }

    /** 列 c の頭の高さを掘った時刻(最初から掘ってある列は 0 より前。引っかかってからは掘らない) */
    private static long minedAt(int c) {
        if (c - REACH >= STOP) {
            return Long.MAX_VALUE - LOWER_AFTER - OUTLINE_AFTER;
        }
        return (long) Math.floor((c - REACH - START) / SPEED * 1000.0);
    }

    static Preview preview() {
        return (dh, m, x, y, w) -> {
            long t = (long) (PreviewAnims.now() % PERIOD);
            double px = clientX(t);
            // 画面の左端(px)。ブロックの境目に隙間の線が出ないよう、1px 単位にそろえる
            int camPx = (int) Math.round((Math.min(free(t), STOP) - CAMERA_LEAD) * 16);
            double cam = camPx / 16.0;
            PreviewScene s = new PreviewScene(w);
            int h;
            try {
                h = s.window(m, x, y, COLS, ROWS, PreviewScene.Sky.NETHER);
                int first = (int) Math.floor(cam);
                for (int c = first; c <= first + COLS + 1; c++) {
                    float bx = c * 16 - camPx;
                    long mined = minedAt(c);
                    boolean upperGone = t >= mined;
                    boolean lowerGone = t >= mined + LOWER_AFTER;
                    for (int row = 0; row < ROWS; row++) {
                        float by = H - (row + 1) * 16;
                        boolean tunnel = row == FLOOR_ROWS || row == FLOOR_ROWS + 1;
                        boolean gone = row == FLOOR_ROWS ? lowerGone : row == FLOOR_ROWS + 1 && upperGone;
                        if (tunnel && gone) {
                            // 掘った所は、奥の壁が見える
                            s.block(m, NETHERRACK, bx, by, 1);
                            MobModels.fill(m, bx, by, bx + 16, by + 16, BACK_SHADE);
                        } else {
                            s.block(m, NETHERRACK, bx, by, 1);
                        }
                    }
                }
                drawPlayer(m, t, (float) ((px - cam) * 16));
                long ghostMined = minedAt(GHOST) + LOWER_AFTER;
                if (t >= ghostMined + OUTLINE_AFTER) {
                    float gx = GHOST * 16 - camPx;
                    float gy = FEET - 16;
                    ghostBox(m, gx + 0.32F, gy + 0.32F, gx + 15.68F, gy + 15.68F);
                }
            } finally {
                s.close();
            }
            return h;
        };
    }

    private static void drawPlayer(MatrixStack m, long t, float sx) {
        // ダッシュの脚と腕: limbAngle は 1tick に 1(limbDistance 1)、振りは cos(limbAngle × 0.6662)
        double limb = t / 50.0 * 0.6662;
        double legs = Math.cos(limb) * 1.4;
        double arms = Math.cos(limb + Math.PI) * 1.0;
        float headPitch = 0.25F;
        double right = -arms;
        boolean mining = t < STUCK_AT;
        if (mining) {
            // 掘っている間は 3tick ごとに振り直す(handSwingProgress は 0 → 0.5 で戻る)
            double f = (t % 150L) / 300.0;
            double g = 1 - f;
            g *= g;
            g *= g;
            g = 1 - g;
            double hh = Math.sin(g * Math.PI);
            double ii = Math.sin(f * Math.PI) * -(headPitch - 0.7) * 0.75;
            right -= hh * 1.2 + ii;
        }
        MobModels.Pose p = MobModels.pose()
                .walk(limb / (Math.PI * 2) + 0.25)
                .head(headPitch)
                .right(right)
                .left(arms)
                .holdRight(PICKAXE);
        p.stride = 1.4;
        MobModels.biped(m, Who.PLAYER, sx, FEET, true, p);
    }

    /** 横から見たゴーストブロックの枠(StateRenderer の 12 本の辺は、真横からだと正方形に重なる) */
    private static void ghostBox(MatrixStack m, float x1, float y1, float x2, float y2) {
        float t = 1;
        MobModels.fill(m, x1, y1, x2, y1 + t, GHOST_COLOR);
        MobModels.fill(m, x1, y2 - t, x2, y2, GHOST_COLOR);
        MobModels.fill(m, x1, y1 + t, x1 + t, y2 - t, GHOST_COLOR);
        MobModels.fill(m, x2 - t, y1 + t, x2, y2 - t, GHOST_COLOR);
    }
}
