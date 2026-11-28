package dev.acedia.mcsrpractice.gui.ui;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.acedia.mcsrpractice.config.PracticeConfig;
import dev.acedia.mcsrpractice.gui.ui.MobModels.Who;
import dev.acedia.mcsrpractice.gui.ui.UiModel.Preview;
import net.minecraft.client.MinecraftClient;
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

/**
 * ゲームスピードの変更(カード slow)の見本。横から見た夜の砂漠(シード 20261102、z = 1054 の x 1160〜1175・高さ 62〜73 の断面。
 * ほぼ平らで、右の端だけ 1 段高い。1 ブロック 8px で 16×12 ブロック)。
 *
 * <pre>
 * プレイヤーが左からダッシュジャンプで右へ進み、右の段の上で弓を構えているスケルトンが 15tick に矢を撃つ。矢がジャンプ中のプレイヤーに当たり、
 * 赤くなってノックバックで少し後ろへ跳ね、またダッシュジャンプで進んで段の上に着地する(1 ループ 40tick + 止まって 10tick)。
 * 見本の時刻は 実際の時間 × 設定の速さ% で進む(25% なら全部が 4 倍ゆっくり)。
 * 動きはゲームと同じ計算を 1tick ずつ:
 * - プレイヤー: 着地した tick にダッシュジャンプ(地上 ×0.546 + 0.1274 に前へ +0.2、上へ 0.42)、空中 ×0.91 + 0.026、重力 -0.08 のあと ×0.98
 * - 矢: AbstractSkeletonEntity.attack と同じ向き(的の高さ 体の 1/3、水平距離 × 0.2 だけ上へ)・速さ 1.6。ばらつきは入れない。
 *   毎 tick 進んでから ×0.99・-0.05。ArrowEntity と同じく、スケルトンの目の 0.1 下から出る
 * - 当たったとき: LivingEntity.takeKnockback(0.4、スケルトンから遠ざかる向き)、赤くなる 10tick
 * 人とスケルトンは本物のモデル(MobModels.biped)、矢は arrow.png の横の絵(長さ 0.9・高さ 0.28 ブロック)。
 * 奥にサボテンを 2 本(列 4 に高さ 3、列 9 に高さ 2。奥にあると分かるよう、手前よりはっきり暗く)。夜なので、空は暗い色で塗り、全体に暗い色を重ねる。スケルトンの弓は引いた絵にしない(持ち物の絵は使っている人がいないと切り替わらない)。
 * </pre>
 */
final class GameSpeedPreview {
    private GameSpeedPreview() {
    }

    private static final int COLS = 8, ROWS = 6;
    /** 断面(高さ 69 から 58、x 1179〜1194) */
    private static final String[] SECTION = {
            "................", "................", "................", "................", "................", "................",
            "............ssss", "ssssssssssssssss", "ssssssssssssssss", "ssssssssssssssss", "ssssssssssssnnnn", "sssssssssnnnnnnn"};
    private static final int X0 = 1160, TOP = 73;
    /** 1 ループの最後(段の上に着地した tick)・矢を撃つ tick・赤い tick */
    private static final int TICKS = 40, SHOOT = 15, HURT = 10;
    /** 奥のサボテン {列, 高さ}(地面 高さ 66 の上に立つ) */
    private static final int[][] CACTI = {{4, 3}, {9, 2}};
    private static final int CACTUS_GROUND = 67;
    private static final double START_X = 1160.6, START_FEET = 67, SKELETON_X = 1174.5, SKELETON_FEET = 68;
    /** スケルトンの目の高さ(1.74)の 0.1 下から矢が出る */
    private static final double ARROW_Y = SKELETON_FEET + 1.74 - 0.1;
    private static final double SPRINT = 0.1274, HALF = 0.3, TALL = 1.8;
    private static final ItemStack BOW = new ItemStack(Items.BOW);
    private static final Identifier ARROW = new Identifier("minecraft", "textures/entity/projectiles/arrow.png");
    private static final int NIGHT_SKY = 0xFF18213A, NIGHT = 0x48000614;

    private static MinecraftClient mc() {
        return MinecraftClient.getInstance();
    }

    private static char at(int x, int y) {
        int c = x - X0, r = TOP - y;
        if (r < 0) {
            return '.';
        }
        if (r >= SECTION.length) {
            return 'S';
        }
        if (c < 0 || c >= SECTION[0].length()) {
            return at(Math.max(X0, Math.min(X0 + SECTION[0].length() - 1, x)), y);
        }
        return SECTION[r].charAt(c);
    }

    private static boolean solid(int x, int y) {
        return at(x, y) != '.';
    }

    /** 1tick ごとの {プレイヤーの x, 足元, 赤い残り tick, 歩きの位相, 矢があるか, 矢の x, 矢の y, 矢の vx, 矢の vy} */
    private static double[][] steps;

    private static double[][] steps() {
        if (steps != null) {
            return steps;
        }
        double[][] out = new double[TICKS + 1][];
        double x = START_X, feet = START_FEET, vx = 0.2806, vy = 0, limb = 0;
        boolean arrow = false, hit = false;
        double ax = 0, ay = 0, avx = 0, avy = 0;
        int hurt = 0;
        for (int t = 0; t <= TICKS; t++) {
            out[t] = new double[]{x, feet, hurt, limb, arrow ? 1 : 0, ax, ay, avx, avy};
            if (t == SHOOT && !hit) {
                // AbstractSkeletonEntity.attack: 的は体の 1/3 の高さ、水平距離 × 0.2 だけ上を狙う
                ax = SKELETON_X;
                ay = ARROW_Y;
                double d = x - ax, e = feet + TALL / 3 - ay, g = Math.abs(d);
                double ey = e + g * 0.2, len = Math.sqrt(d * d + ey * ey);
                avx = d / len * 1.6;
                avy = ey / len * 1.6;
                arrow = true;
            }
            if (arrow) {
                // 進む線分がプレイヤーの箱に入ったら当たり
                boolean struck = false;
                for (int k = 1; k <= 8; k++) {
                    double px = ax + avx * k / 8, py = ay + avy * k / 8;
                    if (px > x - HALF && px < x + HALF && py > feet && py < feet + TALL) {
                        struck = true;
                        break;
                    }
                    if (solid((int) Math.floor(px), (int) Math.floor(py))) {
                        arrow = false;
                        break;
                    }
                }
                if (struck) {
                    arrow = false;
                    hit = true;
                    hurt = HURT;
                    // takeKnockback(0.4): スケルトンから遠ざかる向き(左)
                    vx = vx / 2 - 0.4;
                    vy = Math.min(0.4, vy / 2 + 0.4);
                } else if (arrow) {
                    ax += avx;
                    ay += avy;
                    avx *= 0.99;
                    avy = avy * 0.99 - 0.05;
                }
            }
            // プレイヤー: 着地した tick にダッシュジャンプ(上へ 0.42、前へ +0.2)。空中は ×0.91 + 0.026、重力 -0.08 のあと ×0.98
            boolean onGround = vy <= 0 && solid((int) Math.floor(x), (int) Math.floor(feet - 0.01)) && feet - Math.floor(feet) < 0.01;
            if (onGround) {
                vx = vx * 0.546 + SPRINT + 0.2;
                vy = 0.42;
            } else {
                vx = vx * 0.91 + 0.026;
            }
            double nx = x + vx;
            // 前の壁には入らない
            int front = (int) Math.floor(nx + (vx > 0 ? HALF : -HALF));
            if (solid(front, (int) Math.floor(feet + 0.01)) || solid(front, (int) Math.floor(feet + 1))) {
                nx = x;
                vx = 0;
            }
            x = nx;
            feet += vy;
            vy = (vy - 0.08) * 0.98;
            int fy = (int) Math.floor(feet);
            if (solid((int) Math.floor(x), fy)) {
                feet = fy + 1;
                vy = 0;
            }
            limb += Math.min(1, Math.abs(vx) * 4);
            if (hurt > 0) {
                hurt--;
            }
        }
        return steps = out;
    }

    static Preview preview() {
        return (dh, m, x, y, w) -> {
            double[][] st = steps();
            // 見本の時刻 = 実際の時間 × 設定の速さ%
            double ticks = (PreviewAnims.now() * PracticeConfig.slowSpeed / 100.0 / 50.0) % (TICKS + 10);
            int i = (int) Math.min(TICKS, Math.floor(ticks));
            int j = Math.min(TICKS, i + 1);
            double f = ticks >= TICKS ? 0 : ticks - Math.floor(ticks);
            double[] a = st[i], b = st[j];
            try (PreviewScene s = new PreviewScene(w)) {
                int h = s.window(m, x, y, COLS, ROWS, PreviewScene.Sky.OVERWORLD);
                PreviewScene.flat();
                DrawableHelper.fill(m, 0, 0, COLS * 16, ROWS * 16, NIGHT_SKY);
                m.push();
                m.scale(0.5F, 0.5F, 1);
                for (int r = 0; r < SECTION.length; r++) {
                    for (int c = 0; c < SECTION[0].length(); c++) {
                        char ch = SECTION[r].charAt(c);
                        if (ch == '.') {
                            continue;
                        }
                        s.block(m, new Identifier("minecraft", ch == 's' ? "block/sand" : ch == 'n' ? "block/sandstone"
                                : ch == 'd' ? "block/dirt" : "block/stone"), c * 16, r * 16, 1);
                    }
                }
                // 奥のサボテン(手前の断面よりはっきり暗く)
                for (int[] c : CACTI) {
                    for (int k = 0; k < c[1]; k++) {
                        float bx = c[0] * 16, by = py(CACTUS_GROUND + k + 1);
                        s.block(m, new Identifier("minecraft", "block/cactus_side"), bx, by, 1);
                        MobModels.fill(m, bx + 1, by, bx + 15, by + 16, 0x99000000);
                    }
                }
                // スケルトン: 左を向いて弓を構える(BipedEntityModel.ArmPose.BOW_AND_ARROW: 両腕を前へ)
                MobModels.Pose sp = MobModels.pose().still().right(-Math.PI / 2).left(-Math.PI / 2).holdRight(BOW);
                MobModels.biped(m, Who.SKELETON, px(SKELETON_X), py(SKELETON_FEET), false, sp);
                // プレイヤー: 右へダッシュ(脚 1.4・腕 1.0 の振り)
                double limb = lerp(f, a[3], b[3]) * 0.6662;
                MobModels.Pose pp = MobModels.pose().walk(limb / (Math.PI * 2) + 0.25)
                        .right(Math.cos(limb) * 1.0).left(-Math.cos(limb) * 1.0).hurt(a[2] > 0);
                pp.stride = 1.4;
                MobModels.biped(m, Who.PLAYER, px(lerp(f, a[0], b[0])), py(lerp(f, a[1], b[1])), true, pp);
                if (a[4] > 0) {
                    double ax = b[4] > 0 ? lerp(f, a[5], b[5]) : a[5] + a[7] * f, ay = b[4] > 0 ? lerp(f, a[6], b[6]) : a[6] + a[8] * f;
                    arrow(m, px(ax), py(ay), Math.atan2(-a[8], a[7]));
                }
                // 夜の暗さ
                MobModels.fill(m, 0, 0, COLS * 32, ROWS * 32, NIGHT);
                m.pop();
                return h;
            }
        };
    }

    private static double lerp(double p, double a, double b) {
        return a + (b - a) * p;
    }

    /** ワールドの x → 窓の中の px(16px = 1 ブロックの座標。描くときに半分に縮める) */
    private static float px(double wx) {
        return (float) ((wx - X0) * 16);
    }

    private static float py(double wy) {
        return (float) ((TOP + 1 - wy) * 16);
    }

    /** 矢(arrow.png の横の絵 16×5 を、長さ 0.9・高さ 0.28 ブロックで、進む向きに傾けて) */
    private static void arrow(MatrixStack m, float cx, float cy, double angle) {
        PreviewScene.flat();
        mc().getTextureManager().bindTexture(ARROW);
        m.push();
        m.translate(cx, cy, 300);
        m.multiply(net.minecraft.client.util.math.Vector3f.POSITIVE_Z.getRadialQuaternion((float) angle));
        Matrix4f mat = m.peek().getModel();
        float hl = 0.45F * 16, hh = 0.14F * 16;
        Tessellator ts = Tessellator.getInstance();
        BufferBuilder bb = ts.getBuffer();
        bb.begin(GL11.GL_QUADS, VertexFormats.POSITION_TEXTURE);
        // 絵の左が羽、右が矢じり
        bb.vertex(mat, -hl, -hh, 0).texture(0, 0).next();
        bb.vertex(mat, -hl, hh, 0).texture(0, 5 / 32F).next();
        bb.vertex(mat, hl, hh, 0).texture(16 / 32F, 5 / 32F).next();
        bb.vertex(mat, hl, -hh, 0).texture(16 / 32F, 0).next();
        ts.draw();
        m.pop();
        RenderSystem.enableCull();
    }
}
