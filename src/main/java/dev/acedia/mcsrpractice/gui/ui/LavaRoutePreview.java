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
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.util.math.Vector3f;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Matrix4f;
import org.lwjgl.opengl.GL11;

/**
 * 移動ルートの表示の見本(ネザーの段々の斜面を越えて、上の段へパールで上がる場面にした)。
 *
 * <pre>
 * 地形はシード 20261102 のワールドのネザー(lavaportal0。ネザーラックの段々の斜面)を斜め上から見たもの(SeedScenes の route_lava)。
 * 見え方は目標の見本と同じ向き(上の面の菱形は横 2:縦 1)。パールが遠くまで飛ぶので少し引いて、1 ブロックの横幅 12 単位(枠は横 256 × 縦 192 を 128 × 96 に描く)。
 * プレイヤーは斜面の下の平らな所(足元 45)を上の段へ向かってまっすぐダッシュジャンプで 2 回跳んで止まり、同じ向きのまま、段々を越えて 9 ブロック上の段(足元 54)へパールを投げる。
 * パールは約 2 秒、山なりに飛んで、落ちながら上の段に着く。
 * ダッシュジャンプはゲームと同じ(跳ぶとき縦 0.42・横 +0.2、地上は 0.1274 足して ×0.546、空中は 0.02548 足して ×0.91、縦は -0.08 して ×0.98)。
 * 線はゲームの移動ルートと同じ白(透けない)で、毎 tick の足元の位置をつなぐ(跳んだ所は山なりになる)。通った所にだけ伸びる。線とパールは小さめ。
 * - エンダーパールの移動: ON なら着地したところで、投げた所の足元から、パールが飛んだ軌道を通って移った所まで線を引く(ゲームと同じ)。OFF なら途切れる
 * - パールはゲームと同じ飛び方を、Arcsight の見本と同じく 2/3 に縮めたもの(速さと重さに 2/3。形はそのまま)。当たったら当たる前の tick の位置へ移って落ちる。
 *   飛んでいる間は Arcsight の実際の軌道線と同じく、通った所に白い線
 * - 表示するタイミング: 常時 = 走っている間から線が出る。スペクテイターのみ = 着いてからスペクテイターになり(頭だけ・半透明)、そこで線が出る。パールが飛んでいる間の線も出さない
 * 設定を変えたら最初から再生する。
 * </pre>
 */
final class LavaRoutePreview {
    private LavaRoutePreview() {
    }

    // 斜め上からの見え方(export と同じ値)
    private static final double TX = 591, TY = 50, TZ = 603, A = 6, CX = 128 + 14.1, CY = 192 * 0.55 - 11.65;

    /** 進む向き(東から +z へ 285°。北北東)と、投げる所 */
    private static final double YAW = 285, DX = Math.cos(Math.toRadians(YAW)), DZ = Math.sin(Math.toRadians(YAW));
    private static final double THROW_X = 588.5, THROW_Z = 613.5, GROUND = 45;
    /** 上の段の足元 */
    private static final double UPPER = 54;
    /** 進む線のまわりの、固いマス(x,z: 下端-上端 …。y 36〜65) */
    private static final String[] CELLS = {
            "585,618:36-44", "585,619:36-44", "585,620:36-44 56-56", "586,614:36-44", "586,615:36-44", "586,616:36-44",
            "586,617:36-44", "586,618:36-44", "586,619:36-44", "586,620:36-44", "587,610:37-44", "587,611:36-44",
            "587,612:36-44", "587,613:36-44", "587,614:36-44", "587,615:36-44", "587,616:36-44", "587,617:36-44",
            "587,618:36-44", "587,619:36-44", "587,620:36-44", "588,607:36-43", "588,608:36-43", "588,609:36-43",
            "588,610:36-44", "588,611:36-44", "588,612:36-44", "588,613:36-44", "588,614:36-44", "588,615:36-44",
            "588,616:36-44", "588,617:36-44", "588,618:36-44", "588,619:36-44", "589,603:45-45", "589,607:36-44",
            "589,608:36-43", "589,609:36-43", "589,610:36-43", "589,611:36-44", "589,612:36-44", "589,613:36-44",
            "589,614:36-44", "589,615:36-44", "589,616:36-44", "590,599:36-52", "590,600:36-51", "590,601:36-50",
            "590,602:36-48", "590,603:44-46", "590,607:36-44", "590,608:36-43", "590,609:36-43", "590,610:36-43",
            "590,611:36-43", "590,612:36-43", "591,595:36-53", "591,596:36-53", "591,597:36-52", "591,598:36-52",
            "591,599:36-52", "591,600:36-52", "591,601:36-51", "591,602:36-49", "591,603:40-47", "591,604:44-45",
            "591,605:45-45", "591,606:42-44", "591,607:36-44", "591,608:36-43", "592,592:36-53", "592,593:36-53",
            "592,594:36-53", "592,595:36-53", "592,596:36-53", "592,597:36-53", "592,598:36-52", "592,599:36-52",
            "592,600:36-52", "592,601:36-52", "592,602:36-50", "592,603:40-49", "592,604:44-46", "592,605:45-45",
            "593,588:37-52 60-60", "593,589:36-53", "593,590:36-53", "593,591:36-53", "593,592:36-53", "593,593:36-53",
            "593,594:36-53", "593,595:36-53", "593,596:36-53", "593,597:36-53", "593,598:36-53", "593,599:36-53",
            "593,600:36-53", "593,601:36-52", "594,584:43-49 54-60", "594,585:43-50 54-55 58-60", "594,586:42-51 54-54 59-60", "594,587:42-54 60-60",
            "594,588:41-53 60-60", "594,589:38-53", "594,590:36-53", "594,591:36-53", "594,592:36-53", "594,593:36-53",
            "594,594:36-53", "594,595:36-53", "594,596:36-53", "594,597:36-53", "595,584:43-60", "595,585:43-60",
            "595,586:43-55 58-60", "595,587:43-54 59-60", "595,588:42-54 60-60", "595,589:41-54", "595,590:37-53", "595,591:36-53",
            "595,592:36-53", "595,593:36-53", "596,584:43-60", "596,585:43-60", "596,586:43-55 57-60", "596,587:43-55 59-60",
            "596,588:43-54 60-60", "596,589:42-54 60-60", "596,590:39-54", "597,584:43-60", "597,585:43-60", "597,586:43-60"
    };
    private static final java.util.Map<Long, int[]> SOLID = new java.util.HashMap<>();

    static {
        for (String c : CELLS) {
            String[] kv = c.split(":");
            String[] xz = kv[0].split(",");
            String[] iv = kv[1].split(" ");
            int[] r = new int[iv.length * 2];
            for (int i = 0; i < iv.length; i++) {
                String[] lh = iv[i].split("-");
                r[i * 2] = Integer.parseInt(lh[0]);
                r[i * 2 + 1] = Integer.parseInt(lh[1]);
            }
            SOLID.put(key(Integer.parseInt(xz[0]), Integer.parseInt(xz[1])), r);
        }
    }

    /** ダッシュジャンプ(毎 tick の {進んだ距離, 足元からの高さ}) */
    private static final double[][] RUN = sprintJump(2);
    private static final double RUN_LEN = RUN[RUN.length - 1][0];

    // パールはゲームと同じ: 目の高さ - 0.1 から 1.5 ブロック/tick で投げ、毎 tick 進んでから ×0.99、縦は さらに -0.03。
    // 地面に当たったら、当たる前の tick の位置へ移る(EnderPearlEntity.onCollision)。速さと重さに Arcsight の見本と同じ 2/3 を掛ける
    private static final double AIM = aim();
    private static final ProjectileScene.Flight FLIGHT = flight(AIM);
    /** 移る所(進む向きの距離・高さ)と、そこの足元 */
    private static final double LAND_S = FLIGHT.before[0], LAND_Y = FLIGHT.before[1], LAND_FEET = top(LAND_S, LAND_Y);

    private static final long RUN_END = (RUN.length - 1) * 50L;
    private static final long THROW = RUN_END + 350;
    private static final long LAND = THROW + Math.round(ProjectileScene.duration(FLIGHT) * 50);
    private static final long SETTLED = LAND + 400;
    private static final long SPECTATE = SETTLED + 150;
    private static final long LOOP_ALWAYS = SETTLED + 1300, LOOP_SPECTATOR = SPECTATE + 1500;

    private static final int LINE = 0xFFE6E6E6;
    private static final Identifier PEARL = new Identifier("minecraft", "item/ender_pearl");

    /** 線の太さ(枠の単位。半分の幅) */
    private static final float W = 0.5F;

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
                int h = s.window(m, x, y, 8, 6, PreviewScene.Sky.NETHER);
                Identifier tex = SeedScenes.texture("route_lava");
                if (tex != null) {
                    mc.getTextureManager().bindTexture(tex);
                    AbstractTexture at = mc.getTextureManager().getTexture(tex);
                    if (at != null) {
                        at.setFilter(true, false);
                    }
                    RenderSystem.color4f(1, 1, 1, 1);
                    DrawableHelper.drawTexture(m, 0, 0, 128, 96, 0, 0, 512, 384, 512, 384);
                }
                PreviewScene.flat();
                m.push();
                m.scale(0.5F, 0.5F, 1); // ここから枠の単位(256 × 192)
                try {
                    // 線
                    if (!spectatorOnly || t >= SPECTATE) {
                        long upTo = spectatorOnly ? SETTLED : t;
                        int c = LINE;
                        double ticks = Math.min(upTo, RUN_END) / 50.0;
                        double[] prev = runAt(0);
                        for (int i = 1; i <= Math.ceil(ticks); i++) {
                            double[] q = runAt(Math.min(i, ticks));
                            line(m, prev[0] - RUN_LEN, GROUND + prev[1], q[0] - RUN_LEN, GROUND + q[1], c, W);
                            prev = q;
                        }
                        if (upTo >= LAND) {
                            if (PracticeConfig.routePearl) {
                                // ゲームと同じく、投げた所の足元から、パールが飛んだ所を通って移った所まで
                                java.util.List<double[]> fp = FLIGHT.points;
                                line(m, 0, GROUND, fp.get(0)[0], fp.get(0)[1], c, W);
                                for (int i = 1; i < fp.size() - 1; i++) {
                                    line(m, fp.get(i - 1)[0], fp.get(i - 1)[1], fp.get(i)[0], fp.get(i)[1], c, W);
                                }
                            }
                            if (LAND_Y > LAND_FEET + 0.01) {
                                line(m, LAND_S, LAND_Y, LAND_S, fallen(upTo - LAND), c, W); // 移った所から落ちる
                            }
                        }
                    }
                    // パール(Arcsight の実際の軌道線と同じく、通った所だけ線を引く。スペクテイターのみのときは、スペクテイターになるまで線は出さない。
                    // エンダーパールの軌道が OFF のときは出さない)
                    if (t >= THROW && t < LAND) {
                        double tt = (t - THROW) / 50.0;
                        java.util.List<double[]> tr = ProjectileScene.trail(FLIGHT, tt);
                        for (int i = 0; PracticeConfig.routePearl && !spectatorOnly && i + 1 < tr.size(); i++) {
                            line(m, tr.get(i)[0], tr.get(i)[1] - 0.05, tr.get(i + 1)[0], tr.get(i + 1)[1] - 0.05, 0xFFFFFFFF, W);
                        }
                        double[] p = ProjectileScene.at(FLIGHT, tt);
                        float[] sp = at(p[0], p[1]);
                        OmniScene.sprite(m, PEARL, sp[0] - 3, sp[1] - 3, 6, 6, 0xFFFFFF, 1);
                    }
                    // プレイヤー
                    player(m, t, spectatorOnly && t >= SPECTATE);
                } finally {
                    m.pop();
                }
                return h;
            }
        };
    }

    // ------------------------------------------------------------ 動き

    private static long key(int x, int z) {
        return ((long) x << 32) ^ (z & 0xFFFFFFFFL);
    }

    /** 固い(パールが当たる)か */
    private static boolean solid(double x, double y, double z) {
        int[] r = SOLID.get(key((int) Math.floor(x), (int) Math.floor(z)));
        if (r == null) {
            return false;
        }
        int by = (int) Math.floor(y);
        for (int i = 0; i < r.length; i += 2) {
            if (by >= r[i] && by <= r[i + 1]) {
                return true;
            }
        }
        return false;
    }

    /** 進む向きに s の所で、高さ y から下の足元(地面の上の面) */
    private static double top(double s, double y) {
        int[] r = SOLID.get(key((int) Math.floor(THROW_X + DX * s), (int) Math.floor(THROW_Z + DZ * s)));
        double best = -1;
        for (int i = 0; r != null && i < r.length; i += 2) {
            if (r[i + 1] + 1 <= y + 1e-6) {
                best = Math.max(best, r[i + 1] + 1);
            }
        }
        return best;
    }

    /**
     * 止まった所からダッシュジャンプで hops 回跳び、最後に着地したら手を離して止まる(LivingEntity.travel と同じ。足元は平ら)。
     * 返すのは毎 tick の {進んだ距離, 足元からの高さ}
     */
    private static double[][] sprintJump(int hops) {
        java.util.List<double[]> out = new java.util.ArrayList<>();
        out.add(new double[]{0, 0});
        double v = 0, d = 0, y = 0, vy = 0;
        boolean ground = true, input = true;
        int jumped = 0;
        for (int i = 0; i < 200; i++) {
            boolean g = ground;
            if (g && input && jumped < hops) {
                vy = 0.42;
                v += 0.2;
                jumped++;
            } else if (g && jumped >= hops) {
                input = false;
            }
            v += input ? (g ? 0.1274 : 0.02548) : 0;
            d += v;
            y += vy;
            if (y <= 0) {
                y = 0;
                vy = 0;
                ground = true;
            } else {
                ground = false;
                vy = (vy - 0.08) * 0.98;
            }
            v *= g ? 0.546 : 0.91;
            out.add(new double[]{d, y});
            if (!input && ground && v < 0.003) {
                break;
            }
        }
        return out.toArray(new double[0][]);
    }

    /** ダッシュジャンプの ticks(小数は間をとる)の所 */
    private static double[] runAt(double ticks) {
        int i = Math.min((int) Math.floor(ticks), RUN.length - 1);
        if (i >= RUN.length - 1) {
            return RUN[RUN.length - 1];
        }
        double f = ticks - i;
        return new double[]{RUN[i][0] + (RUN[i + 1][0] - RUN[i][0]) * f, RUN[i][1] + (RUN[i + 1][1] - RUN[i][1]) * f};
    }

    /** pitch(度、下が正)で進む向きへ投げたときの飛び方。点は {進む向きの距離, 高さ}(速さと重さは 2/3) */
    private static ProjectileScene.Flight flight(double pitch) {
        double r = Math.toRadians(pitch), k = ProjectileScene.FAR;
        double vs = Math.cos(r) * 1.5 * k, vy = -Math.sin(r) * 1.5 * k;
        double s = 0, y = GROUND + 1.62 - 0.1;
        ProjectileScene.Flight f = new ProjectileScene.Flight();
        f.points.add(new double[]{s, y});
        for (int i = 0; i < 200; i++) {
            int steps = 16;
            for (int j = 1; j <= steps; j++) {
                double a = j / (double) steps;
                double ss = s + vs * a;
                if (solid(THROW_X + DX * ss, y + vy * a, THROW_Z + DZ * ss)) {
                    double ha = (j - 1) / (double) steps;
                    f.hit = new double[]{ss, y + vy * a};
                    f.before = new double[]{s, y};
                    f.points.add(new double[]{s + vs * ha, y + vy * ha});
                    return f;
                }
            }
            s += vs;
            y += vy;
            f.points.add(new double[]{s, y});
            vs *= 0.99;
            vy = vy * 0.99 - 0.03 * k;
        }
        f.before = new double[]{s, y};
        return f;
    }

    /** 上の段に、落ちながら(いちばん高い所から 1 ブロック以上下がって)着く狙いの、真ん中(上向きはマイナス) */
    private static double aim() {
        java.util.List<Double> ok = new java.util.ArrayList<>();
        for (double pitch = -60; pitch <= 0; pitch += 0.05) {
            ProjectileScene.Flight f = flight(pitch);
            if (f.hit == null) {
                continue;
            }
            double feet = top(f.before[0], f.before[1]);
            double apex = 0;
            for (double[] p : f.points) {
                apex = Math.max(apex, p[1]);
            }
            if (feet == UPPER && f.before[1] - feet <= 1.3 && apex - f.before[1] >= 1) {
                ok.add(pitch);
            }
        }
        return ok.isEmpty() ? -40 : ok.get(ok.size() / 2);
    }

    /** 移った後、地面まで落ちる(重さ 0.08、×0.98) */
    private static double fallen(long ms) {
        double y = LAND_Y, vy = 0;
        for (int i = 0; i < ms / 50 && y > LAND_FEET; i++) {
            vy = (vy - 0.08) * 0.98;
            y += vy;
        }
        return Math.max(LAND_FEET, y);
    }

    private static void player(MatrixStack m, long t, boolean spectator) {
        double ps, py;
        boolean moving = false;
        double walk = 0;
        double pitch = 0;
        double arm = 0;
        if (t < RUN_END) {
            double[] r = runAt(t / 50.0);
            ps = r[0] - RUN_LEN;
            py = GROUND + r[1];
            moving = true;
            walk = r[0] / 1.57;
        } else if (t < LAND) {
            ps = 0;
            py = GROUND;
            // 上の段を見上げ、投げる(腕を 6 tick で振る)
            pitch = Math.toRadians(AIM) * PreviewScene.ease(Math.max(0, Math.min(1, (t - RUN_END) / 250.0)));
            double sw = (t - THROW) / 300.0;
            arm = sw > 0 && sw < 1 ? MobModels.swing(sw) : 0;
        } else {
            ps = LAND_S;
            py = fallen(t - LAND);
            pitch = Math.toRadians(AIM) * (1 - PreviewScene.ease(Math.min(1, (t - LAND) / 300.0)));
        }
        float[] sp = at(ps, py);
        MobModels.Pose pose = moving ? MobModels.pose().walk(walk) : MobModels.pose().still();
        pose.turn(YAW + 45).head(pitch).spectator(spectator); // turn: 東 = 45、+z = 135
        if (arm != 0) {
            pose.right(arm);
        }
        if (t < THROW) {
            pose.holdRight(new ItemStack(Items.ENDER_PEARL));
        }
        m.push();
        m.translate(sp[0], sp[1], 0);
        float k = (float) (A / 16);
        m.scale(k, k, k);
        // biped は奥行き 200 へずらしてから描くので、傾けるとその分だけ縦にずれる。先に打ち消す(200 × sin(-30°) = -100)
        m.translate(0, 200 * Math.sin(Math.toRadians(-30)), 0);
        m.multiply(Vector3f.POSITIVE_X.getDegreesQuaternion(-30));
        MobModels.biped(m, MobModels.Who.PLAYER, 0, 0, true, pose);
        m.pop();
    }

    // ------------------------------------------------------------ 描く

    /** 斜め上から見た、枠(256 × 192)の中の位置 */
    static float[] proj(double x, double y, double z) {
        return new float[]{(float) (CX + ((x - TX) - (z - TZ)) * A), (float) (CY + ((x - TX) + (z - TZ)) * A / 2 - (y - TY) * A)};
    }

    /** 進む向きに s(投げる所が 0)、高さ y の所 */
    private static float[] at(double s, double y) {
        return proj(THROW_X + DX * s, y, THROW_Z + DZ * s);
    }

    /** 進む向きに沿った線(s0, y0 から s1, y1 まで)。y は足元の高さ(少し浮かせる)。width: 太さ(px) */
    private static void line(MatrixStack m, double s0, double y0, double s1, double y1, int argb, float width) {
        float[] p = at(s0, y0 + 0.05), q = at(s1, y1 + 0.05);
        float dx = q[0] - p[0], dy = q[1] - p[1];
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        if (len < 1e-4) {
            return;
        }
        float nx = -dy / len * width, ny = dx / len * width;
        Matrix4f mat = m.peek().getModel();
        PreviewScene.flat();
        RenderSystem.disableTexture();
        BufferBuilder b = Tessellator.getInstance().getBuffer();
        b.begin(GL11.GL_QUADS, VertexFormats.POSITION_COLOR);
        int a = (argb >>> 24) & 255, r = (argb >> 16) & 255, g = (argb >> 8) & 255, bl = argb & 255;
        b.vertex(mat, p[0] + nx, p[1] + ny, 0).color(r, g, bl, a).next();
        b.vertex(mat, q[0] + nx, q[1] + ny, 0).color(r, g, bl, a).next();
        b.vertex(mat, q[0] - nx, q[1] - ny, 0).color(r, g, bl, a).next();
        b.vertex(mat, p[0] - nx, p[1] - ny, 0).color(r, g, bl, a).next();
        b.end();
        BufferRenderer.draw(b);
        RenderSystem.enableTexture();
    }
}
