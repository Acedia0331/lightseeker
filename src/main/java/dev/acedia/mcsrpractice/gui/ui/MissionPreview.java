package dev.acedia.mcsrpractice.gui.ui;

import dev.acedia.mcsrpractice.Lang;
import dev.acedia.mcsrpractice.gui.ui.MobModels.Who;
import dev.acedia.mcsrpractice.gui.ui.UiModel.Preview;
import dev.acedia.mcsrpractice.mission.Mission;
import dev.acedia.mcsrpractice.mission.MissionHud;
import dev.acedia.mcsrpractice.mission.MissionManager;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawableHelper;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.texture.SpriteAtlasTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Identifier;
import net.minecraft.client.util.math.Vector3f;
import net.minecraft.client.util.math.Vector4f;
import net.minecraft.util.math.Matrix4f;
import org.lwjgl.opengl.GL11;

/**
 * 目標(カード mission)の見本(8×6)。今の目標の進捗と、開始・ゴールの場面。
 *
 * <pre>
 * 背景: 左半分が開始、右半分がゴールのできごとの場面。どれも本物の地形(シード 20261102 を PreviewTerrainDump で書き出したもの)を
 *   斜め上から見た絵(IsoScenes。データがないときだけ下の横から見た絵)。
 *   ワールド開始 = 右に海のある砂浜から海の方へ走る / ネザーイン = ネザーの溶岩のそばで、火のついたネザーゲートから火打石を持って出てくる /
 *   廃要塞到着 = 金ブロックの山の方へ走る(金ブロックの上と手前の地形・ブロックは消してある) / ネザー要塞到着 = ネザー要塞の橋の上を石の剣を持って走る /
 *   ブレイズロッド入手 = スポナーの台へ上る段でブレイズロッドを持つ(足元より上のネザーラックは掘ってある) /
 *   ブラインド = 草原でネザーゲートから出てくる(エンダーアイ) / エンド要塞到着 = 始まりの階段を出た所で、通路の先へ走る
 *   (要塞のブロックだけ。石などの地形は消し、床から高さ 2 までで切る) /
 *   エンドイン = エンドの黒曜石の足場でエンダーパールを構えて見上げる / ドラゴン討伐 = 噴水の柱の上の空を見上げる(卵は本物の段々の形) /
 *   クレジット = 噴水の岩盤のふちを走って出口のポータルに飛び込む直前 / 前回のゴール = ゴールと同じ場面。
 *   噴水は EndPortalFeature と同じ(真ん中の柱を中心に、床は |x| ≤ 2 が岩盤・|x| = 3 がエンドストーン、縁は |x| = 3、
 *   柱は 4 段で、上から 2 段目の左右に松明)。
 *   開始・ゴールは画面で直している目標(MissionManager.draft)。
 * 右上: ゲーム中と同じ丸(MissionHud.dots。数えている目標の本物の進み具合)。
 *   丸が入りきらないときは縮める。
 * 左下: 成功率が ON なら「a/b回 (直近c回)」(a = 直近の成功の数(本物)、b = 成功の回数の設定、c = 直近の回数の設定)。
 *   平均タイムだけなら「平均 m:ss (目標 m:ss以下)」。どちらも OFF なら「挑戦 n回」。
 * </pre>
 */
final class MissionPreview {
    private MissionPreview() {
    }

    private static final int COLS = 8, ROWS = 6;
    private static final int W = COLS * 16, H = ROWS * 16;
    /** 半分の幅(16px = 1 ブロックの座標で。画面では半分に縮めるので 1 ブロック 8px) */
    private static final int HALF = W;
    /** 地面の一番上の行(0 = 一番上、11 = 一番下) */
    private static final int GROUND = 9;
    private static final int SKY_NETHER = 0xFF4A1A1A, SKY_END = 0xFF14101C, SKY_DARK = 0xFF15171A;

    private static TextRenderer tr() {
        return MinecraftClient.getInstance().textRenderer;
    }

    private static Identifier id(String path) {
        return new Identifier("minecraft", path);
    }

    static Preview preview() {
        return (dh, m, x, y, w) -> {
            MissionManager mm = MissionManager.INSTANCE;
            Mission draft = mm.draft();
            // 丸と数字は今の画面の設定(下書き)で出す。設定済みの目標と同じなら本物の進み具合、違えば空(設定すると消えるため)
            Mission real = mm.mission();
            if (!real.defined || !real.sameDefinition(draft)) {
                real = new Mission();
                real.copyDefinition(draft);
            }
            try (PreviewScene s = new PreviewScene(w)) {
                int h = s.window(m, x, y, COLS, ROWS, PreviewScene.Sky.OVERWORLD);
                // ---- 背景: 左 = 開始、右 = ゴール(16px = 1 ブロックで描いて半分に縮める)
                m.push();
                m.scale(0.5F, 0.5F, 1);
                String start = "prev_goal".equals(draft.start) ? draft.goal : draft.start;
                scene(s, m, start, 0);
                scene(s, m, draft.goal, HALF);
                m.pop();
                PreviewScene.flat();
                DrawableHelper.fill(m, W / 2, 0, W / 2 + 1, H, 0x80000000);
                // ---- 右上: ゲーム中と同じ丸
                dots(m, real);
                // ---- 左下: 数字
                String line;
                if (draft.useOfN) {
                    line = Lang.t("%s/%s回 (直近%s回)", real.recentSuccesses(), draft.ofNeed, draft.ofN);
                } else if (draft.useAvg) {
                    int avg = real.recentAverage();
                    line = Lang.t("平均 %s (目標 %s以下)", avg >= 0 ? Mission.time(avg) : "-:--", Mission.time(draft.avgSec * 20));
                } else {
                    line = Lang.t("挑戦 %s回", real.attempts());
                }
                int lw = tr().getWidth(line);
                DrawableHelper.fill(m, 2, H - 13, 2 + lw + 4, H - 2, 0x50000000);
                tr().drawWithShadow(m, line, 4, H - 11, 0xFFFFFF);
                return h;
            }
        };
    }

    /** MissionHud.render と同じ丸(★ は達成。横 5 個まで、超えたら下の段へ) */
    private static void dots(MatrixStack m, Mission ms) {
        int[] d = MissionHud.dots(ms);
        int star = ms.achieved ? 10 : 0;
        int per = MissionHud.PER;
        int cols = Math.min(per, d.length), rows = (d.length + per - 1) / per;
        int dw = cols * 8 + star;
        float sc = Math.min(1, (W - 48) / (float) (dw + 4));
        m.push();
        m.translate(W - 4 - dw * sc, 6, 0);
        m.scale(sc, sc, 1);
        DrawableHelper.fill(m, -2, -2, dw + 2, 9 * rows, 0x50000000);
        if (ms.achieved) {
            tr().drawWithShadow(m, "★", 0, 0, 0xFFC830);
        }
        for (int i = 0; i < d.length; i++) {
            tr().drawWithShadow(m, d[i] == MissionHud.EMPTY ? "○" : "●", star + (i % per) * 8, (i / per) * 9, d[i]);
        }
        m.pop();
    }

    // ------------------------------------------------------------ 場面(ox = 半分の左端。1 マス 16)

    private static void sky(MatrixStack m, int ox, int color) {
        DrawableHelper.fill(m, ox, 0, ox + HALF, H * 2, color);
    }

    private static void b(PreviewScene s, MatrixStack m, int ox, String tex, int col, int row) {
        s.block(m, id(tex), ox + col * 16, row * 16, 1);
    }

    private static void row(PreviewScene s, MatrixStack m, int ox, String tex, int row) {
        for (int c = 0; c < 8; c++) {
            b(s, m, ox, tex, c, row);
        }
    }

    private static void ground(PreviewScene s, MatrixStack m, int ox, String top, String under) {
        row(s, m, ox, top, GROUND);
        row(s, m, ox, under, GROUND + 1);
        row(s, m, ox, under, GROUND + 2);
    }

    private static void player(MatrixStack m, int ox, double col, double feetRow, boolean right, MobModels.Pose p) {
        MobModels.biped(m, Who.PLAYER, (float) (ox + col * 16), (float) (feetRow * 16), right, p);
    }

    /** ネザーゲート(枠の左下が col, 枠の一番下の行が bottom。地面の上に建てる。枠 4×5、中は 2×3) */
    private static void portal(PreviewScene s, MatrixStack m, int ox, int col, int bottom) {
        for (int r = bottom - 4; r <= bottom; r++) {
            b(s, m, ox, "block/obsidian", col, r);
            b(s, m, ox, "block/obsidian", col + 3, r);
        }
        for (int c = col + 1; c <= col + 2; c++) {
            b(s, m, ox, "block/obsidian", c, bottom - 4);
            b(s, m, ox, "block/obsidian", c, bottom);
            for (int r = bottom - 3; r <= bottom - 1; r++) {
                b(s, m, ox, "block/nether_portal", c, r);
            }
        }
    }

    /** 噴水の真ん中の列(半分の 0〜6 列が噴水、7 列目は島のエンドストーン) */
    private static final int FC = 3;

    /** 噴水(EndPortalFeature と同じ形を真ん中で切った断面)。portal = 出口のポータルが開いている */
    private static void fountain(PreviewScene s, MatrixStack m, int ox, boolean portal) {
        sky(m, ox, SKY_END);
        row(s, m, ox, "block/end_stone", GROUND + 1);
        row(s, m, ox, "block/end_stone", GROUND + 2);
        for (int c = 0; c < 8; c++) {
            int d = Math.abs(c - FC);
            b(s, m, ox, d <= 2 ? "block/bedrock" : "block/end_stone", c, GROUND);
            if (d == 3) {
                b(s, m, ox, "block/bedrock", c, GROUND - 1); // 縁
            }
        }
        if (portal) {
            // 出口のポータル(高さ 12/16。中は黒に星の点)
            for (int c = FC - 2; c <= FC + 2; c++) {
                if (c == FC) {
                    continue;
                }
                float x0 = ox + c * 16, y0 = (GROUND - 1) * 16 + 4;
                MobModels.fill(m, x0, y0, x0 + 16, GROUND * 16, 0xFF050510);
                MobModels.fill(m, x0 + 3 + (c * 5) % 9, y0 + 3, x0 + 5 + (c * 5) % 9, y0 + 5, 0xFF6FD3C4);
                MobModels.fill(m, x0 + 11 - (c * 3) % 7, y0 + 8, x0 + 13 - (c * 3) % 7, y0 + 10, 0xFF9AE0B0);
            }
        }
        for (int r = GROUND - 4; r <= GROUND - 1; r++) {
            b(s, m, ox, "block/bedrock", FC, r); // 柱 4 段
        }
        // 柱の上から 2 段目の左右の松明(壁の松明。根元を柱の面に付け、外へ傾ける)
        torch(m, ox + (FC - 1) * 16, (GROUND - 3) * 16, -1);
        torch(m, ox + (FC + 1) * 16, (GROUND - 3) * 16, 1);
    }

    private static void beach(PreviewScene s, MatrixStack m, int ox) {
        Identifier water = id("block/water_still");
        for (int r = 0; r < BEACH.length; r++) {
            for (int c = 0; c < 8; c++) {
                char ch = BEACH[r].charAt(c);
                switch (ch) {
                    case 's':
                        b(s, m, ox, "block/sand", c, r);
                        break;
                    case 'n':
                        b(s, m, ox, "block/sandstone", c, r);
                        break;
                    case 'S':
                        b(s, m, ox, "block/stone", c, r);
                        break;
                    case '~': {
                        boolean top = r == 0 || BEACH[r - 1].charAt(c) != '~';
                        partColor(m, water, ox + c * 16, r * 16, 0, top ? 2 : 0, 16, 16, 0, top ? 2 : 0, 16, 16, WATER_TINT, 0.8F);
                        break;
                    }
                    default:
                        break;
                }
            }
        }
    }

    // ------------------------------------------------------------ 斜め上から(アイソメトリック)

    /** 斜め上から描く場面(IsoScenes のデータがあるもの)。なければ横から見た断面で描く */
    private static String isoKey(String key) {
        switch (key) {
            case "fortress":
            case "bastion":
            case "blaze_rod":
            case "stronghold":
            case "end":
            case "kill":
            case "credits":
            case "nether":
            case "blind":
                return key;
            default:
                return "start";
        }
    }

    /** 斜め上から描けたら true */
    private static boolean iso(MatrixStack m, String key, int ox) {
        String k = isoKey(key);
        IsoScenes.Scene sc = k == null ? null : IsoScenes.get(k);
        if (sc == null) {
            return false;
        }
        int bg = k.equals("stronghold") ? SKY_DARK : k.equals("start") || k.equals("blind") ? 0 : k.equals("end") || k.equals("kill") || k.equals("credits")
                ? SKY_END : SKY_NETHER;
        if (bg != 0) {
            sky(m, ox, bg);
        }
        int[] st = scissor(m, ox, 0, ox + HALF, H * 2);
        try {
            IsoScenes.draw(m, sc, ox, () -> isoPlayer(m, ox + sc.px, sc.py, k, sc.item));
        } finally {
            unscissor(st);
        }
        return true;
    }

    /**
     * 斜め上から見たプレイヤー(足元が画面の (x, y))。ブロックに合わせて 0.75 倍(1 ブロックの横幅 24 単位)、30 度見下ろし。
     * 場面ごとのポーズは止め絵。向き: turn 45 = +x(画面の右下)、135 = +z(左下)、-45 = -z(右上)、-135 = -x(左上)
     */
    private static void isoPlayer(MatrixStack m, float x, float y, String key, String item) {
        m.push();
        m.translate(x, y, 0);
        m.scale(0.75F, 0.75F, 0.75F);
        // biped は奥行き 200 へずらしてから描くので、傾けるとその分だけ縦にずれる。先に打ち消す(200 × sin(-30°) = -100)
        m.translate(0, 200 * Math.sin(Math.toRadians(-30)), 0);
        m.multiply(Vector3f.POSITIVE_X.getDegreesQuaternion(-30));
        ItemStack held = "blaze_rod".equals(item) ? new ItemStack(Items.BLAZE_ROD) : "ender_eye".equals(item) ? new ItemStack(Items.ENDER_EYE)
                : "ender_pearl".equals(item) ? new ItemStack(Items.ENDER_PEARL) : "flint_and_steel".equals(item) ? new ItemStack(Items.FLINT_AND_STEEL)
                : "stone_sword".equals(item) ? new ItemStack(Items.STONE_SWORD) : ItemStack.EMPTY;
        MobModels.biped(m, Who.PLAYER, 0, 0, true, isoPose(key).holdRight(held));
        m.pop();
    }

    /** 走っている途中の止め絵(脚と腕を大きく開く) */
    private static MobModels.Pose run() {
        MobModels.Pose p = MobModels.pose().walk(0.25);
        p.stride = 0.95;
        return p;
    }

    /** 場面ごとのポーズと向き */
    private static MobModels.Pose isoPose(String key) {
        switch (key) {
            case "start": // 海の方へ走り出す
                return run().turn(45);
            case "nether": // ネザーゲートから一歩踏み出す(火打石)
            case "blind": // ネザーゲートから一歩踏み出す(エンダーアイ)
                return MobModels.pose().walk(0.25).turn(135);
            case "bastion": // 金ブロックの山の方へ走る
                return run().turn(-95);
            case "fortress": // 橋の上を走る(石の剣)
                return run().turn(45);
            case "blaze_rod": // ブレイズロッドを高く掲げる
                return MobModels.pose().still().right(-2.8).turn(45);
            case "stronghold": // 通路の伸びている方へ走る
                return run().turn(45);
            case "end": // エンダーパールを前に構えて塔の方を見上げる
                return MobModels.pose().still().right(-1.3).head(-0.5).turn(45);
            case "kill": // 柱の上の空を見上げる
                return MobModels.pose().still().head(-1.0).turn(0);
            case "credits": // 噴水のふちから出口のポータルへ飛び込む直前
                return run().turn(34);
            default:
                return MobModels.pose().still().turn(45);
        }
    }

    /** 枠の一部 (x0, y0)〜(x1, y1) だけに描く(今の切り抜きとも重ねる)。戻すための値を返す */
    private static int[] scissor(MatrixStack m, float x0, float y0, float x1, float y1) {
        int[] prev = new int[4];
        GL11.glGetIntegerv(GL11.GL_SCISSOR_BOX, prev);
        boolean was = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
        Vector4f a = new Vector4f(x0, y0, 0, 1), b = new Vector4f(x1, y1, 0, 1);
        a.transform(m.peek().getModel());
        b.transform(m.peek().getModel());
        MinecraftClient mc = MinecraftClient.getInstance();
        double gs = mc.getWindow().getScaleFactor();
        int fh = mc.getWindow().getFramebufferHeight();
        int left = (int) Math.ceil(a.getX() * gs), right = (int) Math.floor(b.getX() * gs);
        int top = fh - (int) Math.ceil(a.getY() * gs), bottom = fh - (int) Math.floor(b.getY() * gs);
        if (was) {
            left = Math.max(left, prev[0]);
            right = Math.min(right, prev[0] + prev[2]);
            bottom = Math.max(bottom, prev[1]);
            top = Math.min(top, prev[1] + prev[3]);
        }
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor(left, bottom, Math.max(0, right - left), Math.max(0, top - bottom));
        return new int[]{prev[0], prev[1], prev[2], prev[3], was ? 1 : 0};
    }

    private static void unscissor(int[] st) {
        GL11.glScissor(st[0], st[1], st[2], st[3]);
        if (st[4] == 0) {
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
        }
    }

    // ------------------------------------------------------------ 本物の構造物の断面(PreviewTerrainDump --only structures)

    /** 横から見た 8×12 のマス。行は上から、1 マスは「パレットの字 + 奥行き(0 = 一番手前)」を 1〜2 組(手前から)、空は . */
    private static final class Grid {
        final Identifier[] tex;
        final String[] shape;
        final String[] rows;
        /** 奥行き 1 ごとに暗くする割合 */
        final float fall;

        Grid(String[] palette, float fall, String[] rows) {
            this.fall = fall;
            tex = new Identifier[palette.length];
            shape = new String[palette.length];
            for (int i = 0; i < palette.length; i++) {
                String[] p = palette[i].split(",");
                tex[i] = id("block/" + p[0]);
                shape[i] = p[1];
            }
            this.rows = rows;
        }
    }

    /** ネザー要塞の橋(fortress0、北から見た z = 62 の面。x 6〜13・高さ 67〜56)。窓はネザーレンガのフェンス */
    private static final Grid FORTRESS = new Grid(
            new String[]{"nether_bricks,full", "nether_bricks,fence"}, 0.4F,
            new String[]{
                    ". . . . . . . .",
                    ". . . . . . . .",
                    ". . . . . . . .",
                    ". . . . . . . .",
                    ". . . . . . . .",
                    ". . . . . . . .",
                    ". . . . . . . .",
                    "A0 A0 A0 A0 A0 A0 A0 A0",
                    "A0 A0 B0A1 A0 A0 B0A1 A0 A0",
                    "A0 A0 B0A1 A0 A0 B0A1 A0 A0",
                    "A0 A0 B0A1 A0 A0 B0A1 A0 A0",
                    "A0 A0 B0A1 A0 A0 B0A1 A0 A0"
            });

    /** 廃要塞の橋と、金ブロックをのせた柱(bastion0、北から見た z 40〜59。x 14〜21・高さ 75〜64) */
    private static final Grid BASTION = new Grid(
            new String[]{"gold_block,full", "polished_blackstone_bricks,stairsBF", "polished_blackstone_bricks,stairsBR",
                    "cracked_polished_blackstone_bricks,full", "polished_blackstone_bricks,stairsBL", "polished_blackstone_bricks,full",
                    "chiseled_polished_blackstone,full", "blackstone,full", "polished_basalt_side,full"},
            0.12F, new String[]{
                    ". . . . . . . .",
                    ". . . . . . . .",
                    ". . . . . . . .",
                    ". . . . . . . .",
                    ". A9 A9 A9 . . . .",
                    ". A8 A8 A8 . . . .",
                    ". B8C9 B8D9 E8E9 . . . .",
                    ". F8 G8 F8 . . . .",
                    ". H9 F8 F8 I9 . . .",
                    "H9 D9 F7 F7 D7 F9 H9 F9",
                    "H9 F8 D7 F7 F7 D9 F9 D9",
                    "H9 D8 F8 F8 F9 F9 F9 F9"
            });

    /** ネザー要塞のスポナー(spawner1、北から見た z = 11 の面。x 8〜15・高さ 74〜63)。上り段と、柵で囲んだ台の上のスポナー */
    private static final Grid SPAWNER = new Grid(
            new String[]{"nether_bricks,fence", "nether_bricks,full", "spawner,full"}, 0.15F,
            new String[]{
                    ". . . . . . . .",
                    ". . . . . . . .",
                    ". . . . . . . A0A1",
                    ". . . . . . . A0A1",
                    ". . A3A4 A4 A4 A4 A4 A0A1",
                    ". B3 B3 B4 C1 B4 B4 B0",
                    "B3 B3 B0 B0 B0 B0 B0 .",
                    "B3 B0 B0 B0 B0 B0 B0 .",
                    "B0 B0 B0 B0 B0 B0 B0 .",
                    "B0 B0 B0 B0 B0 B0 B0 .",
                    "B0 B0 B0 B0 B0 B0 B0 .",
                    ". . . . . . . ."
            });

    /** 要塞の始まりのらせん階段を出た最初の部屋(stronghold0、北から見た z 19〜25。x 22〜29・高さ 49〜38)。左が階段の壁、右の壁に松明 */
    private static final Grid STRONGHOLD = new Grid(
            new String[]{"cracked_stone_bricks,full", "mossy_stone_bricks,full", "stone_bricks,full", "torch,walltorchL"}, 0.12F,
            new String[]{
                    "A0 . . . . . . .",
                    "A0 . . . . . . .",
                    "B0 A0 A0 C0 C0 C0 C0 C0",
                    "C0 C0 A5 C5 C5 C5 C5 A5",
                    "B0 C0 C5 B5 B5 C5 . .",
                    "A3 C3 C5 C5 B5 C5 . D2",
                    "C3 C3 B5 B5 C5 . C0 C0",
                    "C3 C3 C5 C5 B5 . B0 B0",
                    "A0 A0 B0 C0 A0 A0 C0 C0",
                    ". B0 A5 C5 B5 . A0 B0",
                    ". B0 A0 A0 C0 A0 B0 A0",
                    ". . . . . . . ."
            });

    /**
     * 砂浜と海(説明の見本の水の地形 sea.txt.gz の z = 448 を南から見た x -1〜6・高さ 70〜59)。
     * s 砂 / n 砂岩 / S 石 / ~ 水(水面は 8/9)/ . 空
     */
    private static final String[] BEACH = {
            "........",
            "........",
            "........",
            "........",
            "........",
            "........",
            "........",
            "ss......",
            "sssss~~~",
            "ssssss~~",
            "Snsssss~",
            "SnnnSsss"};
    private static final int WATER_TINT = 0x3F76E4;

    /**
     * マスを描く。front = true なら奥行き ≤ depth のもの、false なら奥行き > depth のもの(間にプレイヤーを描くため)。
     * 明るさは、いちばん手前のマスを 1 として奥ほど暗く
     */
    private static void grid(MatrixStack m, int ox, Grid g, int depth, boolean front) {
        int min = 9;
        for (String r : g.rows) {
            for (String t : r.split(" ")) {
                for (int k = 0; k + 1 < t.length(); k += 2) {
                    min = Math.min(min, t.charAt(k + 1) - '0');
                }
            }
        }
        for (int r = 0; r < g.rows.length; r++) {
            String[] cells = g.rows[r].split(" ");
            for (int c = 0; c < cells.length; c++) {
                String t = cells[c];
                // 奥から手前へ
                for (int k = t.length() - 2; k >= 0; k -= 2) {
                    if (t.charAt(k) == '.') {
                        continue;
                    }
                    int i = t.charAt(k) - 'A';
                    int dt = t.charAt(k + 1) - '0';
                    if ((dt <= depth) != front) {
                        continue;
                    }
                    float shade = Math.max(0.45F, 1 - (dt - min) * g.fall);
                    shape(m, g.tex[i], g.shape[i], ox + c * 16, r * 16, shade);
                }
            }
        }
    }

    /** 形ごとに、マスの中の描く所(16 分の 1 単位) */
    private static void shape(MatrixStack m, Identifier t, String sh, float x, float y, float k) {
        switch (sh) {
            case "slabB":
                part(m, t, x, y, 0, 8, 16, 16, 0, 8, 16, 16, k);
                break;
            case "slabT":
                part(m, t, x, y, 0, 0, 16, 8, 0, 0, 16, 8, k);
                break;
            case "stairsBR":
                part(m, t, x, y, 0, 8, 16, 16, 0, 8, 16, 16, k);
                part(m, t, x, y, 8, 0, 16, 8, 8, 0, 16, 8, k);
                break;
            case "stairsBL":
                part(m, t, x, y, 0, 8, 16, 16, 0, 8, 16, 16, k);
                part(m, t, x, y, 0, 0, 8, 8, 0, 0, 8, 8, k);
                break;
            case "stairsTR":
                part(m, t, x, y, 0, 0, 16, 8, 0, 0, 16, 8, k);
                part(m, t, x, y, 8, 8, 16, 16, 8, 8, 16, 16, k);
                break;
            case "stairsTL":
                part(m, t, x, y, 0, 0, 16, 8, 0, 0, 16, 8, k);
                part(m, t, x, y, 0, 8, 8, 16, 0, 8, 8, 16, k);
                break;
            case "fence": // 柱と 2 本の横木
                part(m, t, x, y, 6, 0, 10, 16, 6, 0, 10, 16, k);
                part(m, t, x, y, 0, 6, 16, 9, 0, 6, 16, 9, k);
                part(m, t, x, y, 0, 12, 16, 15, 0, 12, 16, 15, k);
                break;
            case "chain":
                part(m, t, x, y, 6, 0, 9, 16, 0, 0, 3, 16, k);
                break;
            case "lantern": // 本体 6×7 と上の 4×2
                part(m, t, x, y, 5, 9, 11, 16, 0, 2, 6, 9, k);
                part(m, t, x, y, 6, 7, 10, 9, 1, 0, 5, 2, k);
                break;
            case "walltorchR":
                torch(m, x, y, 1);
                break;
            case "walltorchL":
                torch(m, x, y, -1);
                break;
            case "walltorchF":
                torch(m, x, y, 0);
                break;
            default: // full・stairsBF・stairsTF(向きが手前か奥の階段は、横からは四角に見える)
                part(m, t, x, y, 0, 0, 16, 16, 0, 0, 16, 16, k);
                break;
        }
    }

    /**
     * 壁の松明(マスの左上 (x, y))。lean = 1: 左の壁に付いて右へ傾く / -1: 右の壁に付いて左へ傾く / 0: まっすぐ。
     * template_torch_wall と同じ: 棒は幅 2・長さ 10、根元は壁の面の高さ 3.5、22.5 度傾く(先は壁から約 3.8 離れる)
     */
    private static void torch(MatrixStack m, float x, float y, int lean) {
        float bx = lean > 0 ? 0 : lean < 0 ? 16 : 8, tx = bx + lean * 3.8F;
        MinecraftClient mc = MinecraftClient.getInstance();
        Sprite sp = mc.getSpriteAtlas(SpriteAtlasTexture.BLOCK_ATLAS_TEX).apply(id("block/torch"));
        PreviewScene.flat();
        mc.getTextureManager().bindTexture(SpriteAtlasTexture.BLOCK_ATLAS_TEX);
        Matrix4f mat = m.peek().getModel();
        BufferBuilder bb = Tessellator.getInstance().getBuffer();
        bb.begin(GL11.GL_QUADS, VertexFormats.POSITION_COLOR_TEXTURE);
        float u0 = sp.getFrameU(7), u1 = sp.getFrameU(9), v0 = sp.getFrameV(6), v1 = sp.getFrameV(16);
        float yb = y + 12.5F, yt = y + 2.5F;
        bb.vertex(mat, x + bx - 1, yb, 0).color(1F, 1F, 1F, 1F).texture(u0, v1).next();
        bb.vertex(mat, x + bx + 1, yb, 0).color(1F, 1F, 1F, 1F).texture(u1, v1).next();
        bb.vertex(mat, x + tx + 1, yt, 0).color(1F, 1F, 1F, 1F).texture(u1, v0).next();
        bb.vertex(mat, x + tx - 1, yt, 0).color(1F, 1F, 1F, 1F).texture(u0, v0).next();
        Tessellator.getInstance().draw();
    }

    /** ブロックの絵の (u0, v0)〜(u1, v1)(16 分の 1)を、マスの左上 (x, y) からの (x0, y0)〜(x1, y1) に、明るさ k で描く */
    private static void part(MatrixStack m, Identifier tex, float x, float y, float x0, float y0, float x1, float y1,
                             float u0, float v0, float u1, float v1, float k) {
        int g = Math.round(k * 255);
        partColor(m, tex, x, y, x0, y0, x1, y1, u0, v0, u1, v1, (g << 16) | (g << 8) | g, 1);
    }

    /** part の色つき(rgb を掛ける、a は透明度) */
    private static void partColor(MatrixStack m, Identifier tex, float x, float y, float x0, float y0, float x1, float y1,
                                  float u0, float v0, float u1, float v1, int rgb, float a) {
        float cr = ((rgb >> 16) & 255) / 255F, cg = ((rgb >> 8) & 255) / 255F, cb = (rgb & 255) / 255F;
        MinecraftClient mc = MinecraftClient.getInstance();
        Sprite sp = mc.getSpriteAtlas(SpriteAtlasTexture.BLOCK_ATLAS_TEX).apply(tex);
        PreviewScene.flat();
        mc.getTextureManager().bindTexture(SpriteAtlasTexture.BLOCK_ATLAS_TEX);
        Matrix4f mat = m.peek().getModel();
        BufferBuilder bb = Tessellator.getInstance().getBuffer();
        bb.begin(GL11.GL_QUADS, VertexFormats.POSITION_COLOR_TEXTURE);
        float su0 = sp.getFrameU(u0), su1 = sp.getFrameU(u1), sv0 = sp.getFrameV(v0), sv1 = sp.getFrameV(v1);
        bb.vertex(mat, x + x0, y + y1, 0).color(cr, cg, cb, a).texture(su0, sv1).next();
        bb.vertex(mat, x + x1, y + y1, 0).color(cr, cg, cb, a).texture(su1, sv1).next();
        bb.vertex(mat, x + x1, y + y0, 0).color(cr, cg, cb, a).texture(su1, sv0).next();
        bb.vertex(mat, x + x0, y + y0, 0).color(cr, cg, cb, a).texture(su0, sv0).next();
        Tessellator.getInstance().draw();
    }

    private static void scene(PreviewScene s, MatrixStack m, String key, int ox) {
        PreviewScene.flat();
        if (iso(m, key, ox)) {
            return; // 斜め上から(本物の地形)
        }
        MobModels.Pose stand = MobModels.pose().still();
        switch (key) {
            case "nether": // ネザーでネザーゲートから出てくる
                sky(m, ox, SKY_NETHER);
                ground(s, m, ox, "block/netherrack", "block/netherrack");
                portal(s, m, ox, 0, GROUND - 1);
                player(m, ox, 5.0, GROUND, true, MobModels.pose().walk(0.25));
                break;
            case "blind": // 草原でネザーゲートから出てくる
                ground(s, m, ox, "block/grass_block_side", "block/dirt");
                portal(s, m, ox, 0, GROUND - 1);
                player(m, ox, 5.0, GROUND, true, MobModels.pose().walk(0.25));
                break;
            case "bastion": // 廃要塞の橋の上(本物の断面。プレイヤーは橋の上、柱の右)
                sky(m, ox, SKY_NETHER);
                grid(m, ox, BASTION, 9, true);
                player(m, ox, 5.6, 9, false, stand);
                break;
            case "fortress": // ネザー要塞の橋の上(本物の断面。プレイヤーは橋の通路にいて、手前の低い壁に足が隠れる)
                sky(m, ox, SKY_NETHER);
                grid(m, ox, FORTRESS, 0, false);
                player(m, ox, 3.5, 8, true, MobModels.pose().walk(0.25));
                grid(m, ox, FORTRESS, 0, true);
                break;
            case "blaze_rod": // ネザー要塞のスポナーの台(本物の断面)。上り段の途中でブレイズロッドを持つ
                sky(m, ox, SKY_NETHER);
                grid(m, ox, SPAWNER, 9, true);
                player(m, ox, 1.5, 7, true, MobModels.pose().still().right(-0.6).holdRight(new ItemStack(Items.BLAZE_ROD)));
                break;
            case "stronghold": // 要塞の始まりの階段を出た最初の部屋(本物の断面)。エンダーアイを持つ
                sky(m, ox, SKY_DARK);
                grid(m, ox, STRONGHOLD, 9, true);
                player(m, ox, 3.5, 8, true, MobModels.pose().still().right(-0.9).holdRight(new ItemStack(Items.ENDER_EYE)));
                break;
            case "end": // エンドの黒曜石の足場でエンダーパールを構える
                sky(m, ox, SKY_END);
                for (int c = 1; c <= 5; c++) {
                    b(s, m, ox, "block/obsidian", c, GROUND);
                }
                player(m, ox, 3.0, GROUND, true, MobModels.pose().still().head(-0.2).right(-0.7).holdRight(new ItemStack(Items.ENDER_PEARL)));
                break;
            case "kill": // 噴水の柱の上のドラゴンの卵
                fountain(s, m, ox, false);
                b(s, m, ox, "block/dragon_egg", FC, GROUND - 5);
                player(m, ox, 1.5, GROUND, true, MobModels.pose().still().head(-0.4));
                break;
            case "credits": // 出口のポータルに飛び込む
                fountain(s, m, ox, true);
                player(m, ox, 4.6, GROUND - 1.2, true, MobModels.pose().walk(0.25));
                break;
            default: // ワールド開始: 右に海のある砂浜(本物の地形の断面)
                beach(s, m, ox);
                player(m, ox, 0.9, 7, true, stand);
                break;
        }
    }
}
