package dev.acedia.mcsrpractice.gui.ui;

import dev.acedia.mcsrpractice.Lang;
import static dev.acedia.mcsrpractice.gui.ui.PreviewScene.clamp;
import static dev.acedia.mcsrpractice.gui.ui.PreviewScene.span;
import static dev.acedia.mcsrpractice.gui.ui.PreviewScene.argb;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.acedia.mcsrpractice.config.PracticeConfig;
import dev.acedia.mcsrpractice.gui.ui.MobModels.Who;
import dev.acedia.mcsrpractice.gui.ui.UiModel.Preview;
import dev.acedia.mcsrpractice.state.BoatEye;
import dev.acedia.mcsrpractice.state.IconHud;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawableHelper;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.DiffuseLighting;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.model.BoatEntityModel;
import net.minecraft.client.texture.SpriteAtlasTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.util.math.Vector3f;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.text.LiteralText;
import net.minecraft.text.MutableText;
import net.minecraft.text.TranslatableText;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;

/**
 * Boat Ninja の見本。ボート測量は横から見た場面(岸・水・ボートに座る人・飛んでいくエンダーアイ)と、
 * その下に大きく描いたホットバーの左のボートのアイコン(IconHud.drawBoat と同じ縁の色・上の数字・下のゲージ・✔)。
 * アイの飛び方は EyeOfEnderEntity.tick と同じ形で、12 ブロック先・8 ブロック上を見本の右上に縮めて描く。
 * 精密角度は AnglePreview(F3 を開いた一人称の画面の左上の切り抜き)。
 */
final class BoatPreviews {
    private BoatPreviews() {
    }

    private static final int COLS = 8, ROWS = 6;
    private static final int W = COLS * 16, H = ROWS * 16;
    /** 水面と岸の高さ・場面の下端(その下はアイコンの帯) */
    private static final int SURFACE = 44, SCENE_H = 56;
    /** アイコンの帯での大きさ */
    private static final float ICON_SCALE = 1.75F;

    private static final ItemStack BOAT = new ItemStack(Items.OAK_BOAT);
    private static final ItemStack EYE_STACK = new ItemStack(Items.ENDER_EYE);
    private static final ItemStack EYE = new ItemStack(Items.ENDER_EYE);
    private static final Identifier GRASS = id("block/grass_block_side");
    private static final Identifier EYE_ITEM = id("item/ender_eye");
    private static final Identifier BOAT_TEX = id("textures/entity/boat/oak.png");
    /** StateRenderer と同じ答えの線の色 */
    private static final int[] ANSWER = {80, 230, 255};
    private static final BoatEntityModel BOAT_MODEL = new BoatEntityModel();

    private static MinecraftClient mc() {
        return MinecraftClient.getInstance();
    }

    private static Identifier id(String path) {
        return new Identifier("minecraft", path);
    }

    private static long at(long period) {
        return PreviewAnims.now() % period;
    }

    // ------------------------------------------------------------ アイの飛び方

    /**
     * アイの {前へ進んだ距離, 上がった高さ}(ブロック)。EyeOfEnderEntity.tick と同じ計算:
     * 目標は 12 ブロック先・8 ブロック上。横の速さは目標までの距離へ 0.0025 ずつ近づき、縦は 1 へ 0.015 ずつ近づく。
     * 目標まで 1 ブロック未満では 0.8 倍。80 tick(4 秒)で消える
     */
    private static double[] eyeFlight(double ticks) {
        double x = 0, y = 0, vx = 0, vy = 0;
        int whole = (int) Math.floor(ticks);
        double px = 0, py = 0;
        for (int i = 0; i <= whole; i++) {
            px = x;
            py = y;
            double d = x + vx, e = y + vy;
            double g = Math.abs(vx);
            double h = 12 - d;
            double j = Math.abs(h);
            double l = g + 0.0025 * (j - g);
            double mm = vy;
            if (j < 1) {
                l *= 0.8;
                mm *= 0.8;
            }
            int n = y < 8 ? 1 : -1;
            vx = Math.signum(h) * l;
            vy = mm + (n - mm) * 0.015;
            x = d;
            y = e;
        }
        double f = ticks - whole;
        return new double[]{px + (x - px) * f, py + (y - py) * f};
    }

    /** 12 ブロック先・8 ブロック上を、見本では何 px にするか(どこから投げても飛ぶ距離をそろえる) */
    private static final float EYE_DX = 44, EYE_DY = 14;

    /** 投げてから ms 後のアイの見本上の位置。(x0, y0) から右上へ、実際の形のまま縮めて */
    private static float[] eyeAt(long ms, float x0, float y0) {
        double[] fl = eyeFlight(Math.min(ms, FLIGHT) / 50.0);
        return new float[]{(float) (x0 + fl[0] / 12 * EYE_DX), (float) (y0 - fl[1] / 8 * EYE_DY)};
    }

    // ------------------------------------------------------------ 場面

    private static void sprite(MatrixStack m, Identifier id, float x, float y, float w, float h, int tint, float alpha) {
        PreviewScene.flat();
        mc().getTextureManager().bindTexture(SpriteAtlasTexture.BLOCK_ATLAS_TEX);
        RenderSystem.color4f(((tint >> 16) & 255) / 255.0F, ((tint >> 8) & 255) / 255.0F, (tint & 255) / 255.0F, alpha);
        RenderSystem.disableAlphaTest();
        m.push();
        m.translate(x, y, 0);
        m.scale(w / 16.0F, h / 16.0F, 1);
        DrawableHelper.drawSprite(m, 0, 0, 0, 16, 16, mc().getSpriteAtlas(SpriteAtlasTexture.BLOCK_ATLAS_TEX).apply(id));
        m.pop();
        RenderSystem.enableAlphaTest();
        RenderSystem.color4f(1, 1, 1, 1);
    }

    /** 草の地面(上の面が SURFACE) */
    private static void ground(MatrixStack m) {
        for (int c = 0; c < COLS; c++) {
            sprite(m, GRASS, c * 16, SURFACE, 16, 16, 0xFFFFFF, 1);
        }
    }

    /** 横から見たボート(BoatEntityModel の胴体。櫂は描かない)。cx は中心、y は地面 */
    private static void boat(MatrixStack m, float cx, float y) {
        VertexConsumerProvider.Immediate v = mc().getBufferBuilders().getEntityVertexConsumers();
        v.draw();
        m.push();
        try {
            m.translate(cx, y, 150);
            m.scale(16, 16, -16);
            m.translate(0, -0.375 + 0.17, 0);
            m.multiply(Vector3f.POSITIVE_Y.getDegreesQuaternion(90));
            m.scale(-1, 1, 1);
            m.multiply(Vector3f.POSITIVE_Y.getDegreesQuaternion(90));
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
            DiffuseLighting.disableGuiDepthLighting();
            VertexConsumer vc = v.getBuffer(BOAT_MODEL.getLayer(BOAT_TEX));
            int i = 0;
            for (ModelPart part : BOAT_MODEL.getParts()) {
                if (i++ < 5) {
                    part.render(m, vc, 0xF000F0, OverlayTexture.DEFAULT_UV);
                }
            }
            v.draw();
        } finally {
            m.pop();
            PreviewScene.flat();
        }
    }

    /** 人(右向き)。riding ならボートに座る。throwP は腕を振る進み具合(0〜1、範囲外なら振らない) */
    private static void person(MatrixStack m, float x, float feet, boolean riding, double throwP, boolean walking, double sec) {
        person(m, x, feet, riding, throwP, walking, sec, 0);
    }

    /** head は頭の上下の向き(ラジアン、正で下を向く) */
    private static void person(MatrixStack m, float x, float feet, boolean riding, double throwP, boolean walking, double sec, double head) {
        person(m, x, feet, riding, throwP, walking, sec, head, 0);
    }

    /** yaw は頭の左右の向き(ラジアン。角度の見本で見回す) */
    private static void person(MatrixStack m, float x, float feet, boolean riding, double throwP, boolean walking, double sec, double head, double yaw) {
        MobModels.Pose p = MobModels.pose();
        if (walking) {
            p.walk(sec * 1.8);
        } else {
            p.still();
        }
        double arm = throwP > 0 && throwP < 1 ? -Math.PI / 10 - Math.sin(Math.sqrt(throwP) * Math.PI) * 1.6 : -Math.PI / 10;
        p.holdRight(EYE).right(arm).left(0).riding(riding).head(head).headYaw(yaw);
        MobModels.biped(m, Who.PLAYER, x, feet, true, p);
    }

    /** アイが飛んでいる時間(EyeOfEnderEntity: 80 tick で消える) */
    private static final long FLIGHT = 4000;
    /** 割れたときの粒の広がり(px/ブロック)。見本の幅に入るよう人より小さく */
    private static final float SHATTER_SCALE = 6;

    /**
     * 頭の向き: 投げる前に一度下を向き(DOWN)、投げたらアイの方を見続ける。アイが消えたら前に戻す。
     * throwAt は投げた時刻、(sx, sy) はアイを投げ出した位置、(hx, hy) は目の位置
     */
    private static double gaze(long t, long throwAt, float sx, float sy, float hx, float hy) {
        return gaze(t, throwAt, sx, sy, hx, hy, FLIGHT);
    }

    /** life はアイが消えるまでの時間(アイが割れるまでの時間の見本で伸ばす) */
    private static double gaze(long t, long throwAt, float sx, float sy, float hx, float hy, long life) {
        final double down = 0.75;
        if (t < throwAt) {
            return down * span(t, throwAt - 700, throwAt - 350);
        }
        long u = t - throwAt;
        if (u >= life) {
            float[] e = eyeAt(FLIGHT, sx, sy);
            double last = Math.atan2(e[1] - hy, e[0] - hx);
            return last * (1 - span(u, life + 300, life + 700));
        }
        float[] e = eyeAt(u, sx, sy);
        double look = Math.atan2(e[1] - hy, Math.max(4, e[0] - hx));
        double k = span(u, 0, 200);
        return down + (look - down) * k;
    }

    /** 0〜1 の決まった乱数(i 番目の粒、何番目の値か) */
    private static double rnd(int i, int k) {
        long h = (i * 0x9E3779B97F4A7C15L) ^ (k * 0xC2B2AE3D27D4EB4FL);
        h ^= h >>> 31;
        h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 29;
        return ((h >>> 11) & ((1L << 40) - 1)) / (double) (1L << 40);
    }

    /** 正規分布の決まった乱数 */
    private static double gauss(int i, int k) {
        double a = Math.max(1e-9, rnd(i, k)), b = rnd(i, k + 1);
        return Math.sqrt(-2 * Math.log(a)) * Math.cos(2 * Math.PI * b);
    }

    /**
     * アイが割れたとき(WorldRenderer の world event 2003 と同じ形): アイのかけら 8 個が跳ねて落ち、
     * 紫のポータルの粒が水平の輪に広がりながら上から降りてくる。横から見るので輪は横に広がる線になる。
     * 見本では粒の輪を半径 1 ブロック(人と同じ 16px/ブロック)に縮め、1 秒で消す(ゲームでは半径 5 ブロック・2〜2.5 秒)。
     * ms は割れてからの時間
     */
    private static void shatter(MatrixStack m, float cx, float cy, long ms) {
        double ticks = ms / 50.0;
        float s = SHATTER_SCALE;
        PreviewScene.flat();
        // 紫のポータルの粒は出さない(かけらだけ)
        // かけら: 横 gauss*0.15、上 0〜0.2 ブロック/tick で飛び、重力 0.04 と空気抵抗 0.98。寿命 4/(0.1〜1.0) tick
        net.minecraft.client.texture.Sprite sp = mc().getSpriteAtlas(SpriteAtlasTexture.BLOCK_ATLAS_TEX).apply(EYE_ITEM);
        mc().getTextureManager().bindTexture(SpriteAtlasTexture.BLOCK_ATLAS_TEX);
        for (int i = 0; i < 8; i++) {
            int life = (int) (4 / (rnd(i, 10) * 0.9 + 0.1));
            if (ticks >= life) {
                continue;
            }
            double vx = gauss(i, 11) * 0.15, vy = rnd(i, 13) * 0.2, x = 0, y = 0;
            for (int k = 0; k < (int) ticks; k++) {
                x += vx;
                y += vy;
                vy -= 0.04;
                vx *= 0.98;
                vy *= 0.98;
            }
            // かけらは絵の 4×4 の 1 マス(CrackParticle と同じく絵の一部を切り出す)
            float u0 = (float) (rnd(i, 15) * 12), v0 = (float) (rnd(i, 16) * 12);
            float px = (float) (cx + x * s * 0.5F), py = (float) (cy - y * s); // 飛び散る距離を半分に。横はさらに半分
            float size = 3;
            quad(m, px - size / 2, py - size / 2, size, sp.getFrameU(u0), sp.getFrameV(v0), sp.getFrameU(u0 + 4), sp.getFrameV(v0 + 4));
        }
    }

    /** 張り付けた絵の一部を四角に描く */
    private static void quad(MatrixStack m, float x, float y, float size, float u0, float v0, float u1, float v1) {
        net.minecraft.util.math.Matrix4f mat = m.peek().getModel();
        net.minecraft.client.render.BufferBuilder b = net.minecraft.client.render.Tessellator.getInstance().getBuffer();
        RenderSystem.enableTexture();
        RenderSystem.color4f(1, 1, 1, 1);
        b.begin(7, net.minecraft.client.render.VertexFormats.POSITION_TEXTURE);
        float z = 320;
        b.vertex(mat, x, y + size, z).texture(u0, v1).next();
        b.vertex(mat, x + size, y + size, z).texture(u1, v1).next();
        b.vertex(mat, x + size, y, z).texture(u1, v0).next();
        b.vertex(mat, x, y, z).texture(u0, v0).next();
        b.end();
        net.minecraft.client.render.BufferRenderer.draw(b);
    }

    /** ボートに乗っている人の足元(座っている高さ) */
    private static float seatFeet() {
        return SURFACE + 0.45F * 16 - 4;
    }

    /** アイ(大きめ)と、同期の色の枠 */
    private static void eye(MatrixStack m, float[] pos, int[] outline) {
        float size = 9;
        PreviewScene.flat();
        mc().getTextureManager().bindTexture(SpriteAtlasTexture.BLOCK_ATLAS_TEX);
        m.push();
        m.translate(pos[0] - size / 2, pos[1] - size / 2, 300);
        m.scale(size / 16, size / 16, 1);
        DrawableHelper.drawSprite(m, 0, 0, 0, 16, 16, mc().getSpriteAtlas(SpriteAtlasTexture.BLOCK_ATLAS_TEX).apply(EYE_ITEM));
        m.pop();
        if (outline != null) {
            int c = argb(outline);
            float h = size / 2 + 2, t = 1.2F;
            MobModels.fill(m, pos[0] - h, pos[1] - h, pos[0] + h, pos[1] - h + t, c);
            MobModels.fill(m, pos[0] - h, pos[1] + h - t, pos[0] + h, pos[1] + h, c);
            MobModels.fill(m, pos[0] - h, pos[1] - h, pos[0] - h + t, pos[1] + h, c);
            MobModels.fill(m, pos[0] + h - t, pos[1] - h, pos[0] + h, pos[1] + h, c);
        }
    }

    /** F3+C の後のチャット(DebugHud の debugWarn: 黄色の太字の「[デバッグ]:」+ 本文)。見本の幅に入るよう半分の大きさ */
    private static void chat(MatrixStack m, long since) {
        if (since < 0 || since > 2500) {
            return;
        }
        MutableText text = new LiteralText("").append(new TranslatableText("debug.prefix").formatted(Formatting.YELLOW, Formatting.BOLD))
                .append(" ").append(new TranslatableText("debug.copy_location.message"));
        TextRenderer tr = mc().textRenderer;
        PreviewScene.flat();
        m.push();
        m.translate(3, 3, 400);
        m.scale(0.5F, 0.5F, 1);
        DrawableHelper.fill(m, -2, -1, tr.getWidth(text) + 2, 9, 0x80000000);
        tr.drawWithShadow(m, text, 0, 0, 0xFFFFFF);
        m.pop();
    }

    /**
     * 下の帯に、ホットバーの左のボートのアイコンを大きく(IconHud.drawBoat と同じ: 縁の色、上の数字、F3+C の後の ✔)。
     * color が null ならアイコンを出さない(表示する条件の外)
     */
    private static void icon(MatrixStack m, ItemStack item, int[] color, String number, int numberColor, boolean check) {
        PreviewScene.flat();
        DrawableHelper.fill(m, 0, SCENE_H, W, H, 0xFF1A1D22);
        if (color == null) {
            return;
        }
        float ix = W / 2.0F - 8 * ICON_SCALE, iy = SCENE_H + 8;
        OmniScene.gui(m, () -> {
            RenderSystem.pushMatrix();
            try {
                RenderSystem.translatef(ix, iy, 0);
                RenderSystem.scalef(ICON_SCALE, ICON_SCALE, 1);
                MatrixStack ms = new MatrixStack();
                IconHud.itemWithRing(mc(), item, 0, 0, argb(color));
                if (check) {
                    ms.push();
                    ms.translate(0, 0, 300);
                    mc().textRenderer.drawWithShadow(ms, "✔", 10, 8, 0x60FF60);
                    ms.pop();
                }
                if (number != null) {
                    IconHud.number(ms, mc().textRenderer, number, 0, 0, numberColor);
                }
            } finally {
                RenderSystem.popMatrix();
            }
        });
    }

    // ------------------------------------------------------------ ① 精密角度

    /** F3 を開いた一人称の画面の左上の切り抜き(案 A、AnglePreview) */
    static Preview angle() {
        return AnglePreview.preview();
    }

    // ------------------------------------------------------------ ② ボート測量

    /** 陸に置いたボートの位置と、降りたときに立つ位置 */
    private static final float STAND_X = 24;
    /** 立っている人の目の高さ(足元から。1.62 ブロック)と、アイを投げ出す高さ */
    private static final float EYE_H = 1.62F * 16, HAND_H = 14;

    /** 投げたアイ(飛んでいる間)と、消えるときに割れる様子 */
    private static void thrown(MatrixStack m, long t, long throwAt, float sx, float sy, int[] outline) {
        thrown(m, t, throwAt, sx, sy, outline, FLIGHT);
    }

    /** life はアイが消えるまでの時間。飛び終わった後は、行き先の近くでゆっくり上下に浮く */
    private static void thrown(MatrixStack m, long t, long throwAt, float sx, float sy, int[] outline, long life) {
        if (t < throwAt) {
            return;
        }
        long u = t - throwAt;
        if (u < life) {
            float[] e = eyeAt(u, sx, sy);
            if (u > FLIGHT) {
                e = new float[]{e[0], e[1] + (float) Math.sin((u - FLIGHT) / 1000.0 * Math.PI) * 1.2F};
            }
            eye(m, e, outline);
        } else if (u < life + 2000) {
            float[] e = eyeAt(FLIGHT, sx, sy);
            shatter(m, e[0], e[1], u - life);
        }
    }

    /** 投げてから、アイが見えている間(上に補正の回数) */
    private static boolean flying(long t, long throwAt) {
        return t >= throwAt + 600 && t < throwAt + FLIGHT;
    }

    /** 歩く速さ(px/秒)。見本の幅に入るようにゆっくり */
    private static final float WALK_PX = 4.317F * 16 * 0.3F;

    /** 人の位置: 区間 [from, to) を歩く。walks は {始め, 終わり} の組 */
    private static float walkX(long t, float x0, long[][] walks) {
        double d = 0;
        for (long[] wk : walks) {
            d += Math.max(0, Math.min(t, wk[1]) - wk[0]) / 1000.0 * WALK_PX;
        }
        return (float) (x0 + d);
    }

    private static boolean walkingAt(long t, long[][] walks) {
        for (long[] wk : walks) {
            if (t >= wk[0] && t < wk[1]) {
                return true;
            }
        }
        return false;
    }

    /** 腕を振る進み具合(投げる前後 150ms)。投げていなければ -1 */
    private static double arm(long t, long... throwsAt) {
        for (long ta : throwsAt) {
            if (t >= ta - 150 && t < ta + 150) {
                return span(t, ta - 150, ta + 150);
            }
        }
        return -1;
    }

    /**
     * 下の帯に、ホットバーの左のアイコンを大きく(IconHud.renderStrip と同じ並び)。
     * エンダーアイ、boat ならその右下に小さいボート、右の列の上に鉄ブーツ(同期)・下にコンパス(角度)の縁の色、
     * 上に補正回数、下に特定率。null のものは出さない
     */
    private static void hud(MatrixStack m, boolean boat, Boolean boots, Boolean compass, String above, String below) {
        hud(m, boat, boots, compass, above, below, false);
    }

    /** belowGray: 下の数字を灰色に(同期がとれていない間の特定率) */
    private static void hud(MatrixStack m, boolean boat, Boolean boots, Boolean compass, String above, String below, boolean belowGray) {
        PreviewScene.flat();
        DrawableHelper.fill(m, 0, SCENE_H, W, H, 0xFF1A1D22);
        boolean column = boots != null || compass != null;
        // 下に文字があるときは、見切れないように上へ
        float ix = W / 2.0F - (column ? 12.5F : 8) * ICON_SCALE, iy = SCENE_H + (below != null ? 2 : 8);
        OmniScene.gui(m, () -> {
            RenderSystem.pushMatrix();
            try {
                RenderSystem.translatef(ix, iy, 0);
                RenderSystem.scalef(ICON_SCALE, ICON_SCALE, 1);
                MatrixStack ms = new MatrixStack();
                mc().getItemRenderer().renderGuiItemIcon(EYE_STACK, 0, 0);
                if (boat) {
                    IconHud.small(mc(), BOAT, 8, 8);
                }
                if (boots != null) {
                    IconHud.badge(mc(), BOOTS, 17, 0, boots);
                }
                if (compass != null) {
                    IconHud.badge(mc(), COMPASS, 17, 8, compass);
                }
                if (above != null) {
                    IconHud.number(ms, mc().textRenderer, above, 0, 0, 0xFFFFFF);
                }
                if (below != null) {
                    IconHud.under(ms, mc().textRenderer, below, 0, 0, belowGray ? 0x808080 : 0xFFFFFF);
                }
            } finally {
                RenderSystem.popMatrix();
            }
        });
    }

    private static final ItemStack BOOTS = new ItemStack(Items.IRON_BOOTS);
    private static final ItemStack COMPASS = new ItemStack(Items.COMPASS);

    /** 人の頭の上に小さく文字(補正回数を数える様子) */
    private static void overHead(MatrixStack m, float x, float feet, String s) {
        TextRenderer tr = mc().textRenderer;
        PreviewScene.flat();
        m.push();
        m.translate(x, feet - 36, 400);
        m.scale(0.75F, 0.75F, 1);
        tr.drawWithShadow(m, s, -tr.getWidth(s) / 2.0F, 0, 0xFFFFFF);
        m.pop();
    }

    // ------------------------------------------------------------ 同期

    /**
     * 左から右へ歩く(鉄ブーツ赤)→ 立ち止まる。止まる直前の小さな動きは、位置が 0.03 ブロック以上動いたときか 20 tick ごとにしか
     * サーバーへ送られない(ClientPlayerEntity.sendMovementPackets)ので、最大 1 秒は赤のまま → 緑 → アイを投げて F3+C で測る
     */
    static Preview sync() {
        return (dh, m, x, y, w) -> {
            long t = at(10000L);
            final long[][] walks = {{600, 1800}};
            final long sent = 2800, throwAt = 3600, measure = throwAt + 2800;
            final float x0 = 10;
            try (PreviewScene s = new PreviewScene(w)) {
                int height = s.window(m, x, y, COLS, ROWS, PreviewScene.Sky.OVERWORLD);
                ground(m);
                boolean walking = walkingAt(t, walks);
                float px = walkX(t, x0, walks);
                float sx = px + 4, sy = SURFACE - HAND_H;
                double head = gaze(t, throwAt, sx, sy, px, SURFACE - EYE_H);
                person(m, px, SURFACE, false, arm(t, throwAt), walking, t / 1000.0, head, 0);
                thrown(m, t, throwAt, walkX(throwAt, x0, walks) + 4, sy, null);
                chat(m, t - measure);
                boolean red = walking || (t >= walks[0][1] && t < sent);
                hud(m, false, !red, null, null, null);
                return height;
            }
        };
    }

    // ------------------------------------------------------------ 角度(ボート測量)

    /**
     * 左から右へ歩く(コンパス赤)→ 置く場所を見て、前の地面にボートを置く → 乗る(乗った瞬間に緑)→ 降りる → アイを投げて F3+C で測る
     */
    static Preview boatAngle() {
        return (dh, m, x, y, w) -> {
            long t = at(12000L);
            final long[][] walks = {{400, 1400}};
            final long place = 2100, mount = 2900, dismount = 4100, throwAt = 5100, measure = throwAt + 2800;
            final float x0 = 8;
            try (PreviewScene s = new PreviewScene(w)) {
                int height = s.window(m, x, y, COLS, ROWS, PreviewScene.Sky.OVERWORLD);
                ground(m);
                float stop = walkX(walks[0][1], x0, walks);
                float boatX = stop + 18, standX = boatX + 16;
                if (t >= place) {
                    boat(m, boatX, SURFACE);
                }
                boolean riding = t >= mount && t < dismount;
                boolean walking = walkingAt(t, walks);
                float px = riding ? boatX - 2 : t >= dismount ? standX : walkX(t, x0, walks);
                float feet = riding ? seatFeet() : SURFACE;
                float sx = standX + 4, sy = SURFACE - HAND_H;
                double head;
                if (t >= dismount) {
                    head = gaze(t, throwAt, sx, sy, standX, SURFACE - EYE_H);
                } else if (!riding) {
                    // ボートを置く前から、置く場所(前の地面)を見る
                    double atBoat = Math.atan2(EYE_H, boatX - stop);
                    // 置いてから乗り込むまで(ボートを右クリックするので)ボートを見たまま
                    head = atBoat * span(t, place - 600, place - 300);
                } else {
                    head = 0;
                }
                person(m, px, feet, riding, arm(t, throwAt, place), walking, t / 1000.0, head, 0);
                thrown(m, t, throwAt, sx, sy, null);
                chat(m, t - measure);
                hud(m, true, null, t >= mount, null, null);
                return height;
            }
        };
    }

    // ------------------------------------------------------------ 要塞の特定率

    /**
     * 1 投目(55%)を投げて F3+C → アイが割れた後に横へ歩く(2 投目の確率が段階的に上がる。同期がとれていないので灰色)
     * → 止まって位置が届くと(最大 1 秒)白の「55%→98%」→ 2 投目を投げて F3+C → アイが消えたら「98%」だけ
     */
    static Preview certainty() {
        return (dh, m, x, y, w) -> {
            long t = at(15600L);
            // 画面の左から歩いて出てくる(1 つ目の数字は灰色)→ 止まって位置が届くと白 → 投げる
            final long[][] walks = {{200, 1600}, {7800, 9200}};
            final long throw1 = walks[0][1] + 1600, measure1 = throw1 + 2800;
            final long throw2 = walks[1][1] + 1600, measure2 = throw2 + 2800;
            final float x0 = -12;
            try (PreviewScene s = new PreviewScene(w)) {
                int height = s.window(m, x, y, COLS, ROWS, PreviewScene.Sky.OVERWORLD);
                ground(m);
                boolean walking = walkingAt(t, walks);
                float px = walkX(t, x0, walks);
                long near = t >= throw2 - 900 ? throw2 : throw1;
                float sx = walkX(near, x0, walks) + 4, sy = SURFACE - HAND_H;
                double head = gaze(t, near, sx, sy, px, SURFACE - EYE_H);
                person(m, px, SURFACE, false, arm(t, throw1, throw2), walking, t / 1000.0, head, 0);
                thrown(m, t, throw1, walkX(throw1, x0, walks) + 4, sy, null);
                thrown(m, t, throw2, walkX(throw2, x0, walks) + 4, sy, null);
                chat(m, t >= measure2 ? t - measure2 : t - measure1);
                String second = null;
                if (t >= walks[1][0]) {
                    // 計算は 5 tick ごとなので、2 投目の数字は段々に上がる
                    double prog = Math.min(1, (t - walks[1][0]) / (double) (walks[1][1] - walks[1][0]));
                    second = (55 + (int) Math.round(43 * Math.floor(prog * 6) / 6.0)) + "%";
                }
                boolean gray1 = t < walks[0][1] + 1000;
                boolean gray2 = t < walks[1][1] + 1000;
                final String sec = second;
                boolean finished = t >= throw2 + FLIGHT;
                hudCertainty(m, finished ? sec : "55%", finished ? null : sec, gray1, gray2);
                return height;
            }
        };
    }

    /** 特定率の見本の下の帯: エンダーアイと、その下の数字だけ */
    private static void hudCertainty(MatrixStack m, String first, String second, boolean gray1, boolean gray2) {
        PreviewScene.flat();
        DrawableHelper.fill(m, 0, SCENE_H, W, H, 0xFF1A1D22);
        float ix = W / 2.0F - 8 * ICON_SCALE, iy = SCENE_H + 2;
        OmniScene.gui(m, () -> {
            RenderSystem.pushMatrix();
            try {
                RenderSystem.translatef(ix, iy, 0);
                RenderSystem.scalef(ICON_SCALE, ICON_SCALE, 1);
                mc().getItemRenderer().renderGuiItemIcon(EYE_STACK, 0, 0);
                IconHud.certaintyLabel(new MatrixStack(), mc().textRenderer, first, second, gray1, gray2, 0, 0);
            } finally {
                RenderSystem.popMatrix();
            }
        });
    }

    // ------------------------------------------------------------ 補正回数(ボート測量)

    /**
     * アイを投げる → アイが上がりきったら(約 2.35 秒 = 47 tick)アイの上に +3 → アイを見ながら F3+C
     * → Ninjabrain Bot の補正キーを 3 回押す(頭の上に +1、+2、+3)。
     * アイが消えた後も、F3+C で測ったときの回数を残す
     */
    static Preview correction() {
        return (dh, m, x, y, w) -> {
            long t = at(8700L); // 最後の待ち時間を半分に
            final long throwAt = 800, risen = throwAt + 2350, measure = throwAt + 2700;
            final long[] presses = {measure + 500, measure + 900, measure + 1300};
            final float px = 24;
            try (PreviewScene s = new PreviewScene(w)) {
                int height = s.window(m, x, y, COLS, ROWS, PreviewScene.Sky.OVERWORLD);
                ground(m);
                float sx = px + 4, sy = SURFACE - HAND_H;
                double head = gaze(t, throwAt, sx, sy, px, SURFACE - EYE_H);
                person(m, px, SURFACE, false, arm(t, throwAt), false, 0, head, 0);
                thrown(m, t, throwAt, sx, sy, null);
                chat(m, t - measure);
                int count = 0;
                for (long pr : presses) {
                    if (t >= pr) {
                        count++;
                    }
                }
                if (count > 0 && t < presses[2] + 1500) {
                    overHead(m, px, SURFACE, "+" + count);
                }
                hud(m, true, null, null, t >= risen ? "+3" : null, null);
                return height;
            }
        };
    }
    // ------------------------------------------------------------ アイが割れるまでの時間

    /**
     * アイを投げて F3+C で測る。アイは飛び終わった後、行き先の近くで浮いたまま、設定した秒数(PracticeConfig.eyeLifetimeSeconds)で割れる。
     * 下の帯に、投げてからの秒数を出す
     */
    private static long lifeShown = -1, lifeStart;

    static Preview eyeLife() {
        return (dh, m, x, y, w) -> {
            long life = PracticeConfig.eyeLifetimeSeconds() * 1000L;
            final long throwAt = 800, measure = throwAt + 2800;
            // 秒数を変えたら最初から
            if (life != lifeShown) {
                lifeShown = life;
                lifeStart = PreviewAnims.now();
            }
            long t = (PreviewAnims.now() - lifeStart) % (throwAt + life + 2200);
            final float px = 24;
            try (PreviewScene s = new PreviewScene(w)) {
                int height = s.window(m, x, y, COLS, ROWS, PreviewScene.Sky.OVERWORLD);
                ground(m);
                float sx = px + 4, sy = SURFACE - HAND_H;
                double head = gaze(t, throwAt, sx, sy, px, SURFACE - EYE_H, life);
                person(m, px, SURFACE, false, arm(t, throwAt), false, 0, head, 0);
                thrown(m, t, throwAt, sx, sy, null, life);
                chat(m, t - measure);
                PreviewScene.flat();
                DrawableHelper.fill(m, 0, SCENE_H, W, H, 0xFF1A1D22);
                if (t >= throwAt) {
                    double sec = Math.min(t - throwAt, life) / 1000.0;
                    String label = Lang.t("%s秒", Lang.f1(sec));
                    TextRenderer tr = mc().textRenderer;
                    m.push();
                    m.translate(W / 2.0F, SCENE_H + 14, 400);
                    m.scale(1.5F, 1.5F, 1);
                    tr.drawWithShadow(m, label, -tr.getWidth(label) / 2.0F, 0, 0xFFFFFF);
                    m.pop();
                }
                return height;
            }
        };
    }
}
