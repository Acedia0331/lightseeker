package dev.acedia.mcsrpractice.gui.ui;

import static dev.acedia.mcsrpractice.gui.ui.WorldPreviews.*;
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

/** 本物の地形の説明アニメで使う地形・一人称の 3D・ブロックの絵・動きの部品。 */
final class WorldScene {
    private WorldScene() {
    }

    static final int COLS = 8, ROWS = 6;
    static final int W = COLS * 16, H = ROWS * 16;
    static final float FOV = 70;

    static MinecraftClient mc() {
        return MinecraftClient.getInstance();
    }

    static Sprite sprite(String path) {
        return mc().getSpriteAtlas(SpriteAtlasTexture.BLOCK_ATLAS_TEX).apply(new Identifier("minecraft", path));
    }

    static double lerp(double p, double a, double b) {
        return a + (b - a) * p;
    }

    // ------------------------------------------------------------ 地形

    static final class Terrain {
        final int x0, y0, z0, sx, sy, sz;
        final byte[] d;
        /** 範囲の外の、この高さ以下は水(海) */
        final int sea;
        /** 見える面: {x, y, z, 向き(0 上・1 下・2 北・3 南・4 西・5 東), 文字} */
        int[] faces;
        /** 流体(水・溶岩)の面: {x, y, z} */
        int[] fluid;

        Terrain(String file, int sea) {
            this.sea = sea;
            int[] h = new int[6];
            byte[] data = new byte[0];
            try (InputStream in = WorldPreviews.class.getResourceAsStream("/assets/mcsrpractice/preview/" + file);
                 BufferedReader r = new BufferedReader(new InputStreamReader(new GZIPInputStream(in), StandardCharsets.US_ASCII))) {
                String[] head = r.readLine().trim().split(" ");
                for (int i = 0; i < 6; i++) {
                    h[i] = Integer.parseInt(head[i]);
                }
                data = new byte[h[3] * h[4] * h[5]];
                int n = 0, c;
                while (n < data.length && (c = r.read()) >= 0) {
                    data[n++] = (byte) c;
                }
            } catch (Exception e) {
                McsrPracticeClient.LOGGER.warn("[lightseeker] preview terrain could not be read: " + file, e);
                h = new int[]{0, 0, 0, 1, 1, 1};
                data = new byte[]{'.'};
            }
            x0 = h[0];
            y0 = h[1];
            z0 = h[2];
            sx = h[3];
            sy = h[4];
            sz = h[5];
            d = data;
        }

        char at(int x, int y, int z) {
            int lx = x - x0, ly = y - y0, lz = z - z0;
            if (ly < 0) {
                return 'S';
            }
            if (ly >= sy || lz < 0 || lz >= sz || lx < 0 || lx >= sx) {
                return y <= sea ? '~' : '.';
            }
            return (char) d[(ly * sz + lz) * sx + lx];
        }

        /** (x, z) の、高さ top 以下で一番上の固いブロックの高さ */
        int ground(int x, int z, int top) {
            for (int y = Math.min(top, y0 + sy - 1); y >= y0; y--) {
                if (solid(at(x, y, z))) {
                    return y;
                }
            }
            return y0 - 1;
        }

        /** 見える面と流体 fl の面を数える(初めて描くときに 1 回だけ) */
        void build(char fl) {
            if (faces != null) {
                return;
            }
            int[][] dirs = {{0, 1, 0}, {0, -1, 0}, {0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}};
            List<int[]> list = new ArrayList<>();
            List<int[]> fls = new ArrayList<>();
            for (int y = y0; y < y0 + sy; y++) {
                for (int z = z0; z < z0 + sz; z++) {
                    for (int x = x0; x < x0 + sx; x++) {
                        char ch = at(x, y, z);
                        if (ch == fl && at(x, y + 1, z) == '.') {
                            fls.add(new int[]{x, y, z});
                        }
                        if (!solid(ch)) {
                            continue;
                        }
                        boolean leaf = leaf(ch);
                        for (int k = 0; k < 6; k++) {
                            int nx = x + dirs[k][0], ny = y + dirs[k][1], nz = z + dirs[k][2];
                            // 切り取った範囲の端の面(断面)は描かない。上は空・下は見えないので数える
                            if (nx < x0 || nx >= x0 + sx || nz < z0 || nz >= z0 + sz || ny < y0) {
                                continue;
                            }
                            if (show(at(nx, ny, nz), leaf)) {
                                list.add(new int[]{x, y, z, k, ch});
                            }
                        }
                    }
                }
            }
            int[] f = new int[list.size() * 5];
            for (int i = 0; i < list.size(); i++) {
                System.arraycopy(list.get(i), 0, f, i * 5, 5);
            }
            int[] g = new int[fls.size() * 3];
            for (int i = 0; i < fls.size(); i++) {
                System.arraycopy(fls.get(i), 0, g, i * 3, 3);
            }
            fluid = g;
            faces = f;
        }
    }

    static boolean solid(char c) {
        return c != '.' && c != '~' && c != '*';
    }

    static boolean leaf(char c) {
        return c == 'f' || c == 'e' || c == 'F';
    }

    /** 隣が next のとき、この面を描くか(葉は隣の面を隠さない。葉どうしの間は描かない) */
    static boolean show(char next, boolean leaf) {
        if (leaf) {
            return !solid(next);
        }
        return !solid(next) || leaf(next);
    }

    // ------------------------------------------------------------ 一人称の 3D

    /** 目の位置と向き。ワールドの座標を、窓(W×H)の中の位置にする */
    static final class Cam {
        final Matrix4f pv;
        final Matrix4f gui;
        final double ex, ey, ez;
        /** 見ている向き */
        final double fx, fy, fz;

        /** 画面の大きさ(GUI px)と、窓の左上が画面のどこか(切り抜くとき) */
        final float sw, sh, ox, oy;

        Cam(MatrixStack m, float yaw, float pitch, double ex, double ey, double ez) {
            this(m, yaw, pitch, ex, ey, ez, W, H, 0, 0);
        }

        Cam(MatrixStack m, float yaw, float pitch, double ex, double ey, double ez, float sw, float sh, float ox, float oy) {
            this.sw = sw;
            this.sh = sh;
            this.ox = ox;
            this.oy = oy;
            gui = m.peek().getModel();
            pv = Matrix4f.viewboxMatrix(FOV, sw / sh, 0.05F, 256F);
            pv.multiply(new Matrix4f(Vector3f.POSITIVE_X.getDegreesQuaternion(pitch)));
            pv.multiply(new Matrix4f(Vector3f.POSITIVE_Y.getDegreesQuaternion(yaw + 180)));
            this.ex = ex;
            this.ey = ey;
            this.ez = ez;
            double y = Math.toRadians(yaw), p = Math.toRadians(pitch);
            fx = -Math.sin(y) * Math.cos(p);
            fy = -Math.sin(p);
            fz = Math.cos(y) * Math.cos(p);
        }

        /** {画面 x, 画面 y, 奥行き, w}。w が小さいとカメラの後ろ */
        float[] project(double x, double y, double z) {
            Vector4f v = new Vector4f((float) (x - ex), (float) (y - ey), (float) (z - ez), 1);
            v.transform(pv);
            float ww = v.getW();
            return new float[]{sw / 2F + v.getX() / ww * sw / 2F - ox, sh / 2F - v.getY() / ww * sh / 2F - oy, 300 - 100 * v.getZ() / ww, ww};
        }

        double dist(double x, double y, double z) {
            double dx = x - ex, dy = y - ey, dz = z - ez;
            return Math.sqrt(dx * dx + dy * dy + dz * dz);
        }

        /** 点 (x, y, z) が、目の前(視野の外を少し含む)で max より近いか */
        boolean ahead(double x, double y, double z, double max) {
            double dx = x - ex, dy = y - ey, dz = z - ez;
            double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (d > max) {
                return false;
            }
            return d < 3 || (dx * fx + dy * fy + dz * fz) / d > 0.3;
        }
    }

    /** 目からの距離 → 霧の濃さ(0〜1) */
    interface Fog {
        double at(double d);
    }

    static final Fog NO_FOG = d -> 0;

    /** 描く面を集めて、絵 → 霧の 2 回で描く */
    static final class Faces {
        final Cam cam;
        final Fog fog;
        final int fogColor;
        final List<float[]> quads = new ArrayList<>();

        Faces(Cam cam, Fog fog, int fogColor) {
            this.cam = cam;
            this.fog = fog;
            this.fogColor = fogColor;
        }

        /** 原点 o から u・v 方向の 1×1 の面。tint は色、shade は明るさ(0〜255)。近い面ほど細かく分ける(遠近の絵のゆがみを減らす) */
        void face(Sprite s, int tint, int shade, double ox, double oy, double oz,
                  double ux, double uy, double uz, double vx, double vy, double vz) {
            double d = cam.dist(ox + (ux + vx) / 2, oy + (uy + vy) / 2, oz + (uz + vz) / 2);
            int n = d < 6 ? 4 : d < 16 ? 2 : 1;
            int r = shade * ((tint >> 16) & 255) / 255, g = shade * ((tint >> 8) & 255) / 255, b = shade * (tint & 255) / 255;
            for (int i = 0; i < n; i++) {
                for (int j = 0; j < n; j++) {
                    float a0 = i / (float) n, a1 = (i + 1) / (float) n, b0 = j / (float) n, b1 = (j + 1) / (float) n;
                    float[][] c = {{a0, b0}, {a0, b1}, {a1, b1}, {a1, b0}};
                    float[] q = new float[4 * 6 + 3];
                    boolean behind = false;
                    for (int k = 0; k < 4; k++) {
                        double px = ox + ux * c[k][0] + vx * c[k][1], py = oy + uy * c[k][0] + vy * c[k][1], pz = oz + uz * c[k][0] + vz * c[k][1];
                        float[] p = cam.project(px, py, pz);
                        if (p[3] < 0.06F) {
                            behind = true;
                            break;
                        }
                        q[k * 6] = p[0];
                        q[k * 6 + 1] = p[1];
                        q[k * 6 + 2] = p[2];
                        q[k * 6 + 3] = s.getFrameU(16 * c[k][0]);
                        q[k * 6 + 4] = s.getFrameV(16 * c[k][1]);
                        q[k * 6 + 5] = (float) fog.at(cam.dist(px, py, pz));
                    }
                    if (behind) {
                        continue;
                    }
                    q[24] = r;
                    q[25] = g;
                    q[26] = b;
                    quads.add(q);
                }
            }
        }

        void draw(boolean translucent) {
            Tessellator ts = Tessellator.getInstance();
            BufferBuilder bb = ts.getBuffer();
            Matrix4f gui = cam.gui;
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(!translucent);
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.enableAlphaTest();
            RenderSystem.defaultAlphaFunc();
            RenderSystem.disableCull();
            RenderSystem.enableTexture();
            mc().getTextureManager().bindTexture(SpriteAtlasTexture.BLOCK_ATLAS_TEX);
            bb.begin(GL11.GL_QUADS, VertexFormats.POSITION_COLOR_TEXTURE);
            for (float[] q : quads) {
                for (int k = 0; k < 4; k++) {
                    bb.vertex(gui, q[k * 6], q[k * 6 + 1], q[k * 6 + 2]).color((int) q[24], (int) q[25], (int) q[26], 255)
                            .texture(q[k * 6 + 3], q[k * 6 + 4]).next();
                }
            }
            ts.draw();
            // 霧: 同じ面に霧の色を霧の濃さだけ重ねる(絵 × (1 - 霧) + 霧の色 × 霧 = バニラの霧と同じ混ぜ方)
            RenderSystem.disableTexture();
            RenderSystem.disableAlphaTest();
            RenderSystem.depthMask(false);
            int fr = (fogColor >> 16) & 255, fg = (fogColor >> 8) & 255, fb = fogColor & 255;
            bb.begin(GL11.GL_QUADS, VertexFormats.POSITION_COLOR);
            for (float[] q : quads) {
                for (int k = 0; k < 4; k++) {
                    bb.vertex(gui, q[k * 6], q[k * 6 + 1], q[k * 6 + 2]).color(fr, fg, fb, (int) (clamp(q[k * 6 + 5]) * 255)).next();
                }
            }
            ts.draw();
            RenderSystem.enableTexture();
            RenderSystem.enableAlphaTest();
            RenderSystem.depthMask(true);
            RenderSystem.enableCull();
            quads.clear();
        }
    }

    /** 3D を描く前(奥行きを消す) */
    static void begin3d() {
        RenderSystem.depthMask(true);
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, MinecraftClient.IS_SYSTEM_MAC);
        DiffuseLighting.disable();
    }

    /** 窓の全体を 1 色で塗る(霧の色・空の代わり) */
    static void fillWindow(MatrixStack m, int rgb) {
        PreviewScene.flat();
        DrawableHelper.fill(m, 0, 0, W, H, 0xFF000000 | rgb);
    }

    // ------------------------------------------------------------ ブロックの絵

    static final int GRASS = 0x91BD59, FOLIAGE = 0x77AB2F, BIRCH = 0x80A755, SPRUCE = 0x619961;

    /** 文字 → {横の絵, 上の絵, 色(上), 色(横)} */
    static Object[] look(char c) {
        switch (c) {
            case 'g': return new Object[]{"block/grass_block_side", "block/grass_block_top", GRASS, 0xFFFFFF};
            case 'd': return new Object[]{"block/dirt", "block/dirt", 0xFFFFFF, 0xFFFFFF};
            case 's': return new Object[]{"block/sand", "block/sand", 0xFFFFFF, 0xFFFFFF};
            case 'v': return new Object[]{"block/gravel", "block/gravel", 0xFFFFFF, 0xFFFFFF};
            case 'a': return new Object[]{"block/andesite", "block/andesite", 0xFFFFFF, 0xFFFFFF};
            case 'i': return new Object[]{"block/diorite", "block/diorite", 0xFFFFFF, 0xFFFFFF};
            case 'r': return new Object[]{"block/granite", "block/granite", 0xFFFFFF, 0xFFFFFF};
            case 'c': return new Object[]{"block/clay", "block/clay", 0xFFFFFF, 0xFFFFFF};
            case 'n': return new Object[]{"block/sandstone", "block/sandstone_top", 0xFFFFFF, 0xFFFFFF};
            case 'C': return new Object[]{"block/coal_ore", "block/coal_ore", 0xFFFFFF, 0xFFFFFF};
            case 'I': return new Object[]{"block/iron_ore", "block/iron_ore", 0xFFFFFF, 0xFFFFFF};
            case 'o': return new Object[]{"block/oak_log", "block/oak_log_top", 0xFFFFFF, 0xFFFFFF};
            case 'b': return new Object[]{"block/birch_log", "block/birch_log_top", 0xFFFFFF, 0xFFFFFF};
            case 'l': return new Object[]{"block/spruce_log", "block/spruce_log_top", 0xFFFFFF, 0xFFFFFF};
            case 'L': return new Object[]{"block/dark_oak_log", "block/dark_oak_log_top", 0xFFFFFF, 0xFFFFFF};
            case 'J': return new Object[]{"block/jungle_log", "block/jungle_log_top", 0xFFFFFF, 0xFFFFFF};
            case 'f': return new Object[]{"block/oak_leaves", "block/oak_leaves", FOLIAGE, FOLIAGE};
            case 'e': return new Object[]{"block/birch_leaves", "block/birch_leaves", BIRCH, BIRCH};
            case 'F': return new Object[]{"block/spruce_leaves", "block/spruce_leaves", SPRUCE, SPRUCE};
            case 'p': return new Object[]{"block/oak_planks", "block/oak_planks", 0xFFFFFF, 0xFFFFFF};
            case 'q': return new Object[]{"block/spruce_planks", "block/spruce_planks", 0xFFFFFF, 0xFFFFFF};
            case 'k': return new Object[]{"block/dark_oak_planks", "block/dark_oak_planks", 0xFFFFFF, 0xFFFFFF};
            case 'j': return new Object[]{"block/jungle_planks", "block/jungle_planks", 0xFFFFFF, 0xFFFFFF};
            case 'B': return new Object[]{"block/birch_planks", "block/birch_planks", 0xFFFFFF, 0xFFFFFF};
            case 'm': return new Object[]{"block/magma", "block/magma", 0xFFFFFF, 0xFFFFFF};
            case 'O': return new Object[]{"block/obsidian", "block/obsidian", 0xFFFFFF, 0xFFFFFF};
            case 'Z': return new Object[]{"block/ice", "block/ice", 0xFFFFFF, 0xFFFFFF};
            case 'z': return new Object[]{"block/snow", "block/snow", 0xFFFFFF, 0xFFFFFF};
            case 'N': return new Object[]{"block/netherrack", "block/netherrack", 0xFFFFFF, 0xFFFFFF};
            case 'Q': return new Object[]{"block/nether_quartz_ore", "block/nether_quartz_ore", 0xFFFFFF, 0xFFFFFF};
            case 'K': return new Object[]{"block/blackstone", "block/blackstone_top", 0xFFFFFF, 0xFFFFFF};
            case 'G': return new Object[]{"block/nether_gold_ore", "block/nether_gold_ore", 0xFFFFFF, 0xFFFFFF};
            case 'A': return new Object[]{"block/ancient_debris_side", "block/ancient_debris_top", 0xFFFFFF, 0xFFFFFF};
            case 'R': return new Object[]{"block/polished_blackstone_bricks", "block/polished_blackstone_bricks", 0xFFFFFF, 0xFFFFFF};
            case 'Y': return new Object[]{"block/gold_block", "block/gold_block", 0xFFFFFF, 0xFFFFFF};
            case 'X': return new Object[]{"block/crying_obsidian", "block/crying_obsidian", 0xFFFFFF, 0xFFFFFF};
            case 'W': return new Object[]{"block/glowstone", "block/glowstone", 0xFFFFFF, 0xFFFFFF};
            case 'E': return new Object[]{"block/end_stone", "block/end_stone", 0xFFFFFF, 0xFFFFFF};
            case 'D': return new Object[]{"block/bedrock", "block/bedrock", 0xFFFFFF, 0xFFFFFF};
            default: return new Object[]{"block/stone", "block/stone", 0xFFFFFF, 0xFFFFFF};
        }
    }

    static final String CHARS = "gdsvairncCIoblLJfeFpqkjBmOZzNQKGARYXWEDS";
    static final Sprite[] SIDE = new Sprite[128], TOP = new Sprite[128];
    static final int[] TOP_TINT = new int[128], SIDE_TINT = new int[128];
    static Sprite overlay;

    /** 描くたびに、文字ごとの絵を引き直す(リソースパックを変えるとアトラスが作り直される) */
    static void loadSprites() {
        for (char ch : CHARS.toCharArray()) {
            Object[] lk = look(ch);
            SIDE[ch] = sprite((String) lk[0]);
            TOP[ch] = sprite((String) lk[1]);
            TOP_TINT[ch] = (Integer) lk[2];
            SIDE_TINT[ch] = (Integer) lk[3];
        }
        overlay = sprite("block/grass_block_side_overlay");
    }

    /** 数えておいた面のうち、目の前の面を集める */
    static void terrain(Faces f, Terrain t, double max) {
        Cam c = f.cam;
        int[] fs = t.faces;
        for (int i = 0; i < fs.length; i += 5) {
            int x = fs[i], y = fs[i + 1], z = fs[i + 2], k = fs[i + 3];
            char ch = (char) fs[i + 4];
            // 裏側(面の向こうに目がある)は描かない
            boolean front;
            switch (k) {
                case 0: front = c.ey > y + 1; break;
                case 1: front = c.ey < y; break;
                case 2: front = c.ez < z; break;
                case 3: front = c.ez > z + 1; break;
                case 4: front = c.ex < x; break;
                default: front = c.ex > x + 1; break;
            }
            if (!front || !c.ahead(x + 0.5, y + 0.5, z + 0.5, max)) {
                continue;
            }
            Sprite side = SIDE[ch], top = TOP[ch];
            if (side == null) {
                side = top = SIDE['S'];
            }
            int topTint = TOP_TINT[ch], sideTint = SIDE_TINT[ch];
            switch (k) {
                case 0: f.face(top, topTint, 255, x, y + 1, z, 1, 0, 0, 0, 0, 1); break;
                case 1: f.face(side, sideTint, 127, x, y, z, 1, 0, 0, 0, 0, 1); break;
                case 2: side(f, ch, side, sideTint, 204, x, y + 1, z, 1, 0, 0); break;
                case 3: side(f, ch, side, sideTint, 204, x + 1, y + 1, z + 1, -1, 0, 0); break;
                case 4: side(f, ch, side, sideTint, 153, x, y + 1, z + 1, 0, 0, -1); break;
                default: side(f, ch, side, sideTint, 153, x + 1, y + 1, z, 0, 0, 1); break;
            }
        }
    }

    static void side(Faces f, char ch, Sprite s, int tint, int shade, double ox, double oy, double oz, double ux, double uy, double uz) {
        f.face(s, tint, shade, ox, oy, oz, ux, uy, uz, 0, -1, 0);
        if (ch == 'g') {
            f.face(overlay, GRASS, shade, ox, oy, oz, ux, uy, uz, 0, -1, 0);
        }
    }

    /** 流体(水・溶岩)の表面(上が空気の流体の y + 8/9。下からも見える) */
    static void fluidSurface(Faces f, Terrain t, Sprite s, int tint, double max) {
        Cam c = f.cam;
        int[] fl = t.fluid;
        for (int i = 0; i < fl.length; i += 3) {
            int x = fl[i], y = fl[i + 1], z = fl[i + 2];
            if (c.ahead(x + 0.5, y + 8 / 9.0, z + 0.5, max)) {
                f.face(s, tint, 255, x, y + 8 / 9.0, z, 1, 0, 0, 0, 0, 1);
            }
        }
    }

    // ------------------------------------------------------------ 動き

    /** 見回す(左 → 右 → 正面)。なめらかに動き出して、なめらかに止まる */
    static double lookAround(long t, long from, long to, double center, double angle) {
        double u = ease((t - from) / (double) (to - from));
        return center - angle * Math.sin(u * Math.PI * 2);
    }
}
