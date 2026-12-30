package dev.acedia.mcsrpractice.state;

import dev.acedia.mcsrpractice.Lang;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.acedia.mcsrpractice.analysis.AttackTracker;
import dev.acedia.mcsrpractice.analysis.BreakTracker;
import dev.acedia.mcsrpractice.analysis.PiglinMonitor;
import dev.acedia.mcsrpractice.analysis.SilverfishFinder;
import dev.acedia.mcsrpractice.analysis.SpawnerMonitor;
import dev.acedia.mcsrpractice.config.PracticeConfig;
import dev.acedia.mcsrpractice.record.RunRecorder;
import dev.acedia.mcsrpractice.config.PracticeConfig.DisplayLevel;
import dev.acedia.mcsrpractice.mixin.InGameHudAccessor;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawableHelper;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.Identifier;
import net.minecraft.world.World;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.opengl.GL11;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

/**
 * アイコン表示。画面の中央には何も置かない。四角い枠は使わず、アイコンの形に沿った縁取りで色を付ける。
 * - ホットバーの左: ボート / 同期 / 燃焼 のアイコン列
 * - バニラの体力・満腹度バー: 無敵中のハートの水色の縁、隠し満腹度の金の縁、消耗度の線
 *
 * <pre>
 * 縁取りの描き方: テクスチャの「形(アルファ)」だけを使い、色を一色に置き換えて(GL の texture combine)
 * 上下左右に1ずつずらして4回描き、その上に元のアイコンを描く。
 * バニラのバーは、バニラが描く前(renderStatusBars の最初)に縁だけ描いておき、上にバニラのアイコンが乗る。
 * </pre>
 */
public final class IconHud {
    private static final int SLOT = 18;
    private static final ItemStack BOAT = new ItemStack(Items.OAK_BOAT);
    private static final ItemStack FIRE = new ItemStack(Items.FIRE_CHARGE);
    private static final ItemStack FIST = new ItemStack(Items.WOODEN_SWORD);
    private static final ItemStack SPAWNER = new ItemStack(Items.SPAWNER);
    private static final ItemStack GOLD = new ItemStack(Items.GOLD_INGOT);
    private static final ItemStack CLOCK = new ItemStack(Items.CLOCK);
    private static final ItemStack CHEST = new ItemStack(Items.CHEST);
    /** 無敵中(ノックバックなし)のハートの縁。被弾時のバニラの白い点滅と区別できる色 */
    private static final int SATURATION_RING = 0xFFFFC020;

    private static int fireMax = 1;
    /** 最後に掘っていたブロック(壊した後の CD の間も同じブロックを出す) */
    private static ItemStack lastBreak = ItemStack.EMPTY;

    /**
     * ブロックの採掘時間のアイコン(設定画面の見本からも使う)。block が空なら道具だけを元の大きさで出す。
     * 掘っている間 = 白い縁・残り tick・ゲージ / 壊した後 = 灰色の縁・CD
     */
    public static void breakIcon(MatrixStack m, MinecraftClient mc, TextRenderer tr, ItemStack block, ItemStack tool,
                                 boolean breaking, int ticks, double progress, int x, int y) {
        breakIcon(m, mc, tr, block, tool, breaking, ticks, progress, false, x, y);
    }

    /**
     * paused = 壊した後の CD の間に、照準がブロックから外れている。
     * CD は照準がブロックに当たって攻撃を押している間しか減らない(ClientPlayerInteractionManager.updateBlockBreakingProgress)ので、
     * 掘っていたブロックを灰色にする
     */
    public static void breakIcon(MatrixStack m, MinecraftClient mc, TextRenderer tr, ItemStack block, ItemStack tool,
                                 boolean breaking, int ticks, double progress, boolean paused, int x, int y) {
        int ring = breaking ? 0xFFFFFFFF : 0xFF808080;
        if (block == null || block.isEmpty()) {
            itemWithRing(mc, tool.isEmpty() ? FIST : tool, x, y, ring);
        } else {
            if (paused) {
                faded(mc, block, x, y, ring);
            } else {
                itemWithRing(mc, block, x, y, ring);
            }
            if (!tool.isEmpty()) {
                smallItem(mc, tool, x + 8, y + 8, 0.5F);
            }
        }
        if (breaking) {
            number(m, tr, String.valueOf(ticks), x, y, 0xFFFFFF);
            gauge(m, x, y + 17, progress, 0xFF50E060);
        } else {
            number(m, tr, "CD" + ticks, x, y, 0xA0A0A0);
        }
    }

    /**
     * アイテムを半透明(不透明度 50%)で描く(ブロックの CD が止まっているとき)。
     * ブロックのアイテムは描き方に混ぜ合わせがなく半透明にできないので、アイテムを 1 回だけ画面に出さない枠へ描いて画素を読み、
     * 不透明度を半分にした絵を作っておく(アイテムと画面の倍率ごと)。縁取りも絵に入れる
     * (縁取りはアイテムの形を 1px ずつずらして描くので、半透明のアイテムの下から透けて見えてしまう)
     */
    private static void faded(MinecraftClient mc, ItemStack stack, int x, int y, int ring) {
        Identifier id = fadedTexture(mc, stack, ring);
        if (id == null) {
            return;
        }
        mc.getTextureManager().bindTexture(id);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.color4f(1F, 1F, 1F, 1F);
        DrawableHelper.drawTexture(new MatrixStack(), x - 1, y - 1, 0, 0, 18, 18, 18, 18);
    }

    /** 半透明にするときの不透明度 */
    private static final float FADE_ALPHA = 0.5F;
    private static final Map<String, Identifier> FADED = new HashMap<>();

    private static Identifier fadedTexture(MinecraftClient mc, ItemStack stack, int ring) {
        int scale = Math.max(1, (int) Math.round(mc.getWindow().getScaleFactor()));
        String key = net.minecraft.util.registry.Registry.ITEM.getId(stack.getItem()) + "@" + scale + "@" + Integer.toHexString(ring);
        if (FADED.containsKey(key)) {
            return FADED.get(key);
        }
        Identifier id = null;
        try {
            NativeImage icon = renderIcon(mc, stack, 16 * scale);
            int n = 16 * scale, pad = scale;
            NativeImage img = new NativeImage(n + pad * 2, n + pad * 2, true);
            // 縁の色(ARGB → NativeImage の ABGR)
            int ringAbgr = (ring & 0xFF000000) | ((ring & 255) << 16) | (ring & 0xFF00) | ((ring >> 16) & 255);
            try {
                for (int py = 0; py < n + pad * 2; py++) {
                    for (int px = 0; px < n + pad * 2; px++) {
                        int ix = px - pad, iy = py - pad;
                        int c = inside(icon, ix, iy, n) ? icon.getPixelColor(ix, iy) : 0;
                        if ((c >>> 24) > 0) {
                            int a = Math.round((c >>> 24) * FADE_ALPHA);
                            img.setPixelColor(px, py, (a << 24) | (c & 0xFFFFFF));
                        } else if (opaque(icon, ix - pad, iy, n) || opaque(icon, ix + pad, iy, n)
                                || opaque(icon, ix, iy - pad, n) || opaque(icon, ix, iy + pad, n)) {
                            img.setPixelColor(px, py, ringAbgr); // 形を上下左右に 1px(画面の倍率ぶん)ずらした所 = 縁
                        } else {
                            img.setPixelColor(px, py, 0);
                        }
                    }
                }
            } finally {
                icon.close();
            }
            NativeImageBackedTexture t = new NativeImageBackedTexture(img);
            id = new Identifier("mcsrpractice", "faded/" + key.replace(':', '_').replace('@', '_'));
            mc.getTextureManager().registerTexture(id, t);
            t.setFilter(false, false);
        } catch (Throwable e) {
            System.err.println("[mcsrpractice] faded icon " + key + ": " + e);
        }
        FADED.put(key, id);
        return id;
    }

    private static boolean inside(NativeImage img, int x, int y, int n) {
        return x >= 0 && y >= 0 && x < n && y < n;
    }

    private static boolean opaque(NativeImage img, int x, int y, int n) {
        return inside(img, x, y, n) && (img.getPixelColor(x, y) >>> 24) > 0;
    }

    /** アイテムのアイコンを size × size の画素で描いて読む(背景は透明) */
    private static NativeImage renderIcon(MinecraftClient mc, ItemStack stack, int size) {
        boolean scissor = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
        net.minecraft.client.gl.Framebuffer fb = new net.minecraft.client.gl.Framebuffer(size, size, true, MinecraftClient.IS_SYSTEM_MAC);
        RenderSystem.matrixMode(GL11.GL_PROJECTION);
        RenderSystem.pushMatrix();
        RenderSystem.loadIdentity();
        RenderSystem.ortho(0, 16, 16, 0, 1000, 3000);
        RenderSystem.matrixMode(GL11.GL_MODELVIEW);
        RenderSystem.pushMatrix();
        RenderSystem.loadIdentity();
        RenderSystem.translatef(0, 0, -2000);
        try {
            fb.setClearColor(0F, 0F, 0F, 0F);
            fb.clear(MinecraftClient.IS_SYSTEM_MAC);
            fb.beginWrite(true);
            RenderSystem.enableDepthTest();
            mc.getItemRenderer().renderGuiItemIcon(stack, 0, 0);
            NativeImage img = new NativeImage(size, size, false);
            RenderSystem.bindTexture(fb.colorAttachment);
            img.loadFromTextureImage(0, false);
            img.mirrorVertically();
            return img;
        } finally {
            RenderSystem.matrixMode(GL11.GL_PROJECTION);
            RenderSystem.popMatrix();
            RenderSystem.matrixMode(GL11.GL_MODELVIEW);
            RenderSystem.popMatrix();
            fb.endWrite();
            fb.delete();
            mc.getFramebuffer().beginWrite(true);
            if (scissor) {
                GL11.glEnable(GL11.GL_SCISSOR_TEST);
            }
        }
    }

    /**
     * 採掘のアイコンの右下に出す道具。掘る適性のある道具(ツルハシ・斧・シャベル・クワ・剣・ハサミ)はそのまま、
     * それ以外のアイテムと素手は素手と同じ掘り方なので木の剣(攻撃の素手と同じ)
     */
    static ItemStack breakTool(ItemStack held) {
        net.minecraft.item.Item it = held.getItem();
        if (!held.isEmpty() && (it instanceof net.minecraft.item.MiningToolItem || it instanceof net.minecraft.item.SwordItem
                || it instanceof net.minecraft.item.ShearsItem)) {
            return held;
        }
        return FIST;
    }

    private IconHud() {
    }

    // ------------------------------------------------------------ 縁取り

    private static final int TEXTURE_ENV = 0x2300;
    private static final int TEXTURE_ENV_MODE = 0x2200;
    private static final int TEXTURE_ENV_COLOR = 0x2201;
    private static final int COMBINE = 0x8570;
    private static final int COMBINE_RGB = 0x8571;
    private static final int COMBINE_ALPHA = 0x8572;
    private static final int SOURCE0_RGB = 0x8580;
    private static final int SOURCE0_ALPHA = 0x8588;
    private static final int SOURCE1_ALPHA = 0x8589;
    private static final int OPERAND0_RGB = 0x8590;
    private static final int OPERAND0_ALPHA = 0x8598;
    private static final int OPERAND1_ALPHA = 0x8599;
    private static final int CONSTANT = 0x8576;

    /** 以後の描画を「テクスチャの形 × 一色」にする */
    public static void beginSilhouette(int argb) {
        RenderSystem.activeTexture(0x84C0); // GL_TEXTURE0
        GL11.glTexEnvi(TEXTURE_ENV, TEXTURE_ENV_MODE, COMBINE);
        GL11.glTexEnvi(TEXTURE_ENV, COMBINE_RGB, GL11.GL_REPLACE);
        GL11.glTexEnvi(TEXTURE_ENV, SOURCE0_RGB, CONSTANT);
        GL11.glTexEnvi(TEXTURE_ENV, OPERAND0_RGB, GL11.GL_SRC_COLOR);
        GL11.glTexEnvi(TEXTURE_ENV, COMBINE_ALPHA, GL11.GL_MODULATE);
        GL11.glTexEnvi(TEXTURE_ENV, SOURCE0_ALPHA, GL11.GL_TEXTURE);
        GL11.glTexEnvi(TEXTURE_ENV, OPERAND0_ALPHA, GL11.GL_SRC_ALPHA);
        GL11.glTexEnvi(TEXTURE_ENV, SOURCE1_ALPHA, CONSTANT);
        GL11.glTexEnvi(TEXTURE_ENV, OPERAND1_ALPHA, GL11.GL_SRC_ALPHA);
        GL11.glTexEnvfv(TEXTURE_ENV, TEXTURE_ENV_COLOR, new float[]{
                ((argb >> 16) & 0xFF) / 255.0F, ((argb >> 8) & 0xFF) / 255.0F, (argb & 0xFF) / 255.0F,
                ((argb >>> 24) & 0xFF) / 255.0F});
    }

    /** バニラの描き方(テクスチャ × 色)に戻す */
    public static void endSilhouette() {
        RenderSystem.activeTexture(0x84C0); // GL_TEXTURE0
        GL11.glTexEnvi(TEXTURE_ENV, TEXTURE_ENV_MODE, GL11.GL_MODULATE);
    }

    private static final int[][] RING = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};

    /** アイテムのアイコンを、形に沿った色の縁取り付きで描く */
    public static void itemWithRing(MinecraftClient mc, ItemStack stack, int x, int y, int ringArgb) {
        ringOnly(mc, stack, x, y, ringArgb);
        mc.getItemRenderer().renderGuiItemIcon(stack, x, y);
    }

    /** 縁がゲージの代わりになるときの、減った分の縁の色 */
    public static final int RING_EMPTY = 0xFF505050;

    /**
     * 縁取りをゲージにする(燃焼時間)。縁は減った分を灰色で一周描き、残りの分(level 0〜1)だけ色の縁を重ねる。
     * 残りが減ると、12時の位置から時計回りに色の縁が灰色に変わっていく
     */
    public static void itemWithLevelRing(MinecraftClient mc, ItemStack stack, int x, int y, int ringArgb, double level) {
        double t = Math.max(0.0D, Math.min(1.0D, level));
        ringOnly(mc, stack, x, y, RING_EMPTY);
        if (t > 0.0D) {
            for (double[] r : sectorRects(x + 8.0D, y + 8.0D, x - 1, y - 1, x + 17, y + 17, 1.0D - t)) {
                clipped(r[0], r[1], r[2], r[3], () -> ringOnly(mc, stack, x, y, ringArgb));
            }
        }
        mc.getItemRenderer().renderGuiItemIcon(stack, x, y);
    }

    /**
     * 中心 (cx, cy) から見て、12時から時計回りに測った角度が gone(0〜1 周)以上の所を、横 1px の帯ごとの長方形に分ける。
     * 上下で同じ帯はまとめる
     */
    private static java.util.List<double[]> sectorRects(double cx, double cy, int x1, int y1, int x2, int y2, double gone) {
        java.util.List<double[]> out = new java.util.ArrayList<>();
        double limit = gone * Math.PI * 2.0D;
        java.util.List<double[]> prev = null;
        int prevTop = 0;
        for (int row = y1; row <= y2; row++) {
            java.util.List<double[]> cur = new java.util.ArrayList<>();
            double py = row + 0.5D;
            double start = Double.NaN;
            for (double px = x1; px <= x2 + 1e-9; px += 0.25D) {
                double a = Math.atan2(px + 0.125D - cx, cy - py);
                if (a < 0) {
                    a += Math.PI * 2.0D;
                }
                boolean lit = a >= limit;
                if (lit && Double.isNaN(start)) {
                    start = px;
                } else if (!lit && !Double.isNaN(start)) {
                    cur.add(new double[]{start, px});
                    start = Double.NaN;
                }
            }
            if (!Double.isNaN(start)) {
                cur.add(new double[]{start, x2 + 0.25D});
            }
            boolean same = prev != null && prev.size() == cur.size();
            for (int i = 0; same && i < cur.size(); i++) {
                same = prev.get(i)[0] == cur.get(i)[0] && prev.get(i)[1] == cur.get(i)[1];
            }
            if (!same) {
                if (prev != null) {
                    for (double[] s : prev) {
                        out.add(new double[]{s[0], prevTop, s[1], row});
                    }
                }
                prev = cur;
                prevTop = row;
            }
        }
        if (prev != null) {
            for (double[] s : prev) {
                out.add(new double[]{s[0], prevTop, s[1], y2 + 1});
            }
        }
        return out;
    }

    /**
     * 形に沿った色の縁だけを描く。描いた後にその所の奥行きを消す
     * (ブロックのアイテムは立体なので、ずらした縁の奥行きに本物が隠れて真っ白・灰色に見えていた)
     */
    private static void ringOnly(MinecraftClient mc, ItemStack stack, int x, int y, int ringArgb) {
        beginSilhouette(ringArgb);
        try {
            for (int[] o : RING) {
                mc.getItemRenderer().renderGuiItemIcon(stack, x + o[0], y + o[1]);
            }
        } finally {
            endSilhouette();
        }
        clipped(x - 1, y - 1, x + 17, y + 17, () -> {
            RenderSystem.depthMask(true);
            GL11.glClear(GL11.GL_DEPTH_BUFFER_BIT);
        });
    }

    /** 小さいアイテム(右下に重ねる道具など)。手前に描く */
    public static void smallItem(MinecraftClient mc, ItemStack stack, float x, float y, float scale) {
        clipped(x, y, x + 16 * scale, y + 16 * scale, () -> {
            RenderSystem.depthMask(true);
            GL11.glClear(GL11.GL_DEPTH_BUFFER_BIT);
        });
        RenderSystem.pushMatrix();
        try {
            RenderSystem.translatef(x, y, 0.0F);
            RenderSystem.scalef(scale, scale, 1.0F);
            mc.getItemRenderer().renderGuiItemIcon(stack, 0, 0);
        } finally {
            RenderSystem.popMatrix();
        }
    }

    /** GUI の座標の長方形の中だけに描く(今の行列の拡大・移動を反映。先に切り抜きがあれば重なる所だけ) */
    private static void clipped(double x1, double y1, double x2, double y2, Runnable draw) {
        MinecraftClient mc = MinecraftClient.getInstance();
        java.nio.FloatBuffer mv = org.lwjgl.BufferUtils.createFloatBuffer(16);
        GL11.glGetFloatv(GL11.GL_MODELVIEW_MATRIX, mv);
        double ax = mv.get(0) * x1 + mv.get(4) * y1 + mv.get(12);
        double ay = mv.get(1) * x1 + mv.get(5) * y1 + mv.get(13);
        double bx = mv.get(0) * x2 + mv.get(4) * y2 + mv.get(12);
        double by = mv.get(1) * x2 + mv.get(5) * y2 + mv.get(13);
        double s = mc.getWindow().getScaleFactor();
        int fh = mc.getWindow().getFramebufferHeight();
        int left = (int) Math.floor(Math.min(ax, bx) * s);
        int right = (int) Math.ceil(Math.max(ax, bx) * s);
        int bottom = (int) Math.floor(fh - Math.max(ay, by) * s);
        int top = (int) Math.ceil(fh - Math.min(ay, by) * s);
        boolean had = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
        int[] old = new int[4];
        if (had) {
            java.nio.IntBuffer ib = org.lwjgl.BufferUtils.createIntBuffer(16);
            GL11.glGetIntegerv(GL11.GL_SCISSOR_BOX, ib);
            for (int i = 0; i < 4; i++) {
                old[i] = ib.get(i);
            }
            left = Math.max(left, old[0]);
            bottom = Math.max(bottom, old[1]);
            right = Math.min(right, old[0] + old[2]);
            top = Math.min(top, old[1] + old[3]);
        }
        if (right <= left || top <= bottom) {
            return;
        }
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor(left, bottom, right - left, top - bottom);
        try {
            draw.run();
        } finally {
            if (had) {
                GL11.glScissor(old[0], old[1], old[2], old[3]);
            } else {
                GL11.glDisable(GL11.GL_SCISSOR_TEST);
            }
        }
    }

    /** icons.png の9x9の絵の形で縁取り(この後にバニラが同じ場所へ本物を描く) */
    private static void spriteRing(InGameHud hud, MatrixStack m, int x, int y, int u, int v, int w) {
        for (int[] o : RING) {
            hud.drawTexture(m, x + o[0], y + o[1], u, v, w, 9);
        }
    }

    // ------------------------------------------------------------ ホットバーの左のアイコン列

    public static void renderStrip(MatrixStack m) {
        MinecraftClient mc = MinecraftClient.getInstance();
        ClientPlayerEntity p = mc.player;
        if (p == null || mc.options.hudHidden) {
            return;
        }
        TextRenderer tr = mc.textRenderer;
        int sw = mc.getWindow().getScaledWidth();
        int sh = mc.getWindow().getScaledHeight();
        // オフハンドに物を持っていると、ホットバーの左にスロットが出るのでその分ずらす
        int x = sw / 2 - 91 - 6 - 16 - (p.getOffHandStack().isEmpty() ? 0 : 29);
        // 攻撃の判定の距離をアイコンの下に置くため、ホットバーのアイテムより 4 上
        int y = sh - 23;

        BoatEye b = BoatEye.INSTANCE;
        // 要塞の特定率は、ボート(アイ)のアイコンの下に「1投目→2投目」で出す
        EyeCertainty ec = EyeCertainty.INSTANCE;
        boolean certainty = PracticeConfig.eyeCertainty && ec.visible;
        // エンダーアイのアイコン。下に特定率、上に補正回数。ボート測量なら右下に小さいボート(色なし)。
        // 右の列の上半分に鉄ブーツ(同期)、下半分にコンパス(角度)を、緑 = OK / 赤 = NG の地の色で出す
        boolean shown = b.live != null;
        // 補正回数。アイが見えている間は今の向きでの値。
        // アイが消えたら、最後に F3+C で測ったときの向きでの値を 20 秒残す(次のアイを投げたら消す)。±15 を超えるときは出さない
        Object thrownNow = BoatEye.lastThrow();
        BoatEye.Analysis meas = b.lastMeasurement;
        if (meas != null && b.lastMeasurementMs != corrMeasMs) {
            corrMeasMs = b.lastMeasurementMs;
            if (meas.hasTarget) {
                corrValue = meas.hasVisibleEye ? meas.visibleCorrection : meas.bestCorrection;
                corrThrow = thrownNow;
            }
        }
        Integer corrShown = null;
        if (shown && b.live.hasTarget && b.live.hasVisibleEye) {
            corrShown = b.live.visibleCorrection;
        } else if (corrThrow != null && corrThrow == thrownNow && System.currentTimeMillis() - corrMeasMs < 20000L) {
            corrShown = corrValue;
        }
        boolean correction = PracticeConfig.boatCorrectionShown() && corrShown != null && Math.abs(corrShown) <= 15;
        boolean boots = PracticeConfig.boatSyncCheck && shown && b.syncOk != null;
        boolean compass = PracticeConfig.boatMeasure && PracticeConfig.boatAngleCheck && shown;
        if (shown || certainty || correction) {
            if (boots || compass) {
                x -= 10; // 右の列のぶん左へ(ホットバーに重ならないように)
            }
            mc.getItemRenderer().renderGuiItemIcon(EYE, x, y);
            if (PracticeConfig.boatMeasure && shown) {
                small(mc, BOAT, x + 8, y + 8);
            }
            if (boots) {
                badge(m, mc, IRON_BOOTS, x + 17, y, b.syncOk);
            }
            if (compass) {
                badge(m, mc, COMPASS, x + 17, y + 8, b.angleOk);
            }
            if (correction) {
                number(m, tr, String.format(Locale.ROOT, "%+d", corrShown), x, y, 0xFFFFFF);
            }
            if (certainty) {
                certaintyText(m, tr, ec, x, y);
            }
            x -= SLOT + 4;
        }
        x = drawAnalysis(m, mc, tr, p, x, y);
        Internals in = Internals.INSTANCE;
        if (PracticeConfig.fireMode == DisplayLevel.ICON && in.hasPlayer) {
            if (in.fireTicks > 0) {
                fireMax = Math.max(fireMax, in.fireTicks);
                // 縁取りをゲージにする
                itemWithLevelRing(mc, FIRE, x, y, 0xFFFF7010, in.fireTicks / (double) fireMax);
                number(m, tr, String.valueOf(in.fireTicks), x, y, 0xFFB060); // tick だけ
                x -= SLOT + 4;
            } else {
                fireMax = 1;
            }
        }
    }

    /** ④攻撃・⑤ブロック破壊・スポナー・交易 のアイコン。次に置く x を返す */
    private static int drawAnalysis(MatrixStack m, MinecraftClient mc, TextRenderer tr, ClientPlayerEntity p, int x, int y) {
        // ④ 攻撃: 上 = 溜め具合(%)と、クリティカル ✦・ダッシュ攻撃 »・薙ぎ払い ☽ の印。
        // 下 = 相手までの距離(ブロック。届かなかったら赤)。
        // 縁は当たったら白、届かなかったら赤(上の数字は出さない)
        AttackTracker.Swing sw = PracticeConfig.attackMode == DisplayLevel.ICON ? AttackTracker.INSTANCE.recent() : null;
        if (sw != null) {
            ItemStack held = p.getMainHandStack();
            x -= attackIcon(m, mc, tr, held, sw.hit, sw.charge, sw.crit, sw.sprintHit, sw.sweep, sw.distance, x, y);
        }
        // ⑤ ブロック破壊: 残り tick
        BreakTracker bt = BreakTracker.INSTANCE;
        // 掘っているブロックを元の大きさで出し、右下に使っている道具を小さく重ねる。数字は tick の数だけ(t は付けない)
        if (PracticeConfig.breakMode == DisplayLevel.ICON && (bt.breaking || bt.cooldown > 0)) {
            ItemStack held = p.getMainHandStack();
            if (bt.breaking && bt.pos != null && mc.world != null) {
                ItemStack target = new ItemStack(mc.world.getBlockState(bt.pos).getBlock().asItem());
                if (!target.isEmpty()) {
                    lastBreak = target;
                }
            }
            boolean paused = !bt.breaking && !(mc.crosshairTarget instanceof net.minecraft.util.hit.BlockHitResult
                    && mc.crosshairTarget.getType() == net.minecraft.util.hit.HitResult.Type.BLOCK);
            breakIcon(m, mc, tr, lastBreak, breakTool(held), bt.breaking, bt.breaking ? bt.remaining : bt.cooldown, bt.progress,
                    paused, x, y);
            x -= SLOT + 4;
        } else {
            lastBreak = ItemStack.EMPTY;
        }
        // ⑤ スポナー: 次にスポーンを試すまで。縁 = 赤: 周りが上限で湧かない / 灰: 16ブロック外で止まっている
        SpawnerMonitor.Snapshot sp = SpawnerMonitor.INSTANCE.current;
        if (PracticeConfig.spawnerMode == DisplayLevel.ICON && sp != null && sp.world == ServerView.world(mc)
                && System.currentTimeMillis() - sp.ms < 1500L) {
            itemWithRing(mc, SPAWNER, x, y, sp.color());
            number(m, tr, String.format(Locale.ROOT, "%.1f", sp.spawnDelay / 20.0D), x, y, 0xFFFFFF);
            gauge(m, x, y + 17, sp.maxNearby <= 0 ? 0 : sp.nearby / (double) sp.maxNearby, 0xFFFF8040);
            x -= SLOT + 4;
        }
        // スポナー探知: 普段は Shift+F3 の円グラフの上に出す。円グラフを閉じているときにホットバーの左にも出す設定
        if (PracticeConfig.silverfishFinder && PracticeConfig.finderStrip && !mc.options.debugProfilerEnabled) {
            if (PracticeConfig.finderOnPie) for (SilverfishFinder.Summary sum : FinderPanel.visible(SilverfishFinder.INSTANCE.summarize(mc))) {
                int pixels=FinderPanel.size(sum.kind)/2;
                FinderPanel.badge(mc,m,sum.kind,x+16-pixels,y+16-pixels,sum.drawn,sum.inViewCount,false,.5F);
                x -= pixels+2;
            }
            SilverfishFinder.ChestCount cc = SilverfishFinder.INSTANCE.countChests(mc);
            if (cc != null && cc.inView>0) {
                FinderPanel.badge(mc,m,null,x+4,y+4,cc.drawn>0,cc.inView,true,.5F);
                x -= 14;
            }
        }
        // ⑤ 交易: 進行状態と残り時間
        PiglinMonitor pm = PiglinMonitor.INSTANCE;
        PiglinMonitor.Progress barter = pm.progress;
        if (PracticeConfig.piglinDisplay && pm.snapshotWorld != null && pm.snapshotWorld == ServerView.world(mc)
                && (PracticeConfig.iconNumBarter && (barter.left > 0 || barter.recent) || PracticeConfig.piglinAdmireLine && barter.left > 0)) {
            x -= barterIcon(m, mc, tr, PracticeConfig.iconNumBarter ? barter.done + "/" + barter.goal : null,
                    PracticeConfig.piglinAdmireLine ? barter.left : -1, barter.longest, barter.left > 0, x, y);
        }
        return x;
    }

    /** 半分の大きさのアイテム */
    public static void small(MinecraftClient mc, ItemStack stack, int x, int y) {
        RenderSystem.pushMatrix();
        try {
            RenderSystem.translatef(x, y, 0.0F);
            RenderSystem.scalef(0.5F, 0.5F, 1.0F);
            mc.getItemRenderer().renderGuiItemIcon(stack, 0, 0);
        } finally {
            RenderSystem.popMatrix();
        }
    }

    /** 半分の大きさのアイテムを、緑(OK)/ 赤(NG)の縁取りで(鉄ブーツ = 同期、コンパス = 角度) */
    private static void badge(MatrixStack m, MinecraftClient mc, ItemStack stack, int x, int y, boolean ok) {
        badge(mc, stack, x, y, ok);
    }

    /** 設定画面の見本からも使う */
    public static void badge(MinecraftClient mc, ItemStack stack, int x, int y, boolean ok) {
        beginSilhouette(ok ? 0xFF40E060 : 0xFFFF4040);
        try {
            for (int[] o : RING) {
                small(mc, stack, x + o[0], y + o[1]);
            }
        } finally {
            endSilhouette();
        }
        small(mc, stack, x, y);
    }

    /** 補正回数を残しておく */
    private static int corrValue;
    private static long corrMeasMs;
    private static Object corrThrow;

    private static final ItemStack IRON_BOOTS = new ItemStack(Items.IRON_BOOTS);
    private static final ItemStack COMPASS = new ItemStack(Items.COMPASS);

    private static final ItemStack EYE = new ItemStack(Items.ENDER_EYE);

    private static String percent(double v) {
        return Double.isNaN(v) ? "-" : Math.round(v * 100) + "%";
    }

    /** アイコンの下に小さく白い文字(設定画面の見本用。。certaintyText と同じ大きさ・位置) */
    public static void under(MatrixStack m, TextRenderer tr, String s, int x, int y) {
        under(m, tr, s, x, y, 0xFFFFFF);
    }

    public static void under(MatrixStack m, TextRenderer tr, String s, int x, int y, int color) {
        m.push();
        m.translate(x + 8.0D, y + 16.0D, 300.0D);
        m.scale(0.75F, 0.75F, 1.0F);
        tr.drawWithShadow(m, s, -tr.getWidth(s) / 2.0F, 0.0F, color);
        m.pop();
    }

    /** 要塞の特定率をアイコンの下に: 「55%」、2投目を出すときは「55%→100%」(白) */
    private static void certaintyText(MatrixStack m, TextRenderer tr, EyeCertainty ec, int x, int y) {
        double first = ec.first, second = ec.second;
        boolean both = ec.showSecond && !Double.isNaN(second);
        // 同期がとれていない間は「今投げたら」の数字を灰色(この数字のまま投げても当てにならない)
        // 灰色にするのはこれから投げる分だけ。1 投目を投げた後の 1 つ目の数字は白のまま
        Boolean sync = BoatEye.INSTANCE.syncOk;
        boolean unsynced = sync != null && !sync;
        certaintyLabel(m, tr, percent(first), both ? percent(second) : null,
                unsynced && !ec.thrown(), unsynced, x, y);
    }

    /** 特定率の文字(「55%」または「55%→98%」)。gray1・gray2 はそれぞれの数字を灰色に。設定画面の見本からも使う */
    public static void certaintyLabel(MatrixStack m, TextRenderer tr, String a, String c, boolean gray1, boolean gray2, int x, int y) {
        String arrow = "→";
        float w = tr.getWidth(a) + (c != null ? tr.getWidth(arrow) + tr.getWidth(c) : 0);
        m.push();
        m.translate(x + 8.0D, y + 16.0D, 300.0D);
        m.scale(0.75F, 0.75F, 1.0F);
        float cx = -w / 2.0F;
        tr.drawWithShadow(m, a, cx, 0.0F, gray1 ? 0x808080 : 0xFFFFFF);
        if (c != null) {
            cx += tr.getWidth(a);
            tr.drawWithShadow(m, arrow, cx, 0.0F, 0xFFFFFF);
            cx += tr.getWidth(arrow);
            tr.drawWithShadow(m, c, cx, 0.0F, gray2 ? 0x808080 : 0xFFFFFF);
        }
        m.pop();
    }

    /** 半径 r の丸を横線で塗る */
    public static void disc(MatrixStack m, int cx, int cy, int r, int color) {
        for (int dy = -r; dy < r; dy++) {
            double yy = dy + 0.5D;
            int half = (int) Math.round(Math.sqrt(r * r - yy * yy));
            DrawableHelper.fill(m, cx - half, cy + dy, cx + half, cy + dy + 1, color);
        }
    }

    public static void gauge(MatrixStack m, int x, int y, double v, int color) {
        double t = Math.max(0.0D, Math.min(1.0D, v));
        DrawableHelper.fill(m, x, y, x + 16, y + 2, 0xA0000000);
        DrawableHelper.fill(m, x, y, x + (int) Math.round(16 * t), y + 2, color);
    }

    /**
     * 攻撃の判定のアイコン(設定画面の見本からも使う)。縁 = 当たったら白・届かなかったら赤。
     * 上 = 溜め具合と印(当たったときだけ)、下 = 相手までの距離(届かなかったら赤)。次のアイコンまでの幅を返す
     */
    public static int attackIcon(MatrixStack m, MinecraftClient mc, TextRenderer tr, ItemStack held, boolean hit, float charge,
                                 boolean crit, boolean sprintHit, boolean sweep, double distance, int x, int y) {
        int ring = hit ? 0xFFFFFFFF : 0xFFFF4040;
        if (held.isEmpty()) {
            diamond(m, x, y, ring); // 素手はアイテムを出さず、ひし形の縁だけ
        } else {
            itemWithRing(mc, held, x, y, ring);
        }
        if (hit) {
            Mark mark = crit ? Mark.CRIT : sprintHit ? Mark.SPRINT : sweep ? Mark.SWEEP : null;
            numberWithMark(m, tr, Math.round(charge * 100) + "%", mark, x, y, charge > 0.9F ? 0xFFFFFF : 0xFF7070);
        }
        int used = SLOT + 4;
        if (!Double.isNaN(distance)) {
            // アイコンの下に中央寄せ。はみ出す分だけ次のアイコンを左にずらす
            String dist = String.format(Locale.ROOT, "%.2f", distance);
            int w = (int) Math.ceil(tr.getWidth(dist) * 0.75F);
            m.push();
            m.translate(x + 8.0D, y + 16.0D, 300.0D);
            m.scale(0.75F, 0.75F, 1.0F);
            tr.drawWithShadow(m, dist, -tr.getWidth(dist) / 2.0F, 0.0F, hit ? 0xFFFFFF : 0xFF7070);
            m.pop();
            used = Math.max(used, (w + 16) / 2 + 4 + 2);
        }
        return used;
    }

    /**
     * 交易のアイコン(設定画面の見本からも使う)。縁 = 交易中は黄・止まっていれば灰。
     * 上 = 交易した回数/合計(progress。null なら出さない)、下 = 全部終わるまでの残り時間のバーと秒数(left が 0 なら出さない。-1 = 残り時間の表示が OFF)。次のアイコンまでの幅を返す
     */
    public static int barterIcon(MatrixStack m, MinecraftClient mc, TextRenderer tr, String progress, int left, int longest, boolean active, int x, int y) {
        if (left >= 0) {
            y -= 5; // アイコンの下に、バーと秒数の両方が入るように
        }
        itemWithRing(mc, GOLD, x, y, active ? 0xFFFFD030 : 0xFF808080);
        double w = 0.0D;
        if (progress != null) {
            number(m, tr, progress, x, y, 0xFFE060);
            w = tr.getWidth(progress) * 0.75D;
        }
        if (left > 0) {
            String time = String.format(Locale.ROOT, "%.1fs", left / 20.0D);
            gauge(m, x, y + 17, left / (double) Math.max(1, longest), 0xFFFFD030);
            number(m, tr, time, x, y + 27, 0xFFFFFF);
            w = Math.max(w, tr.getWidth(time) * 0.75D);
        }
        // はみ出す分だけ次のアイコンを左にずらす
        return Math.max(SLOT + 4, ((int) Math.ceil(w) + 16) / 2 + 4 + 2);
    }

    /** 16 × 16 の枠いっぱいのひし形の縁(1px)。上下の角は 2px 幅 */
    static void diamond(MatrixStack m, int x, int y, int argb) {
        for (int i = 0; i < 16; i++) {
            int h = i < 8 ? i : 15 - i;
            DrawableHelper.fill(m, x + 7 - h, y + i, x + 8 - h, y + i + 1, argb);
            DrawableHelper.fill(m, x + 8 + h, y + i, x + 9 + h, y + i + 1, argb);
        }
    }

    /** 攻撃の印。どれも数字と同じ高さの 5×7 の点で描き、大きさを揃える */
    public enum Mark {
        /** クリティカル ✦ */
        CRIT("..#..", "..#..", ".###.", "#####", ".###.", "..#..", "..#.."),
        /** ダッシュ攻撃 » */
        SPRINT(".....", "#.#..", ".#.#.", "..#.#", ".#.#.", "#.#..", "....."),
        /** 薙ぎ払い ☽ */
        SWEEP(".##..", "...#.", "...##", "...##", "...##", "...#.", ".##..");

        final String[] rows;

        Mark(String... rows) {
            this.rows = rows;
        }
    }

    /** アイコンの上に小さく数字と、その右に印(なければ数字だけ) */
    public static void numberWithMark(MatrixStack m, TextRenderer tr, String s, Mark mark, int x, int y, int color) {
        if (mark == null) {
            number(m, tr, s, x, y, color);
            return;
        }
        int tw = tr.getWidth(s);
        int total = tw + 6;
        m.push();
        m.translate(x + 8.0D, y - 7.0D, 300.0D);
        m.scale(0.75F, 0.75F, 1.0F);
        float left = -total / 2.0F;
        tr.drawWithShadow(m, s, left, 0.0F, color);
        int mx = (int) Math.floor(left) + tw + 1;
        int shadow = 0xFF000000 | (color & 0xFCFCFC) >> 2;
        for (int pass = 0; pass < 2; pass++) {
            int off = pass == 0 ? 1 : 0;
            int c = pass == 0 ? shadow : 0xFF000000 | color;
            for (int r = 0; r < mark.rows.length; r++) {
                for (int col = 0; col < 5; col++) {
                    if (mark.rows[r].charAt(col) == '#') {
                        DrawableHelper.fill(m, mx + col + off, r + off, mx + col + 1 + off, r + 1 + off, c);
                    }
                }
            }
        }
        m.pop();
    }

    /** アイコンの上に小さく数字 */
    public static void number(MatrixStack m, TextRenderer tr, String s, int x, int y, int color) {
        m.push();
        m.translate(x + 8.0D, y - 7.0D, 300.0D);
        m.scale(0.75F, 0.75F, 1.0F);
        tr.drawWithShadow(m, s, -tr.getWidth(s) / 2.0F, 0.0F, color);
        m.pop();
    }

    private static int argb(int a, int[] c) {
        return (a << 24) | (c[0] << 16) | (c[1] << 8) | c[2];
    }

    // ------------------------------------------------------------ スポナー探知(Shift+F3 の円グラフの上)

    /** Fixed-size flat icons above the profiler pie; no 3D models, outlines or shared entity buffers. */
    public static void renderOnProfiler(MinecraftClient mc) {
        if (!PracticeConfig.silverfishFinder || mc.player == null || PieGuard.quiet()) return;
        FinderPanel.render(mc,SilverfishFinder.INSTANCE.profilerSummary(mc),SilverfishFinder.INSTANCE.countChests(mc));
    }

    // ------------------------------------------------------------ バニラのバーへの重ね描き

    /**
     * InGameHud.renderStatusBars の最初に呼ばれる。バニラが描く前に、ハートと食料の形の縁だけを描いておく。
     * 位置はバニラと同じ計算(体力4以下のハートの揺れも同じ乱数の種で再現)。
     */
    public static void renderStatusUnder(InGameHud hud, MatrixStack m) {
        MinecraftClient mc = MinecraftClient.getInstance();
        ClientPlayerEntity p = mc.player;
        Internals in = Internals.INSTANCE;
        if (p == null || PracticeConfig.saturationMode != DisplayLevel.ICON || !in.hasPlayer) {
            return;
        }
        int sw = mc.getWindow().getScaledWidth();
        int sh = mc.getWindow().getScaledHeight();
        int left = sw / 2 - 91;
        int right = sw / 2 + 91;
        int base = sh - 39;
        boolean food = !(p.getVehicle() instanceof LivingEntity) && in.saturation > 0.0F;
        if (!food) {
            return;
        }
        mc.getTextureManager().bindTexture(DrawableHelper.GUI_ICONS_TEXTURE);
        RenderSystem.enableBlend();

        // 隠し満腹度: 食料アイコン1つ = 2。金の縁(半分なら右半分だけ)
        if (food) {
            beginSilhouette(SATURATION_RING);
            try {
                float sat = in.saturation;
                for (int i = 0; i < 10; i++) {
                    float fill = sat - i * 2.0F;
                    if (fill <= 0) {
                        break;
                    }
                    int fx = right - i * 8 - 9;
                    if (fill >= 2.0F) {
                        spriteRing(hud, m, fx, base, 16, 27, 9);
                    } else {
                        spriteRing(hud, m, fx + 4, base, 16 + 4, 27, 5);
                    }
                }
            } finally {
                endSilhouette();
            }
        }
        RenderSystem.color4f(1.0F, 1.0F, 1.0F, 1.0F);
    }

    /**
     * 体力のハートの中身を無敵時間の色(初期は水色)で塗る。位置はバニラ(InGameHud.renderStatusBars)と同じ計算:
     * 乱数の種 = ticks*312871、体力4以下の揺れ、再生の跳ね、衝撃吸収のハートは上の段(塗らない)。
     * 中身の絵(満タン u=52 / 半分 u=61)を一色(水色)で描くので、入れ物の黒い縁はそのまま残る。
     */
    private static void cyanHearts(InGameHud hud, MatrixStack m, MinecraftClient mc, ClientPlayerEntity p) {
        mc.getTextureManager().bindTexture(DrawableHelper.GUI_ICONS_TEXTURE);
        RenderSystem.enableBlend();
        int sw = mc.getWindow().getScaledWidth();
        int sh = mc.getWindow().getScaledHeight();
        int left = sw / 2 - 91;
        int base = sh - 39;
        beginSilhouette(PracticeConfig.INVUL_COLOR);
        try {
            int health = MathHelper.ceil(p.getHealth());
            float max = p.getMaxHealth();
            int absorption = MathHelper.ceil(p.getAbsorptionAmount());
            int rows = MathHelper.ceil((max + absorption) / 2.0F / 10.0F);
            int rowH = Math.max(10 - (rows - 2), 3);
            int ticks = ((InGameHudAccessor) hud).mcsrpractice$getTicks();
            Random r = new Random((long) (ticks * 312871));
            int regen = -1;
            if (p.hasStatusEffect(StatusEffects.REGENERATION)) {
                regen = ticks % MathHelper.ceil(max + 5.0F);
            }
            int v = mc.world != null && mc.world.getLevelProperties().isHardcore() ? 45 : 0;
            int absLeft = absorption;
            for (int i = MathHelper.ceil((max + absorption) / 2.0F) - 1; i >= 0; i--) {
                int row = MathHelper.ceil((i + 1) / 10.0F) - 1;
                int hx = left + i % 10 * 8;
                int hy = base - row * rowH;
                if (health <= 4) {
                    hy += r.nextInt(2);
                }
                if (absLeft <= 0 && i == regen) {
                    hy -= 2;
                }
                if (absLeft > 0) {
                    absLeft -= absLeft == absorption && absorption % 2 == 1 ? 1 : 2;
                    continue;
                }
                if (i * 2 + 1 < health) {
                    hud.drawTexture(m, hx, hy, 52, v, 9, 9);
                } else if (i * 2 + 1 == health) {
                    hud.drawTexture(m, hx, hy, 61, v, 9, 9);
                }
            }
        } finally {
            endSilhouette();
        }
        RenderSystem.color4f(1.0F, 1.0F, 1.0F, 1.0F);
    }

    /**
     * InGameHud.renderStatusBars の最後に呼ばれる(バニラがハートと食料を描いた後)。
     * 無敵時間 > 10 (被弾から最初の10tick、ノックバックなし)の間は、体力のハートの中身を水色で塗る(縁取りから変更)。
     * 消耗度の線(白い線が左から灰色になっていき、全部灰色になると1減る)。
     */
    public static void renderStatusOver(InGameHud hud, MatrixStack m) {
        MinecraftClient mc = MinecraftClient.getInstance();
        ClientPlayerEntity p = mc.player;
        Internals in = Internals.INSTANCE;
        if (p == null || !in.hasPlayer) {
            return;
        }
        if (PracticeConfig.invulTint && in.fromServer && in.invul > 10) {
            cyanHearts(hud, m, mc, p);
        }
        if (PracticeConfig.exhaustionMode != DisplayLevel.ICON || Float.isNaN(in.exhaustion) || p.getVehicle() instanceof LivingEntity) {
            return;
        }
        int sw = mc.getWindow().getScaledWidth();
        int sh = mc.getWindow().getScaledHeight();
        int right = sw / 2 + 91;
        int w = 81;
        int ly = sh - 39 - 2;
        // 最初は全部白。消耗度がたまった分だけ、左から灰色になっていく(右端まで灰色になると1減る)
        DrawableHelper.fill(m, right - w, ly, right, ly + 1, 0xE0FFFFFF);
        int len = Math.round(w * Math.min(1.0F, in.exhaustion / 4.0F));
        if (len > 0) {
            DrawableHelper.fill(m, right - w, ly, right - w + len, ly + 1, 0xE0707070);
        }
    }

    // ------------------------------------------------------------ ドラゴンの体力バーの縁

    /** BossBarHud.renderBossBar の最後に呼ばれる。赤 = ノックバックなし、緑 = 満額で当たる残り10tick */
    public static void renderBossBorder(net.minecraft.client.gui.hud.BossBarHud hud, MatrixStack m, int x, int y,
                                        net.minecraft.entity.boss.BossBar bar) {
        Internals in = Internals.INSTANCE;
        if (!PracticeConfig.mobInvulnerability || in.dragonInvul <= 0 || !bar.getName().getString().equals(in.dragonName)) {
            return;
        }
        if (in.dragonInvul > 10) {
            // 自分のハートの色(OmniHUD の「無敵時間」)とは切り離し、「モブ・ドラゴン」が ON なら塗る。色は共通
            // 最初の10tick(ノックバックなし・前回を超えた分しか入らない): バーの中身を水色で塗る(ハートと同じ)
            int w = (int) (bar.getPercent() * 183.0F);
            if (w > 0) {
                MinecraftClient.getInstance().getTextureManager().bindTexture(BARS_TEXTURE);
                RenderSystem.enableBlend();
                beginSilhouette(PracticeConfig.INVUL_COLOR);
                try {
                    hud.drawTexture(m, x, y, 0, bar.getColor().ordinal() * 5 * 2 + 5, w, 5);
                } finally {
                    endSilhouette();
                }
                RenderSystem.color4f(1.0F, 1.0F, 1.0F, 1.0F);
            }
            return;
        }
        // その後の10tick(満額で当たる): 緑の縁
        int c = 0xFF40E060;
        int x1 = x - 1;
        int y1 = y - 1;
        int x2 = x + 183;
        int y2 = y + 6;
        DrawableHelper.fill(m, x1, y1, x2, y1 + 1, c);
        DrawableHelper.fill(m, x1, y2 - 1, x2, y2, c);
        DrawableHelper.fill(m, x1, y1, x1 + 1, y2, c);
        DrawableHelper.fill(m, x2 - 1, y1, x2, y2, c);
    }

    private static final Identifier BARS_TEXTURE = new Identifier("minecraft", "textures/gui/bars.png");
}
