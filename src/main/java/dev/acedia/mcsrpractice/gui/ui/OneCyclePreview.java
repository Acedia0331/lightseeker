package dev.acedia.mcsrpractice.gui.ui;

import dev.acedia.mcsrpractice.Lang;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.acedia.mcsrpractice.analysis.OneCycleJudge;
import dev.acedia.mcsrpractice.gui.ui.MobModels.Who;
import dev.acedia.mcsrpractice.gui.ui.UiModel.Preview;
import dev.acedia.mcsrpractice.state.DamageWaveHud;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawableHelper;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Matrix4f;
import org.lwjgl.opengl.GL11;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.zip.GZIPInputStream;

/**
 * One Cycle の判定(カード wave)の見本(8×6)。
 * 上は DamageWaveHud と同じ波、下は横から見た出口のポータル(噴水)でのベッド爆破。
 *
 * <pre>
 * 波: 練習マップで記録した降下(WaveRecorder、wave-20261113-082637.jsonl の4回目)を、そのまま流す
 *   (assets/mcsrpractice/preview/onecycle.txt.gz)。毎 tick の「今爆破したら」の値・無敵時間を考えない値・▲の位置・先の予測。
 *   最初の爆破の約5秒前(ドラゴンが回りながら降りてくる所)から、最後の爆破(討伐)まで。討伐したら波を消して WAIT tick 待ち、
 *   初めに戻る。爆破は4回: GREAT(-1)・GREAT(-1)・PERFECT・PERFECT。判定は記録の ずれ から今の決まり(0 PERFECT / ±1 GREAT /
 *   ±2 以上 EARLY・LATE)で出し、ms も記録のまま出す。
 * 下の場面(1 ブロック 8px、x -9〜6・高さ 58〜64): 噴水は EndPortalFeature と同じ形(床は岩盤、縁は岩盤とエンドストーン、
 *   真ん中の柱は高さ 59〜62)。プレイヤーは噴水の中、柱のすぐ西(x -1.0)に東向きで立つ。仮の土は柱の一番上の奥(z + 1)で柱に隠れ、
 *   その上の黒曜石(奥、少し暗く)。ベッドは柱の一番上の 1 つ上に東向きで置き、足が (0, 63)・頭が (1, 63)。
 *   爆発は頭の側のブロックの真ん中(BedBlock.onUse と同じ)。ベッドは爆破の 10tick 前に置く。ドラゴンは描かない。
 * </pre>
 */
final class OneCyclePreview {
    private OneCyclePreview() {
    }

    private static final int COLS = 8, ROWS = 6;
    private static final int W = COLS * 16;
    /** 波の位置と大きさ(窓の px)。場面は y 40 から下 */
    private static final int WX = 4, WY = 11, WW = 120, WH = 22, SCENE_Y = 40;
    /** 場面の左端(x)・一番上の高さ */
    private static final int LEFT_X = -9, TOP_Y = 64;
    /** 討伐の後、波を消して待つ tick */
    private static final int WAIT = 40;
    /** ベッドを置くのは爆破の何 tick 前か */
    private static final int PLACE_BEFORE = 10;
    /** 爆発の中心(ベッドの頭の側のブロックの真ん中) */
    private static final double BOOM_X = 1.5, BOOM_Y = 63.5;
    private static final double PLAYER_X = -1.0, PLAYER_FEET = 59;
    private static final ItemStack BED = new ItemStack(Items.RED_BED);
    private static final Identifier BED_TEX = new Identifier("minecraft", "textures/entity/bed/red.png");

    // ---- 記録(読み込めなかったときは 0 行)
    private static final float[] EFF, RAW;
    private static final int[] MARK;
    private static final float[][] FUTURE;
    /** 爆破した行と、その判定・ずれ(ms) */
    private static final int[] BOOM;
    private static final OneCycleJudge.Grade[] GRADE;
    private static final String[] SUB;

    static {
        List<float[]> rows = new ArrayList<>();
        List<int[]> booms = new ArrayList<>();
        try (InputStream in = OneCyclePreview.class.getResourceAsStream("/assets/mcsrpractice/preview/onecycle.txt.gz");
             BufferedReader r = new BufferedReader(new InputStreamReader(new GZIPInputStream(in), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                if (line.isEmpty() || line.startsWith("#")) {
                    continue;
                }
                String[] p = line.trim().split(" ");
                if ("B".equals(p[0])) {
                    booms.add(new int[]{Integer.parseInt(p[1]), Integer.parseInt(p[2]), Integer.parseInt(p[3])});
                    continue;
                }
                float[] v = new float[3 + (p.length > 3 && !"-".equals(p[3]) ? p.length - 3 : 0)];
                for (int i = 0; i < v.length; i++) {
                    v[i] = Float.parseFloat(p[i]);
                }
                rows.add(v);
            }
        } catch (Exception e) {
            rows.clear();
            booms.clear();
        }
        int n = rows.size();
        EFF = new float[n];
        RAW = new float[n];
        MARK = new int[n];
        FUTURE = new float[n][];
        for (int i = 0; i < n; i++) {
            float[] v = rows.get(i);
            EFF[i] = v[0];
            RAW[i] = v[1];
            MARK[i] = (int) v[2];
            if (v.length > 3) {
                FUTURE[i] = java.util.Arrays.copyOfRange(v, 3, v.length);
            }
        }
        BOOM = new int[booms.size()];
        GRADE = new OneCycleJudge.Grade[booms.size()];
        SUB = new String[booms.size()];
        for (int i = 0; i < BOOM.length; i++) {
            int[] b = booms.get(i);
            BOOM[i] = b[0];
            int off = b[1];
            GRADE[i] = off == 0 ? OneCycleJudge.Grade.PERFECT : Math.abs(off) == 1 ? OneCycleJudge.Grade.GREAT
                    : off < 0 ? OneCycleJudge.Grade.EARLY : OneCycleJudge.Grade.LATE;
            SUB[i] = String.format(Locale.ROOT, "%+dms", b[2]);
        }
    }

    /** 流す範囲: 過去の波が埋まった行から最後まで */
    private static final int T0 = DamageWaveHud.PAST - 1;

    private static MinecraftClient mc() {
        return MinecraftClient.getInstance();
    }

    private static TextRenderer tr() {
        return mc().textRenderer;
    }

    static Preview preview() {
        return (dh, m, x, y, w) -> {
            int len = Math.max(1, EFF.length - T0 + WAIT);
            // 波と判定は tick ごと、腕の振りと爆発は tick の間もなめらかに動かす(tf)
            double tf = T0 + (PreviewAnims.now() / 50.0) % len;
            int t = (int) Math.floor(tf);
            int last = -1;
            for (int i = 0; i < BOOM.length; i++) {
                if (t >= BOOM[i]) {
                    last = i;
                }
            }
            try (PreviewScene s = new PreviewScene(w)) {
                int h = s.window(m, x, y, COLS, ROWS, PreviewScene.Sky.END);
                // ---- 下: 場面(16px = 1 ブロックの座標で描いて半分に縮める)
                m.push();
                m.scale(0.5F, 0.5F, 1);
                scene(s, m, t, tf, last);
                m.pop();
                // ---- 上: 波
                PreviewScene.flat();
                DrawableHelper.fill(m, 0, 0, W, SCENE_Y, 0xFF14101C);
                if (t < EFF.length) {
                    wave(m, t);
                }
                if (last >= 0 && t < BOOM[last] + 30) {
                    double ct = tf - BOOM[last];
                    float a = ct < 20 ? 1 : (float) (1 - (ct - 20) / 10);
                    // ゲーム中と同じく、波の下に右端をそろえて1行で
                    DamageWaveHud.drawJudge(m, tr(), WX + WW, WY + WH + 3, Lang.t(GRADE[last].label),
                            GRADE[last].color, SUB[last], a);
                }
                return h;
            }
        };
    }

    private static float px(double wx) {
        return (float) ((wx - LEFT_X) * 16);
    }

    private static float py(double wy) {
        return (float) (SCENE_Y * 2 + (TOP_Y + 1 - wy) * 16);
    }

    private static void scene(PreviewScene s, MatrixStack m, int t, double tf, int last) {
        Identifier bedrock = new Identifier("minecraft", "block/bedrock");
        Identifier endStone = new Identifier("minecraft", "block/end_stone");
        // 噴水(z = 0 の断面): 床 58 は |x| ≤ 2 が岩盤・|x| = 3 がエンドストーン、縁 59 は |x| = 3 が岩盤、真ん中の柱 59〜62
        for (int bx = LEFT_X; bx < LEFT_X + 16; bx++) {
            int ax = Math.abs(bx);
            s.block(m, ax <= 2 ? bedrock : endStone, px(bx), py(59), 1);
            if (ax == 3) {
                s.block(m, bedrock, px(bx), py(60), 1);
            }
        }
        for (int by = 59; by <= 62; by++) {
            s.block(m, bedrock, px(0), py(by + 1), 1);
        }
        // 仮の土は柱の一番上の奥(z + 1)なので柱に隠れて見えない。その上の黒曜石(奥)は、手前のベッドの後ろに少し暗く見える
        float ox = px(0), oy = py(64);
        s.block(m, new Identifier("minecraft", "block/obsidian"), ox, oy, 1);
        MobModels.fill(m, ox, oy, ox + 16, oy + 16, 0x60000000);
        // ベッドは次の爆破の PLACE_BEFORE tick 前に置く。置くまでは手に持つ(置いたら手から消える)
        int next = last + 1;
        boolean placed = next < BOOM.length && t >= BOOM[next] - PLACE_BEFORE;
        boolean holding = next < BOOM.length && !placed;
        if (placed) {
            // 東を向いて置くので、足が置いた所(0, 63)、頭(枕)が東(1, 63)
            bed(m, px(0), py(63.5625), false);
            bed(m, px(1), py(63.5625), true);
        }
        // プレイヤー: ベッドを置く・爆破するときに右手を振る
        double sw = 0;
        for (int i = 0; i < BOOM.length; i++) {
            sw = Math.max(sw, Math.max(swing(tf, BOOM[i] - PLACE_BEFORE), swing(tf, BOOM[i])));
        }
        MobModels.Pose pp = MobModels.pose().still().head(-0.3).right(-sw * 1.6 - 0.2).left(0)
                .holdRight(holding ? BED : ItemStack.EMPTY);
        MobModels.biped(m, Who.PLAYER, px(PLAYER_X), py(PLAYER_FEET), true, pp);
        if (last >= 0) {
            s.explosion(m, px(BOOM_X), py(BOOM_Y), 64, (tf - BOOM[last]) / 16.0);
        }
    }

    /** t0 から 6tick の腕の振り(0〜1〜0) */
    private static double swing(double t, int t0) {
        double u = (t - t0) / 6.0;
        return u < 0 || u > 1 ? 0 : Math.sin(u * Math.PI);
    }

    /**
     * ベッドの横の面(BedBlockEntityRenderer の箱 16×16×6 を寝かせたときの長い横の面 = 絵の 6×16 の所を横にしたもの)。
     * 高さ 6/16 の箱の下に脚(3/16)。head = 頭の側(枕のある方)
     */
    private static void bed(MatrixStack m, float x, float top, boolean head) {
        PreviewScene.flat();
        mc().getTextureManager().bindTexture(BED_TEX);
        float v0 = head ? 6 : 28, h = 6;
        Matrix4f mat = m.peek().getModel();
        Tessellator ts = Tessellator.getInstance();
        BufferBuilder bb = ts.getBuffer();
        bb.begin(GL11.GL_QUADS, VertexFormats.POSITION_TEXTURE);
        // 絵の縦 16 を横に、横 6 を縦にして貼る(絵の上端が東 = 枕の側の外の端)
        float x0 = x, x1 = x + 16, y0 = top, y1 = top + h;
        bb.vertex(mat, x0, y0, 0).texture(0 / 64F, (v0 + 16) / 64F).next();
        bb.vertex(mat, x0, y1, 0).texture(6 / 64F, (v0 + 16) / 64F).next();
        bb.vertex(mat, x1, y1, 0).texture(6 / 64F, v0 / 64F).next();
        bb.vertex(mat, x1, y0, 0).texture(0 / 64F, v0 / 64F).next();
        ts.draw();
        // 脚(外側の角の 3×3)
        DrawableHelper.fill(m, (int) (head ? x1 - 3 : x0), (int) y1, (int) (head ? x1 : x0 + 3), (int) (y1 + 3), 0xFF6B4A2B);
        RenderSystem.enableCull();
    }

    private static void wave(MatrixStack m, int t) {
        int past = DamageWaveHud.PAST;
        float[] eff = new float[past], raw = new float[past];
        for (int k = 0; k < past; k++) {
            int i = t - (past - 1 - k);
            eff[k] = i < 0 ? -1 : EFF[i];
            raw[k] = i < 0 ? -1 : RAW[i];
        }
        DamageWaveHud.draw(m, tr(), WX, WY, WW, WH, eff, raw, FUTURE[t], Float.NaN, -1, MARK[t]);
    }
}
