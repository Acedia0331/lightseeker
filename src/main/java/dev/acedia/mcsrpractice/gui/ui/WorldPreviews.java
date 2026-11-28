package dev.acedia.mcsrpractice.gui.ui;

import static dev.acedia.mcsrpractice.gui.ui.WorldScene.*;
import static dev.acedia.mcsrpractice.gui.ui.PreviewScene.ease;
import static dev.acedia.mcsrpractice.gui.ui.PreviewScene.clamp;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.acedia.mcsrpractice.McsrPracticeClient;
import dev.acedia.mcsrpractice.config.PracticeConfig;
import dev.acedia.mcsrpractice.gui.ui.UiModel.Preview;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawableHelper;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.DiffuseLighting;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.texture.SpriteAtlasTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.util.math.Vector3f;
import net.minecraft.client.util.math.Vector4f;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Matrix4f;
import org.lwjgl.opengl.GL11;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.GZIPInputStream;

/**
 * 本物の地形の一人称で見せる見本(〜)。地形はシード 20261102 の 1.16.1 のワールドから切り取った(PreviewTerrainDump)もので、
 * assets/mcsrpractice/preview/*.txt.gz(1 行目に x0 y0 z0 横 高さ 奥行き、続けて高さごと・z ごとに x の並びで 1 マス 1 文字)。
 * 見える面は最初に 1 回だけ数えておき、描くたびに目の前の面だけを描く(後ろ・遠すぎる面・裏側は描かない)。
 *
 * <pre>
 * 水の透明度(カード water): 海辺の砂浜(-2.5, 447.5)で左右を見回してから海へ歩いて入り、水面から 2 ブロックほど潜って
 *   そのまま沈没船(x 16〜24、z 448〜463)の方へ泳ぐ(動きは 1 本の道を、歩く・泳ぐ速さでなめらかにたどる)。
 *   水面は WaterVision が設定の濃さにした本物の絵(water_still)に冷たい海の水の色 0x3D57D6。水の中の霧は
 *   BackgroundRenderer・WaterVision と同じ EXP2(濃さ (0.05 - 見えやすさ²×0.03)×設定%)、色は 0x050533 を見えやすさで明るくしたもの。
 * 溶岩の透明度(カード lava): ネザーの天井の低い洞窟の溶岩湖。廃ポータル(x 612〜617、高さ 29〜30、z 580〜583)が溶岩の底に沈んでいる。
 *   火炎耐性がある状態で岸(610.5, 596.5)で見回してから、廃ポータルの方へ歩いて溶岩に入る。動きは LivingEntity.travel と同じ計算を
 *   1tick ずつ(地上: 歩く、空中: 重力 0.08 と ×0.98、溶岩: ×0.5 と下向き 0.02)。溶岩の面は LavaVision が設定の濃さにした本物の絵。
 *   溶岩の中の霧は LavaVision.afterFog と同じ(火炎耐性の 0〜3 ブロックを 100÷設定% 倍、0% は普段の霧)、色は (0.6, 0.1, 0)。
 *   溶岩の外はネザーの厚い霧(描画距離 12 チャンク)。足が溶岩に入ったら燃えている(炎は炎の高さの設定で描く)。
 * 炎の高さ(カード fire): 平原(-523.5, -1329.5)で北を向いて立ち、燃えている。炎は InGameOverlayRenderer.renderFireOverlay と
 *   同じ形(手と同じ画角 70°、左右 2 枚、白 0.9)を、元の絵 fire_1(32 コマ)を時刻で動かして、InGameOverlayRendererMixin と
 *   同じだけ下げて描く。0% なら描かない。
 * 見回しは、なめらかに動き出して、なめらかに止まる。地形はブロックの見える面だけ(明るさは上 1.0・南北 0.8・東西 0.6・下 0.5)。
 * 柵・扉・チェスト・草花・海草は描かない。階段・ハーフは 1 ブロックとして描く。
 * </pre>
 */
final class WorldPreviews {
    private WorldPreviews() {
    }

    // ------------------------------------------------------------ 水の透明度

    static Terrain sea;

    static Terrain sea() {
        if (sea == null) {
            sea = new Terrain("sea.txt.gz", 62);
            sea.build('~');
        }
        return sea;
    }

    /** 冷たい海の水の色・水の霧の色 */
    static final int WATER_COLOR = 0x3D57D6, WATER_FOG = 0x050533;
    /** 水面(高さ 62 の水の上、62 + 8/9)・水面に浮いているときの目の高さ */
    static final double SURFACE = 62 + 8 / 9.0, FLOAT_EYE = SURFACE + 0.2;
    /** 砂浜に立つ位置と、沈没船の方の向き・見回す角度 */
    static final double BEACH_X = -2.5, BEACH_Z = 447.5;
    static final float WRECK_YAW = -72, LOOK = 27;
    /** 沈没船の真ん中(x 16〜24、z 448〜463) */
    static final double WRECK_X = 20, WRECK_Z = 455.5;
    /** 見回し(0.3〜5.1 秒)のあと、道を進み始める */
    static final long LOOK_FROM = 300, LOOK_TO = 5100;
    /** 道: 砂浜 → 水に入る → 潜り始め → 潜り終わり(水面から 2 ブロックほど) → 沈没船の 4 ブロック手前 */
    static final double[][] SEA_PATH = {{BEACH_X, BEACH_Z}, {6.0, 448.5}, {11.5, 450.5}};
    /** 潜り始める・潜り終わる所(道の x)と、潜った目の高さ */
    static final double DIVE_FROM_X = 6.0, DIVE_TO_X = 9.0, DIVE_EYE = 60.9;
    /** 歩く速さ・水の中を進む速さ(ブロック/秒)、動き出し・止まるときの加速(ブロック/秒²) */
    static final double WALK_SPEED = 4.3, SWIM_SPEED = 1.9, ACCEL = 2.5;

    /** 道の長さ(ブロック)の位置 s の、x・z */
    static double[] pathAt(double[][] path, double s) {
        for (int i = 0; i + 1 < path.length; i++) {
            double dx = path[i + 1][0] - path[i][0], dz = path[i + 1][1] - path[i][1];
            double len = Math.sqrt(dx * dx + dz * dz);
            if (s <= len || i + 2 == path.length) {
                double u = clamp(s / len);
                return new double[]{path[i][0] + dx * u, path[i][1] + dz * u};
            }
            s -= len;
        }
        return path[path.length - 1];
    }

    static double pathLength(double[][] path) {
        double l = 0;
        for (int i = 0; i + 1 < path.length; i++) {
            l += Math.hypot(path[i + 1][0] - path[i][0], path[i + 1][1] - path[i][1]);
        }
        return l;
    }

    /** 足元の高さ(列の真ん中どうしの間をなめらかにつなぐ) */
    static double seaFeet(double x, double z) {
        int bx = (int) Math.floor(x - 0.5), bz = (int) Math.floor(z);
        return lerp(x - 0.5 - bx, sea().ground(bx, bz, 80) + 1, sea().ground(bx + 1, bz, 80) + 1);
    }

    /** 道の位置 (x, z) の目の高さ: 歩ける所は地面 + 1.62、深い所は水面に浮き、潜り始めから潜り終わりまでなめらかに沈む */
    static double seaEye(double x, double z) {
        double ground = seaFeet(x, z) + 1.62;
        double dive = ease((x - DIVE_FROM_X) / (DIVE_TO_X - DIVE_FROM_X));
        double water = lerp(dive, FLOAT_EYE, DIVE_EYE);
        return Math.max(ground, water);
    }

    /** 道を進んだ距離(ブロック)を 10ms ごとに。歩く・泳ぐ速さで、動き出しと止まるときはなめらかに */
    static double[] seaTravel;

    static double[] seaTravel() {
        if (seaTravel != null) {
            return seaTravel;
        }
        double total = pathLength(SEA_PATH);
        List<Double> out = new ArrayList<>();
        double s = 0, v = 0;
        while (s < total - 0.001 && out.size() < 3000) {
            out.add(s);
            double[] p = pathAt(SEA_PATH, s);
            double want = seaEye(p[0], p[1]) < FLOAT_EYE - 0.05 || p[0] > DIVE_FROM_X - 1.5 ? SWIM_SPEED : WALK_SPEED;
            // 残りで止まりきれる速さより速くしない
            want = Math.min(want, Math.sqrt(2 * ACCEL * (total - s)));
            v = v < want ? Math.min(want, v + ACCEL * 0.01) : Math.max(want, v - ACCEL * 2 * 0.01);
            s = Math.min(total, s + Math.max(v, 0.02) * 0.01);
        }
        out.add(total);
        double[] r = new double[out.size()];
        for (int i = 0; i < r.length; i++) {
            r[i] = out.get(i);
        }
        return seaTravel = r;
    }

    static long seaPeriod() {
        return LOOK_TO + seaTravel().length * 10L + 1200;
    }

    /** 時刻 t の、目の位置と向き {x, y, z, yaw, pitch} */
    static double[] waterPose(long t) {
        double[] travel = seaTravel();
        double total = pathLength(SEA_PATH);
        if (t < LOOK_TO) {
            return new double[]{BEACH_X, seaEye(BEACH_X, BEACH_Z), BEACH_Z, lookAround(t, LOOK_FROM, LOOK_TO, WRECK_YAW, LOOK), 12};
        }
        int i = (int) Math.min(travel.length - 1, (t - LOOK_TO) / 10);
        double s = travel[i];
        double[] p = pathAt(SEA_PATH, s);
        double u = s / total;
        double yaw = lerp(ease((p[0] - DIVE_FROM_X) / (SEA_PATH[2][0] - DIVE_FROM_X)), WRECK_YAW,
                Math.toDegrees(Math.atan2(-(WRECK_X - SEA_PATH[2][0]), WRECK_Z - SEA_PATH[2][1])));
        // 下を向く角度: 歩くとき 12° → 潜るとき 22° → 泳ぐとき 12°
        double dive = ease((p[0] - DIVE_FROM_X + 1) / (DIVE_TO_X - DIVE_FROM_X + 1));
        double pitch = u < 1 ? 12 + 10 * Math.sin(dive * Math.PI) : 12;
        return new double[]{p[0], seaEye(p[0], p[1]), p[1], yaw, pitch};
    }

    /** ClientPlayerEntity.getUnderwaterVisibility(潜ってからの tick) */
    static double underwaterVisibility(double ticks) {
        if (ticks >= 600) {
            return 1;
        }
        double h = clamp(ticks / 100.0);
        double i = ticks < 100 ? 0 : clamp((ticks - 100) / 500.0);
        return h * 0.6 + i * 0.39999998;
    }

    /** 目が水面より下になった時刻 */
    static long submergedAt() {
        long period = seaPeriod();
        for (long t = LOOK_TO; t < period; t += 10) {
            if (waterPose(t)[1] < SURFACE) {
                return t;
            }
        }
        return period;
    }

    static long submergedAt = -1;

    static Preview water() {
        return (dh, m, x, y, w) -> {
            Terrain t0 = sea();
            long period = seaPeriod();
            if (submergedAt < 0) {
                submergedAt = submergedAt();
            }
            long t = (long) (PreviewAnims.now() % period);
            double[] p = waterPose(t);
            boolean under = p[1] < SURFACE;
            try (PreviewScene s = new PreviewScene(w)) {
                int h = s.window(m, x, y, COLS, ROWS, PreviewScene.Sky.OVERWORLD);
                loadSprites();
                Fog fog = NO_FOG;
                int fogColor = 0;
                if (under) {
                    double vis = underwaterVisibility((t - submergedAt) / 50.0);
                    double density = (0.05 - vis * vis * 0.03) * PracticeConfig.waterFog / 100.0;
                    fog = d -> 1 - Math.exp(-(density * d) * (density * d));
                    // BackgroundRenderer: 水の霧の色を、見えやすさの分だけ一番明るい色まで上げる
                    int r = (WATER_FOG >> 16) & 255, g = (WATER_FOG >> 8) & 255, b = WATER_FOG & 255;
                    double k = 1 - vis + vis * Math.min(255.0 / Math.max(1, r), Math.min(255.0 / Math.max(1, g), 255.0 / Math.max(1, b)));
                    fogColor = (Math.min(255, (int) (r * k)) << 16) | (Math.min(255, (int) (g * k)) << 8) | Math.min(255, (int) (b * k));
                    fillWindow(m, fogColor);
                }
                begin3d();
                Cam cam = new Cam(m, (float) p[3], (float) p[4], p[0], p[1], p[2]);
                Faces f = new Faces(cam, fog, fogColor);
                terrain(f, t0, 192);
                f.draw(false);
                fluidSurface(f, t0, sprite("block/water_still"), WATER_COLOR, 192);
                f.draw(true);
                return h;
            }
        };
    }

    // ------------------------------------------------------------ 溶岩の透明度

    static Terrain lavaLake;

    static Terrain lavaLake() {
        if (lavaLake == null) {
            lavaLake = new Terrain("lava.txt.gz", -1);
            lavaLake.build('*');
        }
        return lavaLake;
    }

    /** 溶岩の面(高さ 31 の溶岩の上、31 + 8/9)・天井の下の床を探す高さ */
    static final double LAVA_SURFACE = 31 + 8 / 9.0;
    static final int UNDER_CEILING = 38;
    /** BackgroundRenderer: 溶岩の中の霧の色(0.6, 0.1, 0)・ネザーの荒地の霧の色 */
    static final int LAVA_FOG = 0x991A00, NETHER_FOG = 0x330808;
    /** ネザーの厚い霧(描画距離 12 チャンク = 192 ブロック: 始まり 192×0.05、終わり 192×0.5) */
    static final double NETHER_FOG_START = 9.6, NETHER_FOG_END = 96;
    /** 溶岩の中の霧(火炎耐性あり: 0〜3 ブロック)・霧なし(0%)の普段の霧(192×0.75〜192) */
    static final double LAVA_FOG_END = 3, PLAIN_FOG_START = 144, PLAIN_FOG_END = 192;
    /** 岸に立つ位置・向かう所(廃ポータルの南、溶岩の中) */
    static final double SHORE_X = 610.5, SHORE_Z = 596.5, GOAL_X = 609.5, GOAL_Z = 590.5;
    /** 沈んでから浮き始めるまで・沈んでから終わるまで(tick)、浮いて保つ目の高さ(溶岩の面から顔が出ない)、床との間 */
    static final int RISE_AFTER = 40, END_AFTER = 100;
    static final double HOLD_EYE = 31.3, FLOOR_GAP = 0.3;
    /** 沈んでいる廃ポータル(x 612〜617、高さ 29〜30、z 580〜583)の真ん中 */
    static final double PORTAL_X = 614.5, PORTAL_Y = 29.5, PORTAL_Z = 581.5;

    static double yawTo(double fx, double fz, double tx, double tz) {
        return Math.toDegrees(Math.atan2(-(tx - fx), tz - fz));
    }

    /**
     * 岸から溶岩へ入る動きを 1tick ずつ: {x, 足元の高さ, z, 溶岩の中か(1/0)}。LivingEntity.travel と同じ:
     * 地上は歩く(速さ ×0.546 + 0.098 ≒ 1tick 0.216 ブロック)、空中は重力(-0.08)のあと ×0.98、
     * 溶岩の中は 前へ 0.02 を足して ×0.5(1tick 0.04 ブロック)、上下は ×0.5 のあと -0.02(ゆっくり沈む)。
     * 目が溶岩の面より下になって 2 秒たったら浮き始め(1tick 0.06 ブロックまで)、顔が出ない高さ(目 31.3)で止まる。
     * 床には付かない(床の 0.3 上で止まる)。目が沈んでから 5 秒で終わる
     */
    static double[][] lavaSteps;

    static double[][] lavaSteps() {
        if (lavaSteps != null) {
            return lavaSteps;
        }
        Terrain t = lavaLake();
        double dx = GOAL_X - SHORE_X, dz = GOAL_Z - SHORE_Z, len = Math.hypot(dx, dz);
        dx /= len;
        dz /= len;
        double x = SHORE_X, z = SHORE_Z, feet = t.ground((int) Math.floor(x), (int) Math.floor(z), UNDER_CEILING) + 1, v = 0, vy = 0;
        int submerged = -1;
        boolean holding = false;
        List<double[]> out = new ArrayList<>();
        for (int tick = 0; tick < 600; tick++) {
            boolean inLava = feet < LAVA_SURFACE && t.at((int) Math.floor(x), (int) Math.floor(feet), (int) Math.floor(z)) == '*';
            out.add(new double[]{x, feet, z, inLava ? 1 : 0});
            if (submerged < 0 && feet + 1.62 < LAVA_SURFACE) {
                submerged = tick;
            }
            if (submerged >= 0 && tick - submerged >= END_AFTER) {
                break;
            }
            double left = Math.hypot(GOAL_X - x, GOAL_Z - z);
            double ground = t.ground((int) Math.floor(x), (int) Math.floor(z), (int) Math.floor(feet)) + 1;
            boolean onGround = feet <= ground + 1e-6;
            if (inLava) {
                v = (v + (left > 0.05 ? 0.02 : 0)) * 0.5;
                if (holding) {
                    vy = 0;
                } else {
                    feet += vy;
                    boolean rising = submerged >= 0 && tick - submerged >= RISE_AFTER;
                    // 浮くときは 1tick 0.06 ブロックまで速くなる(見やすさで決めた速さ)
                    vy = rising ? vy * 0.5 + 0.03 : vy * 0.5 - 0.02;
                    if (rising && feet + 1.62 >= HOLD_EYE) {
                        feet = HOLD_EYE - 1.62;
                        holding = true;
                    }
                }
            } else if (onGround) {
                v = v * 0.546 + (left > 0.05 ? 0.098 : 0);
                vy = 0;
            } else {
                feet += vy;
                vy = (vy - 0.08) * 0.98;
            }
            double step = Math.min(v, left);
            x += dx * step;
            z += dz * step;
            double floor = t.ground((int) Math.floor(x), (int) Math.floor(z), (int) Math.ceil(feet)) + 1;
            double min = floor + (inLava ? FLOOR_GAP : 0);
            if (feet < min) {
                feet = min;
                vy = Math.max(vy, 0);
            }
        }
        return lavaSteps = out.toArray(new double[0][]);
    }

    static long lavaPeriod() {
        return LOOK_TO + lavaSteps().length * 50L;
    }

    /** 時刻 t の、目の位置と向き {x, y, z, yaw, pitch, 溶岩に入っているか} */
    static double[] lavaPose(long t) {
        double toPortal = yawTo(SHORE_X, SHORE_Z, PORTAL_X, PORTAL_Z);
        if (t < LOOK_TO) {
            double feet = lavaLake().ground((int) Math.floor(SHORE_X), (int) Math.floor(SHORE_Z), UNDER_CEILING) + 1;
            return new double[]{SHORE_X, feet + 1.62, SHORE_Z, lookAround(t, LOOK_FROM, LOOK_TO, toPortal, LOOK), 15, 0};
        }
        double[][] st = lavaSteps();
        double ticks = (t - LOOK_TO) / 50.0;
        int i = (int) Math.min(st.length - 1, Math.floor(ticks));
        int j = Math.min(st.length - 1, i + 1);
        double f = clamp(ticks - i);
        double x = lerp(f, st[i][0], st[j][0]), feet = lerp(f, st[i][1], st[j][1]), z = lerp(f, st[i][2], st[j][2]);
        double eye = feet + 1.62;
        double yaw = yawTo(x, z, PORTAL_X, PORTAL_Z);
        double toward = -Math.toDegrees(Math.atan2(PORTAL_Y - eye, Math.hypot(PORTAL_X - x, PORTAL_Z - z)));
        double pitch = lerp(ease(1 - (eye - 30) / (37.6 - 30)), 15, Math.max(5, toward));
        return new double[]{x, eye, z, yaw, pitch, st[i][3]};
    }

    static Preview lava() {
        return (dh, m, x, y, w) -> {
            Terrain t0 = lavaLake();
            long t = (long) (PreviewAnims.now() % lavaPeriod());
            double[] p = lavaPose(t);
            boolean under = p[1] < LAVA_SURFACE;
            try (PreviewScene s = new PreviewScene(w)) {
                int h = s.window(m, x, y, COLS, ROWS, PreviewScene.Sky.NETHER);
                loadSprites();
                Fog fog;
                int fogColor;
                if (under) {
                    // LavaVision.afterFog と同じ: 火炎耐性の 0〜3 ブロックを 100÷設定% 倍。0% は普段の霧
                    int v = PracticeConfig.lavaFog;
                    double start = v == 0 ? PLAIN_FOG_START : 0, end = v == 0 ? PLAIN_FOG_END : Math.min(LAVA_FOG_END * 100.0 / v, PLAIN_FOG_END);
                    fog = d -> clamp((d - start) / (end - start));
                    fogColor = LAVA_FOG;
                } else {
                    fog = d -> clamp((d - NETHER_FOG_START) / (NETHER_FOG_END - NETHER_FOG_START));
                    fogColor = NETHER_FOG;
                }
                fillWindow(m, fogColor);
                begin3d();
                Cam cam = new Cam(m, (float) p[3], (float) p[4], p[0], p[1], p[2]);
                Faces f = new Faces(cam, fog, fogColor);
                terrain(f, t0, 128);
                f.draw(false);
                fluidSurface(f, t0, sprite("block/lava_still"), 0xFFFFFF, 128);
                f.draw(true);
                // 足が溶岩に入ったら燃える(火炎耐性があっても炎は出る)
                if (p[5] > 0) {
                    fireOverlay(m, PracticeConfig.fireHeight);
                }
                return h;
            }
        };
    }

    // ------------------------------------------------------------ 炎の高さ

    static Terrain plains;

    static Terrain plains() {
        if (plains == null) {
            plains = new Terrain("plains.txt.gz", -1);
            plains.build('~');
        }
        return plains;
    }

    /** 平原に立つ位置(北を向いて、木を見る) */
    static final double FIELD_X = -523.5, FIELD_Z = -1329.5;
    /** InGameOverlayRendererMixin と同じ: 画面の下から炎の先までの見えている高さ */
    static final double FIRE_VISIBLE = 0.46;
    static final Identifier FIRE_TEXTURE = new Identifier("minecraft", "textures/block/fire_1.png");
    static final int FIRE_FRAMES = 32;
    static final int PLAINS_WATER = 0x3F76E4;

    static Preview fireHeight() {
        return (dh, m, x, y, w) -> {
            Terrain t0 = plains();
            try (PreviewScene s = new PreviewScene(w)) {
                int h = s.window(m, x, y, COLS, ROWS, PreviewScene.Sky.OVERWORLD);
                loadSprites();
                begin3d();
                double eye = t0.ground((int) Math.floor(FIELD_X), (int) Math.floor(FIELD_Z), 120) + 1 + 1.62;
                Cam cam = new Cam(m, 180, 8, FIELD_X, eye, FIELD_Z);
                Faces f = new Faces(cam, NO_FOG, 0);
                terrain(f, t0, 192);
                f.draw(false);
                fluidSurface(f, t0, sprite("block/water_still"), PLAINS_WATER, 192);
                f.draw(true);
                fireOverlay(m, PracticeConfig.fireHeight);
                return h;
            }
        };
    }

    /** InGameOverlayRenderer.renderFireOverlay と同じ炎を、窓の大きさの画面に描く */
    static void fireOverlay(MatrixStack m, int heightPct) {
        if (heightPct <= 0) {
            return;
        }
        double down = (100 - heightPct) / 100.0 * FIRE_VISIBLE;
        // 炎の絵(fire_1)は 32 コマ・1 コマ 1tick の動く絵。設定画面ではゲームが止まってアトラスの絵が動かないことがあるので、
        // 元の絵(16×512)から時刻のコマを切り出して描く
        int frame = (int) ((PreviewAnims.now() / 50L) % FIRE_FRAMES);
        float nu = 0, mu = 1, ov = frame / (float) FIRE_FRAMES, pv = (frame + 1) / (float) FIRE_FRAMES;
        Matrix4f proj = Matrix4f.viewboxMatrix(FOV, W / (float) H, 0.05F, 10F);
        Matrix4f gui = m.peek().getModel();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableTexture();
        RenderSystem.disableCull();
        mc().getTextureManager().bindTexture(FIRE_TEXTURE);
        Tessellator ts = Tessellator.getInstance();
        BufferBuilder bb = ts.getBuffer();
        for (int r = 0; r < 2; r++) {
            MatrixStack ms = new MatrixStack();
            ms.translate(-(r * 2 - 1) * 0.24F, -0.3F - down, 0);
            ms.multiply(Vector3f.POSITIVE_Y.getDegreesQuaternion((r * 2 - 1) * 10.0F));
            Matrix4f mm = ms.peek().getModel();
            // renderFireOverlay と同じ並び(左下に絵の右下 …)
            float[][] pts = {{-0.5F, -0.5F, mu, pv}, {0.5F, -0.5F, nu, pv}, {0.5F, 0.5F, nu, ov}, {-0.5F, 0.5F, mu, ov}};
            bb.begin(GL11.GL_QUADS, VertexFormats.POSITION_COLOR_TEXTURE);
            for (float[] q : pts) {
                Vector4f v = new Vector4f(q[0], q[1], -0.5F, 1);
                v.transform(mm);
                v.transform(proj);
                float sx = W / 2F + v.getX() / v.getW() * W / 2F, sy = H / 2F - v.getY() / v.getW() * H / 2F;
                bb.vertex(gui, sx, sy, 400).color(1.0F, 1.0F, 1.0F, 0.9F).texture(q[2], q[3]).next();
            }
            ts.draw();
        }
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        PreviewScene.flat();
    }
}
