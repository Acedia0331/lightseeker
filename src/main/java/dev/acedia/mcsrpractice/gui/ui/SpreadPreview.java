package dev.acedia.mcsrpractice.gui.ui;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.acedia.mcsrpractice.gui.ui.SpawnerPreviews.View;
import dev.acedia.mcsrpractice.gui.ui.UiModel.Preview;
import dev.acedia.mcsrpractice.projectile.TrajectoryRenderer;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.DiffuseLighting;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.texture.SpriteAtlasTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/**
 * 着弾範囲の円の見本(3D)。40 ブロック先の崖の壁を弓で撃つ所を、壁の近くの斜め前から見る。
 * 弓を引いていく間、予測の線と着弾範囲の円が出て(引き具合で矢の速さが変わるので、円は手前の地面から壁へ上がっていく)、
 * 引き切ったら 1 秒ほど構えたまま円を見せてから放ち、矢が円の中に刺さる。これを 4 回。
 * 矢の飛び方・ぶれ・円の求め方はゲームと同じ: 速さ 3.0 × 引き具合、重力 0.05、空気 0.99、
 * ぶれは向きに 正規乱数 × 0.0075(ProjectileEntity.setVelocity)。円は TrajectoryPredictor と同じ固定の 32 組のぶれで
 * 着弾点を出し、当たった面ごとに、平均を中心・95% が入る距離を半径にする(SpreadRegions)。
 * 刺さった矢は当たった所から 0.05 戻った所に、ArrowEntityRenderer と同じ形(十字の板 + 後ろの羽)で描き、刺さった直後は震える。
 */
final class SpreadPreview {
    private SpreadPreview() {
    }

    private static final int COLS = 8, ROWS = 6;
    private static final int W = COLS * 16, H = ROWS * 16;

    private static final Identifier ARROW_TEX = new Identifier("minecraft", "textures/entity/projectiles/arrow.png");
    private static final Identifier STONE = new Identifier("minecraft", "block/stone");
    private static final Identifier GRASS_TOP = new Identifier("minecraft", "block/grass_block_top");
    private static final Identifier GRASS_SIDE = new Identifier("minecraft", "block/grass_block_side");
    private static final Identifier GRASS_OVERLAY = new Identifier("minecraft", "block/grass_block_side_overlay");
    /** 平原の草の色 */
    private static final int GRASS = 0x91BD59;

    /** 崖の壁(北向きの面)は z = 0、上は y = 6。手前の地面は y = 0 */
    private static final int TOP = 6;
    /** 撃つ人の足元と、狙う所(壁の高さ 3) */
    private static final double SX = -6, SZ = -40, EYE = 1.62, AIM_Y = 3;
    /** 見る位置と、見る先 */
    private static final float[] CAM = {2.6F, 3.6F, -3.8F}, LOOK = {0.2F, 2.9F, 0F};
    private static final float FOV = 50;

    /** TrajectoryPredictor.spreadNoise と同じ 32 組 */
    private static final double[][] NOISE = new double[32][];
    /** 撃つ 4 本のぶれ */
    private static final double[][] SHOTS = {
            {-0.7, 0.5, 0.3}, {0.9, -0.4, -0.5}, {0.2, 1.1, 0.4}, {-1.0, -0.9, 0.1}};
    /** 撃つ向き(full で壁の高さ 3 に当たる) */
    private static final float YAW, PITCH;

    static {
        Random r = new Random(0x5EED5EEDL);
        for (int i = 0; i < NOISE.length; i++) {
            NOISE[i] = new double[]{r.nextGaussian(), r.nextGaussian(), r.nextGaussian()};
        }
        YAW = (float) Math.toDegrees(Math.atan2(-(0 - SX), 0 - SZ));
        float lo = -20, hi = 20;
        for (int i = 0; i < 40; i++) {
            float mid = (lo + hi) / 2;
            Shot s = fly(YAW, mid, 3, null);
            // pitch が大きい(下向き)ほど低く当たる
            if (s.face == 1 && s.hit[1] > AIM_Y || s.face == 2) {
                lo = mid;
            } else {
                hi = mid;
            }
        }
        PITCH = (lo + hi) / 2;
    }

    /** 1 本の矢の飛び方。points は各 tick の位置(最後は刺さった位置)、face は 0 地面・1 壁・2 崖の上・-1 当たらない */
    private static final class Shot {
        final List<double[]> points = new ArrayList<>();
        double[] hit;
        int face = -1;
    }

    private static Shot fly(float yaw, float pitch, double speed, double[] g) {
        double rad = Math.PI / 180;
        double vx = -Math.sin(yaw * rad) * Math.cos(pitch * rad), vy = -Math.sin(pitch * rad), vz = Math.cos(yaw * rad) * Math.cos(pitch * rad);
        double len = Math.sqrt(vx * vx + vy * vy + vz * vz);
        vx /= len;
        vy /= len;
        vz /= len;
        if (g != null) {
            vx += g[0] * 0.0075;
            vy += g[1] * 0.0075;
            vz += g[2] * 0.0075;
        }
        vx *= speed;
        vy *= speed;
        vz *= speed;
        double x = SX, y = EYE - 0.1, z = SZ;
        Shot s = new Shot();
        s.points.add(new double[]{x, y, z});
        for (int i = 0; i < 200; i++) {
            double best = 2;
            int face = -1;
            // 地面の上(y = 0、z < 0)
            if (vy < 0 && y >= 0 && y + vy < 0) {
                double k = -y / vy;
                if (z + vz * k < 0) {
                    best = k;
                    face = 0;
                }
            }
            // 壁(z = 0、0 <= y < 6)
            if (vz > 0 && z < 0 && z + vz >= 0) {
                double k = -z / vz, hy = y + vy * k;
                if (hy >= 0 && hy < TOP && k < best) {
                    best = k;
                    face = 1;
                }
            }
            // 崖の上(y = 6、z >= 0)
            if (vy < 0 && y >= TOP && y + vy < TOP) {
                double k = (TOP - y) / vy;
                if (z + vz * k >= 0 && k < best) {
                    best = k;
                    face = 2;
                }
            }
            if (face >= 0) {
                double hx = x + vx * best, hy = y + vy * best, hz = z + vz * best;
                double l = Math.sqrt(vx * vx + vy * vy + vz * vz) * best;
                s.hit = new double[]{hx, hy, hz};
                s.face = face;
                // 当たった所から 0.05 戻った所に刺さる(PersistentProjectileEntity.onBlockHit)
                double[] dir = {vx * best / l, vy * best / l, vz * best / l};
                s.points.add(new double[]{hx - dir[0] * 0.05, hy - dir[1] * 0.05, hz - dir[2] * 0.05});
                return s;
            }
            x += vx;
            y += vy;
            z += vz;
            s.points.add(new double[]{x, y, z});
            vx *= 0.99;
            vy *= 0.99;
            vz *= 0.99;
            vy -= 0.05;
            if (y < -10) {
                break;
            }
        }
        return s;
    }

    /** BowItem.getPullProgress */
    private static float pull(int ticks) {
        float f = ticks / 20.0F;
        f = (f * f + f * 2.0F) / 3.0F;
        return Math.min(1, f);
    }

    /** 引き始め・放す時(ms)。引き切る(20 tick)のは 1000、放すのは 2100 */
    private static final long FIRST = 300, CYCLE = 2700, RELEASE = 2100, PERIOD = 12300;

    static Preview preview() {
        return (dh, m, x, y, w) -> {
            long t = PreviewAnims.now() % PERIOD;
            try (PreviewScene s = new PreviewScene(w)) {
                int height = s.window(m, x, y, COLS, ROWS, PreviewScene.Sky.OVERWORLD);
                double dx = LOOK[0] - CAM[0], dy = LOOK[1] - CAM[1], dz = LOOK[2] - CAM[2];
                float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
                float pitch = (float) Math.toDegrees(-Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
                View v = new View(m, W, H, yaw, pitch, FOV, 0);
                RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, MinecraftClient.IS_SYSTEM_MAC);
                RenderSystem.enableDepthTest();
                RenderSystem.depthMask(true);
                RenderSystem.enableTexture();
                RenderSystem.enableAlphaTest();
                RenderSystem.disableCull();
                DiffuseLighting.disable();
                terrain(v);

                // 今の撃つ番と、引いている時間
                int k = (int) ((t - FIRST) / CYCLE);
                long into = t - FIRST - k * CYCLE;
                boolean drawing = t >= FIRST && k < SHOTS.length && into < RELEASE;
                if (drawing) {
                    float p = pull((int) (into / 50));
                    if (p >= 0.1F) {
                        aim(v, p * 3.0);
                    }
                }
                // 矢(刺さったもの・飛んでいるもの)
                RenderSystem.enableDepthTest();
                RenderSystem.depthMask(true);
                RenderSystem.enableTexture();
                RenderSystem.disableCull();
                MinecraftClient.getInstance().getTextureManager().bindTexture(ARROW_TEX);
                Tessellator ts = Tessellator.getInstance();
                BufferBuilder bb = ts.getBuffer();
                bb.begin(GL11.GL_QUADS, VertexFormats.POSITION_COLOR_TEXTURE);
                SpawnerPreviews.tint = 0xFFFFFF;
                for (int i = 0; i < SHOTS.length; i++) {
                    long since = t - (FIRST + i * CYCLE + RELEASE);
                    if (since < 0) {
                        continue;
                    }
                    Shot shot = fly(YAW, PITCH, 3, SHOTS[i]);
                    double ticks = since / 50.0;
                    int n = shot.points.size() - 1;
                    if (ticks >= n) {
                        double[] a = shot.points.get(n - 1), b = shot.points.get(n);
                        arrow(bb, v, b, sub(b, a), Math.max(0, 7 - (ticks - n)));
                    } else {
                        int j = (int) Math.floor(ticks);
                        double f = ticks - j;
                        double[] a = shot.points.get(j), b = shot.points.get(j + 1);
                        double[] p = {a[0] + (b[0] - a[0]) * f, a[1] + (b[1] - a[1]) * f, a[2] + (b[2] - a[2]) * f};
                        arrow(bb, v, p, sub(b, a), 0);
                    }
                }
                ts.draw();
                RenderSystem.enableCull();
                PreviewScene.flat();
                return height;
            }
        };
    }

    private static double[] sub(double[] a, double[] b) {
        return new double[]{a[0] - b[0], a[1] - b[1], a[2] - b[2]};
    }

    // ------------------------------------------------------------ 地形

    private static Sprite sprite(Identifier id) {
        return MinecraftClient.getInstance().getSpriteAtlas(SpriteAtlasTexture.BLOCK_ATLAS_TEX).apply(id);
    }

    private static void terrain(View v) {
        MinecraftClient.getInstance().getTextureManager().bindTexture(SpriteAtlasTexture.BLOCK_ATLAS_TEX);
        Tessellator ts = Tessellator.getInstance();
        BufferBuilder bb = ts.getBuffer();
        SpawnerPreviews.dim = 1;
        Sprite grassTop = sprite(GRASS_TOP), grassSide = sprite(GRASS_SIDE), stone = sprite(STONE);
        float cx = CAM[0], cy = CAM[1], cz = CAM[2];
        bb.begin(GL11.GL_QUADS, VertexFormats.POSITION_COLOR_TEXTURE);
        SpawnerPreviews.tint = GRASS;
        for (int bx = -24; bx <= 16; bx++) {
            // 手前の地面の上面
            for (int bz = -30; bz < 0; bz++) {
                SpawnerPreviews.face(bb, v, grassTop, 255, 255, bx - cx, 0 - cy, bz - cz, 1, 0, 0, 0, 0, 1, 0, 0, 16, 16);
            }
            // 崖の上面
            for (int bz = 0; bz < 20; bz++) {
                SpawnerPreviews.face(bb, v, grassTop, 255, 255, bx - cx, TOP - cy, bz - cz, 1, 0, 0, 0, 0, 1, 0, 0, 16, 16);
            }
        }
        SpawnerPreviews.tint = 0xFFFFFF;
        // 崖の壁(北向き、明るさ 0.8)
        for (int bx = -24; bx <= 16; bx++) {
            for (int by = 0; by < TOP; by++) {
                Sprite s = by == TOP - 1 ? grassSide : stone;
                SpawnerPreviews.face(bb, v, s, 255, 204, bx - cx, by + 1 - cy, 0 - cz, 1, 0, 0, 0, -1, 0, 0, 0, 16, 16);
            }
        }
        // 草の横の、草の色の部分(grass_block_side_overlay)
        SpawnerPreviews.tint = GRASS;
        Sprite overlay = sprite(GRASS_OVERLAY);
        for (int bx = -24; bx <= 16; bx++) {
            SpawnerPreviews.face(bb, v, overlay, 255, 204, bx - cx, TOP - cy, 0 - cz, 1, 0, 0, 0, -1, 0, 0, 0, 16, 16);
        }
        SpawnerPreviews.tint = 0xFFFFFF;
        ts.draw();
    }

    // ------------------------------------------------------------ 予測の線と円

    /** 線・円は奥行きを書かずに描く(後の矢が上に重なる) */
    private static void aim(View v, double speed) {
        Shot center = fly(YAW, PITCH, speed, null);
        if (center.face < 0) {
            return;
        }
        RenderSystem.disableTexture();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        Tessellator ts = Tessellator.getInstance();
        BufferBuilder bb = ts.getBuffer();
        bb.begin(GL11.GL_QUADS, VertexFormats.POSITION_COLOR);
        // 予測の線(撃つ所から当たる所まで)
        List<double[]> pts = new ArrayList<>(center.points.subList(0, center.points.size() - 1));
        pts.add(center.hit);
        int white = TrajectoryRenderer.predictionArgb();
        for (int i = 0; i + 1 < pts.size(); i++) {
            seg(bb, v, pts.get(i), pts.get(i + 1), white, 0.7F);
        }
        // 着弾範囲の円(面ごと)
        List<List<double[]>> byFace = new ArrayList<>();
        for (int f = 0; f < 3; f++) {
            byFace.add(new ArrayList<>());
        }
        for (double[] g : NOISE) {
            Shot s = fly(YAW, PITCH, speed, g);
            if (s.face >= 0) {
                byFace.get(s.face).add(s.hit);
            }
        }
        int red = TrajectoryRenderer.spreadArgb();
        for (int f = 0; f < 3; f++) {
            List<double[]> g = byFace.get(f);
            if (g.size() < 2) {
                continue;
            }
            double mx = 0, my = 0, mz = 0;
            for (double[] p : g) {
                mx += p[0];
                my += p[1];
                mz += p[2];
            }
            mx /= g.size();
            my /= g.size();
            mz /= g.size();
            double[] d = new double[g.size()];
            for (int i = 0; i < d.length; i++) {
                double[] p = g.get(i);
                d[i] = Math.sqrt((p[0] - mx) * (p[0] - mx) + (p[1] - my) * (p[1] - my) + (p[2] - mz) * (p[2] - mz));
            }
            Arrays.sort(d);
            double r = Math.max(0.15, d[Math.max(0, Math.min(d.length - 1, (int) Math.ceil(d.length * 0.95) - 1))]);
            double[] prev = null;
            for (int i = 0; i <= 48; i++) {
                double a = Math.PI * 2 * i / 48, cs = Math.cos(a) * r, sn = Math.sin(a) * r;
                double[] p;
                boolean seen;
                if (f == 1) {
                    p = new double[]{mx + cs, my + sn, -0.02};
                    seen = p[1] >= 0 && p[1] < TOP;
                } else {
                    p = new double[]{mx + cs, (f == 0 ? 0 : TOP) + 0.02, mz + sn};
                    seen = f == 0 ? p[2] < 0 : p[2] >= 0;
                }
                if (seen && prev != null) {
                    seg(bb, v, prev, p, red, 0.7F);
                }
                prev = seen ? p : null;
            }
        }
        ts.draw();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.enableTexture();
    }

    /** 3D の線分を、画面上で太さ width の帯にして描く。カメラの後ろにかかる所は切る */
    private static void seg(BufferBuilder bb, View v, double[] a, double[] b, int argb, float width) {
        float[] pa = v.project((float) a[0] - CAM[0], (float) a[1] - CAM[1], (float) a[2] - CAM[2]);
        float[] pb = v.project((float) b[0] - CAM[0], (float) b[1] - CAM[1], (float) b[2] - CAM[2]);
        float near = 0.1F;
        if (pa[3] < near && pb[3] < near) {
            return;
        }
        if (pa[3] < near || pb[3] < near) {
            double k = (near - pa[3]) / (pb[3] - pa[3]);
            double[] c = {a[0] + (b[0] - a[0]) * k, a[1] + (b[1] - a[1]) * k, a[2] + (b[2] - a[2]) * k};
            float[] pc = v.project((float) c[0] - CAM[0], (float) c[1] - CAM[1], (float) c[2] - CAM[2]);
            if (pa[3] < near) {
                pa = pc;
            } else {
                pb = pc;
            }
        }
        float ddx = pb[0] - pa[0], ddy = pb[1] - pa[1];
        float len = (float) Math.sqrt(ddx * ddx + ddy * ddy);
        if (len < 1e-4F) {
            return;
        }
        float nx = -ddy / len * width / 2, ny = ddx / len * width / 2;
        int al = argb >>> 24, r = argb >> 16 & 255, g = argb >> 8 & 255, bl = argb & 255;
        bb.vertex(v.gui, pa[0] + nx, pa[1] + ny, 450).color(r, g, bl, al).next();
        bb.vertex(v.gui, pb[0] + nx, pb[1] + ny, 450).color(r, g, bl, al).next();
        bb.vertex(v.gui, pb[0] - nx, pb[1] - ny, 450).color(r, g, bl, al).next();
        bb.vertex(v.gui, pa[0] - nx, pa[1] - ny, 450).color(r, g, bl, al).next();
    }

    // ------------------------------------------------------------ 矢(ArrowEntityRenderer)

    /**
     * pos は矢の位置、dir は進む向き、shake は刺さった後の震え(arrowShake − tickDelta)。
     * 模型は前を +X にして X まわりに 45° 回し、0.05625 倍、-4 ずらす: 十字の板(X −8〜8、幅 4)と後ろの羽(X = −7、4 × 4)
     */
    private static void arrow(BufferBuilder bb, View v, double[] pos, double[] dir, double shake) {
        // カメラの後ろ・すぐ近くは描かない
        if (v.project((float) pos[0] - CAM[0], (float) pos[1] - CAM[1], (float) pos[2] - CAM[2])[3] < 1) {
            return;
        }
        double l = Math.sqrt(dir[0] * dir[0] + dir[1] * dir[1] + dir[2] * dir[2]);
        double[] f = {dir[0] / l, dir[1] / l, dir[2] / l};
        // 横(水平)と上
        double[] side = {-f[2], 0, f[0]};
        double sl = Math.sqrt(side[0] * side[0] + side[2] * side[2]);
        if (sl < 1e-6) {
            side = new double[]{1, 0, 0};
            sl = 1;
        }
        side = new double[]{side[0] / sl, 0, side[2] / sl};
        double[] up = cross(side, f);
        if (shake > 0) {
            // 横の軸まわりに -sin(shake × 3) × shake 度
            double a = Math.toRadians(-Math.sin(shake * 3) * shake), c = Math.cos(a), s = Math.sin(a);
            double[] nf = {f[0] * c + up[0] * s, f[1] * c + up[1] * s, f[2] * c + up[2] * s};
            double[] nu = {up[0] * c - f[0] * s, up[1] * c - f[1] * s, up[2] * c - f[2] * s};
            f = nf;
            up = nu;
        }
        // X まわりに 45°
        double c45 = Math.cos(Math.PI / 4);
        double[] ey = {(up[0] + side[0]) * c45, (up[1] + side[1]) * c45, (up[2] + side[2]) * c45};
        double[] ez = {(side[0] - up[0]) * c45, (side[1] - up[1]) * c45, (side[2] - up[2]) * c45};
        double sc = 0.05625;
        // 十字の板 2 枚
        for (int j = 0; j < 2; j++) {
            double[] a = j == 0 ? ey : ez;
            quad(bb, v, pos, f, a, sc, new double[][]{{-8, -2}, {8, -2}, {8, 2}, {-8, 2}},
                    new float[][]{{0, 0}, {0.5F, 0}, {0.5F, 0.15625F}, {0, 0.15625F}});
        }
        // 後ろの羽(X = -7 の面)
        double[][] c = {{-2, -2}, {-2, 2}, {2, 2}, {2, -2}};
        float[][] uv = {{0, 0.15625F}, {0.15625F, 0.15625F}, {0.15625F, 0.3125F}, {0, 0.3125F}};
        for (int i = 0; i < 4; i++) {
            double[] p = new double[3];
            for (int q = 0; q < 3; q++) {
                p[q] = pos[q] + ((-7 - 4) * f[q] + c[i][0] * ey[q] + c[i][1] * ez[q]) * sc;
            }
            put(bb, v, p, uv[i]);
        }
    }

    /** 前 f と横 a の面の四角(模型の座標 X, Y) */
    private static void quad(BufferBuilder bb, View v, double[] pos, double[] f, double[] a, double sc, double[][] xy, float[][] uv) {
        for (int i = 0; i < 4; i++) {
            double[] p = new double[3];
            for (int q = 0; q < 3; q++) {
                p[q] = pos[q] + ((xy[i][0] - 4) * f[q] + xy[i][1] * a[q]) * sc;
            }
            put(bb, v, p, uv[i]);
        }
    }

    private static void put(BufferBuilder bb, View v, double[] p, float[] uv) {
        v.vertex(bb, (float) p[0] - CAM[0], (float) p[1] - CAM[1], (float) p[2] - CAM[2], 255, 255, uv[0], uv[1]);
    }

    private static double[] cross(double[] a, double[] b) {
        return new double[]{a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]};
    }
}
