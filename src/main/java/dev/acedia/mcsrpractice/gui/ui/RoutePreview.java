package dev.acedia.mcsrpractice.gui.ui;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.acedia.mcsrpractice.config.PracticeConfig;
import dev.acedia.mcsrpractice.gui.ui.UiModel.Preview;
import dev.acedia.mcsrpractice.record.RouteRenderer;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawableHelper;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.texture.AbstractTexture;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.texture.SpriteAtlasTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.util.math.Vector3f;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Matrix4f;
import org.lwjgl.opengl.GL11;

/**
 * 移動ルートの表示の見本。
 *
 * <pre>
 * 要塞を真上から見た地形(シード 20261102 のワールドの要塞 strongholdbig の高さ 35 の階を切り取ったもの。SeedScenes の route_stronghold)の上を、
 * プレイヤー(地図のプレイヤーの印)が走る。北の通路から南へ入り、右の部屋を斜めに抜けて、ボタンを押して鉄の扉を開け(扉は 1 秒で閉まる)、
 * 左の部屋へ入る。真ん中の囲いの上をエンダーパールで西へ越え、左の部屋の下の出口へ向かって止まる。
 * 線はゲームのルートと同じ白(透明度 150)で、通った所にだけ伸びる。
 * - エンダーパールの移動: ON ならパールで飛んだ区間も線でつなぐ(着地したところで出る)。OFF ならそこは途切れる
 * - 表示するとき: 常に = 走っている間から線が出る。スペクテイターのとき = 止まってからスペクテイターになり(印が半透明)、そこで線が出る
 * 設定を変えたら最初から再生する。窓は 8 × 6 マス(128 × 96)。座標はブロック単位(窓の左上が WX0, WZ0)
 * </pre>
 */
final class RoutePreview {
    private RoutePreview() {
    }

    /** 窓の左上と大きさ(ブロック。要塞の切り取りの X0/Z0 からの相対。export の窓と同じ) */
    private static final double WX0 = 20 + 2 / 3.0, WZ0 = 10, WW = 26 + 2 / 3.0;
    private static final float PX = (float) (128 / WW);

    /** 走る速さ(ブロック/ミリ秒。ダッシュ 5.612 ブロック/秒) */
    private static final double SPEED = 5.612 / 1000;

    private static final double[][] A = {{39.5, 9.4}, {39.5, 17.2}, {35.6, 21.6}};
    private static final double[][] B = {{35.6, 21.6}, {35.0, 21.5}, {31.5, 21.5}};
    private static final double[][] C = {{24.5, 21.5}, {25.6, 24.4}, {28.6, 25.8}, {29.3, 28.6}};
    /** 鉄の扉(33, 21。西向き・蝶番は右)とボタン(34, 22) */
    private static final int DOOR_X = 33, DOOR_Z = 21;

    private static final long A_END = dur(A);
    private static final long PRESS = A_END + 150, OPEN = PRESS + 50, CLOSE = OPEN + 1000;
    private static final long B_START = OPEN + 150, B_END = B_START + dur(B);
    private static final long THROW = B_END + 200, LAND = THROW + 450;
    private static final long C_START = LAND + 150, C_END = C_START + dur(C);
    private static final long SPECTATE = C_END + 200;
    private static final long LOOP_ALWAYS = C_END + 1000, LOOP_SPECTATOR = SPECTATE + 1500;

    private static final int LINE = 0x96E6E6E6;
    private static final Identifier ICONS = new Identifier("minecraft", "textures/map/map_icons.png");
    private static final Identifier PEARL = new Identifier("minecraft", "item/ender_pearl");
    private static final Identifier IRON_DOOR = new Identifier("minecraft", "block/iron_door_top");

    private static String shownFor;
    private static long start;

    static Preview preview() {
        return (dh, m, x, y, w) -> {
            String sig = PracticeConfig.routePearl + "/" + PracticeConfig.routeWhen;
            if (!sig.equals(shownFor)) {
                shownFor = sig;
                start = PreviewAnims.now();
            }
            boolean spectatorOnly = PracticeConfig.routeWhen == RouteRenderer.When.SPECTATOR;
            long loop = spectatorOnly ? LOOP_SPECTATOR : LOOP_ALWAYS;
            long t = Math.floorMod(PreviewAnims.now() - start, loop);
            MinecraftClient mc = MinecraftClient.getInstance();
            try (PreviewScene s = new PreviewScene(w)) {
                int h = s.window(m, x, y, 8, 6, PreviewScene.Sky.END);
                Identifier tex = SeedScenes.texture("route_stronghold");
                if (tex != null) {
                    mc.getTextureManager().bindTexture(tex);
                    AbstractTexture at = mc.getTextureManager().getTexture(tex);
                    if (at != null) {
                        at.setFilter(true, false);
                    }
                    RenderSystem.color4f(1, 1, 1, 1);
                    DrawableHelper.drawTexture(m, 0, 0, 128, 96, 0, 0, 512, 384, 512, 384);
                } else {
                    DrawableHelper.fill(m, 0, 0, 128, 96, 0xFF15171A);
                }
                PreviewScene.flat();
                door(m, t >= OPEN && t < CLOSE);

                // 線
                boolean spectating = spectatorOnly && t >= SPECTATE;
                float lineAlpha = !spectatorOnly ? 1 : (float) PreviewScene.span(t, SPECTATE, SPECTATE + 300);
                if (lineAlpha > 0) {
                    long upTo = spectatorOnly ? C_END : t;
                    trail(m, A, 0, upTo, lineAlpha);
                    trail(m, B, B_START, upTo, lineAlpha);
                    if (PracticeConfig.routePearl && upTo >= LAND) {
                        line(m, B[B.length - 1][0], B[B.length - 1][1], C[0][0], C[0][1], alpha(LINE, lineAlpha));
                    }
                    trail(m, C, C_START, upTo, lineAlpha);
                }

                // パール
                if (t >= THROW && t < LAND) {
                    double p = (t - THROW) / (double) (LAND - THROW);
                    double px = lerp(B[B.length - 1][0] - 0.3, C[0][0], p), pz = lerp(B[B.length - 1][1], C[0][1], p);
                    float lift = (float) Math.sin(p * Math.PI);
                    float size = 4 + lift * 2;
                    DrawableHelper.fill(m, (int) (sx(px) - 1), (int) (sy(pz) - 0.5F), (int) (sx(px) + 2), (int) (sy(pz) + 1.5F), 0x60000000);
                    OmniScene.sprite(m, PEARL, sx(px) - size / 2, sy(pz) - size / 2 - lift * 3, size, size, 0xFFFFFF, 1);
                }
                if (t >= LAND && t < LAND + 350) {
                    portal(m, sx(C[0][0]), sy(C[0][1]), (t - LAND) / 350.0);
                }

                // プレイヤー
                double[] pos = position(t);
                double[] dir = facing(t);
                marker(m, sx(pos[0]), sy(pos[1]), Math.atan2(dir[0], -dir[1]), spectating ? 0.5F : 1);
                return h;
            }
        };
    }

    // ------------------------------------------------------------ 動き

    private static long dur(double[][] path) {
        return Math.round(length(path) / SPEED);
    }

    private static double length(double[][] path) {
        double l = 0;
        for (int i = 1; i < path.length; i++) {
            l += Math.hypot(path[i][0] - path[i - 1][0], path[i][1] - path[i - 1][1]);
        }
        return l;
    }

    /** 道を d ブロック進んだ所 */
    private static double[] along(double[][] path, double d) {
        for (int i = 1; i < path.length; i++) {
            double seg = Math.hypot(path[i][0] - path[i - 1][0], path[i][1] - path[i - 1][1]);
            if (d <= seg || i == path.length - 1) {
                double f = seg <= 0 ? 0 : Math.max(0, Math.min(1, d / seg));
                return new double[]{lerp(path[i - 1][0], path[i][0], f), lerp(path[i - 1][1], path[i][1], f)};
            }
            d -= seg;
        }
        return path[path.length - 1].clone();
    }

    private static double[] position(long t) {
        if (t < A_END) {
            return along(A, t * SPEED);
        }
        if (t < B_START) {
            return A[A.length - 1].clone();
        }
        if (t < LAND) {
            return along(B, (t - B_START) * SPEED);
        }
        if (t < C_START) {
            return C[0].clone();
        }
        return along(C, (t - C_START) * SPEED);
    }

    /** 向き(進む向きを前後 0.35 ブロックで均したもの。止まっている間は、次にすることの向き) */
    private static double[] facing(long t) {
        if (t < A_END) {
            return dirAt(A, t * SPEED);
        }
        if (t < B_START) {
            // ボタンの方を向いてから、扉の方へ向き直る
            double[] button = {34.1, 22.5};
            double[] here = A[A.length - 1];
            double[] to = t < PRESS + 80 ? sub(button, here) : sub(B[B.length - 1], here);
            double[] from = dirAt(A, length(A));
            double f = PreviewScene.ease(t < PRESS + 80 ? (t - A_END) / 120.0 : (t - PRESS - 80) / 120.0);
            if (t >= PRESS + 80) {
                from = sub(button, here);
            }
            return mixDir(from, to, f);
        }
        if (t < LAND) {
            return dirAt(B, Math.min(length(B), (t - B_START) * SPEED));
        }
        if (t < C_START) {
            return mixDir(new double[]{-1, 0}, dirAt(C, 0), PreviewScene.ease((t - LAND) / 150.0));
        }
        return dirAt(C, Math.min(length(C), (t - C_START) * SPEED));
    }

    private static double[] dirAt(double[][] path, double d) {
        double[] a = along(path, Math.max(0, d - 0.35)), b = along(path, Math.min(length(path), d + 0.35));
        double[] v = sub(b, a);
        if (Math.hypot(v[0], v[1]) < 1e-6) {
            v = sub(path[path.length - 1], path[path.length - 2]);
        }
        return v;
    }

    private static double[] mixDir(double[] a, double[] b, double f) {
        double aa = Math.atan2(a[0], -a[1]), bb = Math.atan2(b[0], -b[1]);
        double d = Math.atan2(Math.sin(bb - aa), Math.cos(bb - aa));
        double r = aa + d * f;
        return new double[]{Math.sin(r), -Math.cos(r)};
    }

    private static double[] sub(double[] a, double[] b) {
        return new double[]{a[0] - b[0], a[1] - b[1]};
    }

    private static double lerp(double a, double b, double f) {
        return a + (b - a) * f;
    }

    // ------------------------------------------------------------ 描く

    private static float sx(double bx) {
        return (float) ((bx - WX0) * PX);
    }

    private static float sy(double bz) {
        return (float) ((bz - WZ0) * PX);
    }

    private static int alpha(int argb, float a) {
        return (Math.round(((argb >>> 24) & 255) * a) << 24) | (argb & 0xFFFFFF);
    }

    /** 道のうち、時刻 upTo までに通った所の線 */
    private static void trail(MatrixStack m, double[][] path, long from, long upTo, float a) {
        if (upTo <= from) {
            return;
        }
        double d = (upTo - from) * SPEED;
        double done = 0;
        for (int i = 1; i < path.length && done < d; i++) {
            double seg = Math.hypot(path[i][0] - path[i - 1][0], path[i][1] - path[i - 1][1]);
            double f = Math.min(1, (d - done) / seg);
            line(m, path[i - 1][0], path[i - 1][1], lerp(path[i - 1][0], path[i][0], f), lerp(path[i - 1][1], path[i][1], f), alpha(LINE, a));
            done += seg;
        }
    }

    /** 線(幅 1px。ブロック座標) */
    private static void line(MatrixStack m, double x0, double z0, double x1, double z1, int argb) {
        float ax = sx(x0), ay = sy(z0), bx = sx(x1), by = sy(z1);
        float dx = bx - ax, dy = by - ay;
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        if (len < 1e-4) {
            return;
        }
        float nx = -dy / len * 0.5F, ny = dx / len * 0.5F;
        Matrix4f mat = m.peek().getModel();
        PreviewScene.flat();
        RenderSystem.disableTexture();
        BufferBuilder b = Tessellator.getInstance().getBuffer();
        b.begin(GL11.GL_QUADS, VertexFormats.POSITION_COLOR);
        int a = (argb >>> 24) & 255, r = (argb >> 16) & 255, g = (argb >> 8) & 255, bl = argb & 255;
        b.vertex(mat, ax + nx, ay + ny, 0).color(r, g, bl, a).next();
        b.vertex(mat, bx + nx, by + ny, 0).color(r, g, bl, a).next();
        b.vertex(mat, bx - nx, by - ny, 0).color(r, g, bl, a).next();
        b.vertex(mat, ax - nx, ay - ny, 0).color(r, g, bl, a).next();
        b.end();
        BufferRenderer.draw(b);
        RenderSystem.enableTexture();
    }

    /** 鉄の扉(閉じている = ブロックの東の端、開いている = 北の端。厚さ 3/16) */
    private static void door(MatrixStack m, boolean open) {
        Sprite sp = MinecraftClient.getInstance().getSpriteAtlas(SpriteAtlasTexture.BLOCK_ATLAS_TEX).apply(IRON_DOOR);
        double t = 3 / 16.0;
        if (open) {
            OmniScene.quad(m, SpriteAtlasTexture.BLOCK_ATLAS_TEX, sp, sx(DOOR_X), sy(DOOR_Z), sx(DOOR_X + 1), sy(DOOR_Z + t), 0, 0, 1, 3 / 16F);
        } else {
            OmniScene.quad(m, SpriteAtlasTexture.BLOCK_ATLAS_TEX, sp, sx(DOOR_X + 1 - t), sy(DOOR_Z), sx(DOOR_X + 1), sy(DOOR_Z + 1), 0, 0, 3 / 16F, 1);
        }
    }

    /** パールの着地の粒(紫。外へ広がって消える) */
    private static void portal(MatrixStack m, float cx, float cy, double p) {
        for (int i = 0; i < 8; i++) {
            double ang = i * 2.39996 + 0.7;
            double r = 1.5 + p * 5;
            float size = (float) (2.2 * (1 - p));
            if (size <= 0.2) {
                continue;
            }
            int tint = i % 2 == 0 ? 0xCC66FF : 0x9A4DE0;
            OmniScene.particleAt(m, "generic_" + (i % 4 + 2), (float) (cx + Math.cos(ang) * r), (float) (cy + Math.sin(ang) * r * 0.9), size, tint);
        }
    }

    /** 地図のプレイヤーの印(map_icons の白い印。上が前)。yaw はラジアン(北が 0、時計回り) */
    private static void marker(MatrixStack m, float cx, float cy, double yaw, float alpha) {
        PreviewScene.flat();
        MinecraftClient.getInstance().getTextureManager().bindTexture(ICONS);
        RenderSystem.color4f(1, 1, 1, alpha);
        m.push();
        m.translate(cx, cy, 0);
        m.multiply(Vector3f.POSITIVE_Z.getRadialQuaternion((float) yaw));
        float s = 4F;
        DrawableHelper.drawTexture(m, Math.round(-s), Math.round(-s), Math.round(s * 2), Math.round(s * 2), 0, 0, 8, 8, 128, 128);
        m.pop();
        RenderSystem.color4f(1, 1, 1, 1);
    }
}
