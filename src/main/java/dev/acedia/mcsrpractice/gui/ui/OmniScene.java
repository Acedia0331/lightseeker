package dev.acedia.mcsrpractice.gui.ui;

import static dev.acedia.mcsrpractice.gui.ui.OmniPreviews.*;
import static dev.acedia.mcsrpractice.gui.ui.PreviewScene.clamp;
import static dev.acedia.mcsrpractice.gui.ui.PreviewScene.span;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.acedia.mcsrpractice.gui.ui.MobModels.Who;
import dev.acedia.mcsrpractice.gui.ui.UiModel.Preview;
import dev.acedia.mcsrpractice.state.IconHud;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawableHelper;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.texture.SpriteAtlasTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.util.math.Vector4f;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Matrix4f;
import org.lwjgl.opengl.GL11;

import java.util.Random;

/** OmniHUD の説明アニメで使う場面・HUD・粒子の部品。 */
final class OmniScene {
    private OmniScene() {
    }

    static final int COLS = 8, ROWS = 6;
    static final int W = COLS * 16, H = ROWS * 16;
    /** 地面の高さ(足元) */
    static final int FEET = 52;
    /** ホットバーの上端。バニラは画面の下から 22 */
    static final int HOTBAR_Y = H - 23;
    /** ハート・食料の段。バニラは画面の下から 39 = ホットバーの上端の 17 上 */
    static final int BASE = HOTBAR_Y - 17;
    /** ホットバーの左のアイコン(IconHud.renderStrip と同じく、ホットバーのアイテムより 4 上) */
    static final int ICON_Y = HOTBAR_Y - 1;
    /** 食料の見本: ホットバーの右端(画面の右下を切り抜く) */
    static final int RIGHT = W - 6;
    /** 燃焼時間の見本: ホットバーの左端(画面の左下を切り抜く) */
    static final int LEFT = 40;

    static final Identifier GRASS = id("block/grass_block_side");
    static final Identifier DIRT = id("block/dirt");
    static final Identifier DANDELION = id("block/dandelion");
    static final Identifier POPPY = id("block/poppy");
    static final Identifier LAVA = id("block/lava_still");
    static final Identifier WATER = id("block/water_still");
    static final Identifier FIRE_0 = id("block/fire_0");
    static final Identifier FIRE_1 = id("block/fire_1");
    static final Identifier WIDGETS = id("textures/gui/widgets.png");

    static final ItemStack BREAD = new ItemStack(Items.BREAD);
    static final ItemStack IRON_SWORD = new ItemStack(Items.IRON_SWORD);
    static final ItemStack IRON_PICKAXE = new ItemStack(Items.IRON_PICKAXE);
    static final ItemStack FIRE_CHARGE = new ItemStack(Items.FIRE_CHARGE);
    static final ItemStack WATER_BUCKET = new ItemStack(Items.WATER_BUCKET);

    /** IconHud と同じ色 */
    static final int SATURATION_RING = 0xFFFFC020;
    static final int FIRE_RING = 0xFFFF7010;

    /** 移動の速さ(ブロック/秒)。歩き 4.317、ダッシュ 5.612、ダッシュジャンプの平均 7.127 */
    static final double WALK = 4.317, SPRINT = 5.612, SPRINT_JUMP = 7.127;

    static MinecraftClient mc() {
        return MinecraftClient.getInstance();
    }

    static Identifier id(String path) {
        return new Identifier("minecraft", path);
    }

    static long at(long period) {
        return PreviewAnims.now() % period;
    }

    // ------------------------------------------------------------ 場面

    static Sprite blockSprite(Identifier id) {
        return mc().getSpriteAtlas(SpriteAtlasTexture.BLOCK_ATLAS_TEX).apply(id);
    }

    /** ブロックの絵(左上 x, y、大きさ w×h)。tint は掛ける色 */
    static void sprite(MatrixStack m, Identifier id, float x, float y, float w, float h, int tint, float alpha) {
        PreviewScene.flat();
        mc().getTextureManager().bindTexture(SpriteAtlasTexture.BLOCK_ATLAS_TEX);
        RenderSystem.color4f(((tint >> 16) & 255) / 255.0F, ((tint >> 8) & 255) / 255.0F, (tint & 255) / 255.0F, alpha);
        RenderSystem.disableAlphaTest();
        m.push();
        m.translate(x, y, 0);
        m.scale(w / 16.0F, h / 16.0F, 1);
        DrawableHelper.drawSprite(m, 0, 0, 0, 16, 16, blockSprite(id));
        m.pop();
        RenderSystem.enableAlphaTest();
        RenderSystem.color4f(1, 1, 1, 1);
    }

    /** 草の地面。scroll は左へ流れた量(px)。花を所々に置いて、流れているのが分かるようにする */
    static void ground(MatrixStack m, double scroll, int... holes) {
        int off = (int) Math.floor(scroll % 16);
        for (int c = -1; c <= COLS; c++) {
            float x = c * 16 - off;
            boolean hole = false;
            for (int h : holes) {
                hole |= h == c;
            }
            if (!hole) {
                sprite(m, GRASS, x, FEET, 16, 16, 0xFFFFFF, 1);
            }
            sprite(m, DIRT, x, FEET + 16, 16, 16, 0xFFFFFF, 1);
            sprite(m, DIRT, x, FEET + 32, 16, 16, 0xFFFFFF, 1);
        }
        if (holes.length > 0) {
            return;
        }
        int first = (int) Math.floor((scroll - 16) / 72.0);
        for (int k = first; k <= first + 3; k++) {
            float x = (float) (k * 72 + 30 - scroll);
            sprite(m, (k & 1) == 0 ? DANDELION : POPPY, x, FEET - 16, 16, 16, 0xFFFFFF, 1);
        }
    }

    /** ダッシュジャンプの高さ(ブロック)。初速 0.42、重力 0.08、空気抵抗 0.98(LivingEntity.jump・travel)。ticks は飛んでからの tick */
    static double jumpHeight(double ticks) {
        double y = 0, vy = 0.42;
        int whole = (int) Math.floor(ticks);
        for (int i = 0; i < whole; i++) {
            y += vy;
            vy = (vy - 0.08) * 0.98;
            if (y <= 0) {
                return 0;
            }
        }
        double next = y + vy;
        double h = y + (next - y) * (ticks - whole);
        return Math.max(0, h);
    }

    /** ダッシュジャンプ 1 回の長さ(tick)。着地したらすぐ次を飛ぶ */
    static final int JUMP_TICKS = 12;

    /**
     * 手足の振りの回数(1 で 1 往復)。LivingEntity の limbAngle は 1 tick に limbDistance(= 移動量 × 4、最大 1)ずつ進み、
     * BipedEntityModel は cos(limbAngle × 0.6662) で振るので、1 往復は 9.43 ÷ limbDistance tick
     */
    static double limbCycles(double sec, double speed) {
        double distance = Math.min(1.0, speed / 20.0 * 4);
        return sec * 20 * distance / (2 * Math.PI / 0.6662);
    }

    /** 横から見た人。walking の速さ(ブロック/秒)で手足を振る */
    static void player(MatrixStack m, float x, float feet, double sec, double speed, ItemStack hand, boolean hurt, boolean eating) {
        MobModels.Pose p = MobModels.pose();
        if (speed > 0) {
            p.walk(limbCycles(sec, speed));
            p.stride = speed > WALK + 0.1 ? 0.9 : 0.65;
        } else {
            p.still();
        }
        if (!hand.isEmpty()) {
            p.holdRight(hand);
            // 物を持っている腕(BipedEntityModel の ITEM の構え: 振りの半分 - π/10)
            double swing = speed > 0 ? Math.sin(limbCycles(sec, speed) * Math.PI * 2) * p.stride : 0;
            p.right(swing * 0.5 - Math.PI / 10).left(-swing);
        }
        if (eating) {
            p.head(0.15);
        }
        p.hurt(hurt);
        MobModels.biped(m, Who.PLAYER, x, feet, true, p);
    }

    // ------------------------------------------------------------ HUD

    /** シーンの座標で、ItemRenderer(RenderSystem の行列を使う)を描く */
    static void gui(MatrixStack m, Runnable r) {
        Matrix4f mat = m.peek().getModel();
        Vector4f p = new Vector4f(0, 0, 0, 1);
        p.transform(mat);
        Vector4f q = new Vector4f(1, 0, 0, 1);
        q.transform(mat);
        float sc = q.getX() - p.getX();
        RenderSystem.pushMatrix();
        try {
            RenderSystem.translatef(p.getX(), p.getY(), 0);
            RenderSystem.scalef(sc, sc, 1);
            r.run();
        } finally {
            RenderSystem.popMatrix();
            PreviewScene.flat();
        }
    }

    static void icon(MatrixStack m, int x, int y, int u, int v, int w) {
        DrawableHelper.drawTexture(m, x, y, 0, u, v, w, 9, 256, 256);
    }

    /** ホットバー(左端 hx)。items[i] はスロット i、sel は選んでいるスロット */
    static void hotbar(MatrixStack m, int hx, ItemStack[] items, int sel) {
        PreviewScene.flat();
        mc().getTextureManager().bindTexture(WIDGETS);
        DrawableHelper.drawTexture(m, hx, HOTBAR_Y, 0, 0, 0, 182, 22, 256, 256);
        DrawableHelper.drawTexture(m, hx - 1 + sel * 20, HOTBAR_Y - 1, 0, 0, 22, 24, 24, 256, 256);
        gui(m, () -> {
            for (int i = 0; i < items.length; i++) {
                if (items[i] != null && !items[i].isEmpty()) {
                    mc().getItemRenderer().renderGuiItemIcon(items[i], hx + 3 + i * 20, HOTBAR_Y + 3);
                }
            }
        });
    }

    /**
     * 食料バー(InGameHud.renderStatusBars と同じ)と、IconHud の金の縁(隠し満腹度)・消耗度の線。
     * 食料・金の縁は右から並ぶので、減るときは左から消える。shakeTick は隠し満腹度 0 のときの揺れ(バニラ)に使う
     */
    static void foodBar(MatrixStack m, int food, float saturation, float exhaustion, int shakeTick) {
        PreviewScene.flat();
        mc().getTextureManager().bindTexture(DrawableHelper.GUI_ICONS_TEXTURE);
        if (saturation > 0) {
            IconHud.beginSilhouette(SATURATION_RING);
            try {
                for (int i = 0; i < 10; i++) {
                    float fill = saturation - i * 2.0F;
                    if (fill <= 0) {
                        break;
                    }
                    int fx = RIGHT - i * 8 - 9;
                    for (int[] o : new int[][]{{-1, 0}, {1, 0}, {0, -1}, {0, 1}}) {
                        if (fill >= 2.0F) {
                            icon(m, fx + o[0], BASE + o[1], 16, 27, 9);
                        } else {
                            icon(m, fx + 4 + o[0], BASE + o[1], 20, 27, 5);
                        }
                    }
                }
            } finally {
                IconHud.endSilhouette();
            }
        }
        Random r = new Random(shakeTick * 312871L);
        for (int i = 0; i < 10; i++) {
            int fx = RIGHT - i * 8 - 9;
            int fy = BASE;
            if (saturation <= 0.0F && shakeTick % (food * 3 + 1) == 0) {
                fy += r.nextInt(3) - 1;
            }
            icon(m, fx, fy, 16, 27, 9);
            if (i * 2 + 1 < food) {
                icon(m, fx, fy, 52, 27, 9);
            } else if (i * 2 + 1 == food) {
                icon(m, fx, fy, 61, 27, 9);
            }
        }
        if (!Float.isNaN(exhaustion)) {
            // IconHud.renderStatusOver と同じ: 白い線が、たまった分だけ左から灰色になる
            int w = 81;
            int ly = BASE - 2;
            DrawableHelper.fill(m, RIGHT - w, ly, RIGHT, ly + 1, 0xE0FFFFFF);
            int len = Math.round(w * Math.min(1.0F, exhaustion / 4.0F));
            if (len > 0) {
                DrawableHelper.fill(m, RIGHT - w, ly, RIGHT - w + len, ly + 1, 0xE0707070);
            }
        }
    }

    /**
     * 体力のハート(InGameHud と同じ)。blink はダメージ直後の点滅中、last はその前の体力。
     * cyan は無敵時間の最初の 10 tick(IconHud.cyanHearts と同じく、中身を無敵時間の色で塗る)
     */
    static void hearts(MatrixStack m, int health, int last, boolean blink, boolean cyan) {
        PreviewScene.flat();
        mc().getTextureManager().bindTexture(DrawableHelper.GUI_ICONS_TEXTURE);
        for (int i = 9; i >= 0; i--) {
            int hx = LEFT + i * 8;
            icon(m, hx, BASE, 16 + (blink ? 9 : 0), 0, 9);
            if (blink) {
                if (i * 2 + 1 < last) {
                    icon(m, hx, BASE, 70, 0, 9);
                } else if (i * 2 + 1 == last) {
                    icon(m, hx, BASE, 79, 0, 9);
                }
            }
            if (i * 2 + 1 < health) {
                icon(m, hx, BASE, 52, 0, 9);
            } else if (i * 2 + 1 == health) {
                icon(m, hx, BASE, 61, 0, 9);
            }
        }
        if (cyan) {
            IconHud.beginSilhouette(dev.acedia.mcsrpractice.config.PracticeConfig.INVUL_COLOR);
            try {
                for (int i = 9; i >= 0; i--) {
                    int hx = LEFT + i * 8;
                    if (i * 2 + 1 < health) {
                        icon(m, hx, BASE, 52, 0, 9);
                    } else if (i * 2 + 1 == health) {
                        icon(m, hx, BASE, 61, 0, 9);
                    }
                }
            } finally {
                IconHud.endSilhouette();
            }
        }
    }

    // ------------------------------------------------------------ 粒子

    /** 食べている間の粒子(LivingEntity.spawnConsumptionEffects・CrackParticle)。eatTicks は食べ始めてからの tick */
    static void crumbs(MatrixStack m, float mouthX, float eyeY, double eatTicks) {
        Sprite sp = mc().getItemRenderer().getModels().getModel(BREAD).getSprite();
        PreviewScene.flat();
        mc().getTextureManager().bindTexture(SpriteAtlasTexture.BLOCK_ATLAS_TEX);
        // パンは 32 tick。残りが 25 以下で 4 の倍数のときに 5 個ずつ
        for (int left = 24; left >= 4; left -= 4) {
            int born = 32 - left;
            Random r = new Random(born * 7919L);
            for (int k = 0; k < 5; k++) {
                double life = Math.floor(4.0 / (r.nextFloat() * 0.9 + 0.1));
                double side = (r.nextFloat() - 0.5) * 0.3;
                double down = -r.nextFloat() * 0.6 - 0.3;
                double vy = r.nextFloat() * 0.1 + 0.1;
                double vx = (r.nextFloat() - 0.5) * 0.1;
                float u = r.nextFloat() * 3, v = r.nextFloat() * 3;
                float size = (float) ((r.nextFloat() * 0.5 + 0.5) * 0.1 * 16);
                double age = eatTicks - born;
                if (age < 0 || age >= life) {
                    continue;
                }
                double x = 0.6 + side * 0.2, y = down;
                double dx = vx, dy = vy;
                int whole = (int) Math.floor(age);
                for (int i = 0; i < whole; i++) {
                    x += dx;
                    y += dy;
                    dy -= 0.04;
                    dx *= 0.98;
                    dy *= 0.98;
                }
                x += dx * (age - whole);
                y += dy * (age - whole);
                float px = (float) (mouthX + x * 16 - 9.6), py = (float) (eyeY - y * 16);
                part(m, sp, px, py, size, u, v);
            }
        }
    }

    /** sprite の 4 分の 1 の大きさの一部(u, v は 0〜3 の位置)を、size px で */
    static void part(MatrixStack m, Sprite sp, float x, float y, float size, float u, float v) {
        float u0 = sp.getFrameU(u * 4), u1 = sp.getFrameU(u * 4 + 4), v0 = sp.getFrameV(v * 4), v1 = sp.getFrameV(v * 4 + 4);
        Matrix4f mat = m.peek().getModel();
        BufferBuilder bb = Tessellator.getInstance().getBuffer();
        bb.begin(GL11.GL_QUADS, VertexFormats.POSITION_TEXTURE);
        bb.vertex(mat, x, y + size, 0).texture(u0, v1).next();
        bb.vertex(mat, x + size, y + size, 0).texture(u1, v1).next();
        bb.vertex(mat, x + size, y, 0).texture(u1, v0).next();
        bb.vertex(mat, x, y, 0).texture(u0, v0).next();
        Tessellator.getInstance().draw();
    }

    /**
     * 燃えている体の炎(EntityRenderDispatcher.renderFire を横から)。幅は当たり判定 × 1.4、0.45 ずつ上に重ねる。
     * 見本では人が見えるように、足元を中心に 0.8 倍・不透明度 80%
     */
    static void bodyFire(MatrixStack m, float x, float feet) {
        float f = 0.6F * 1.4F * 16 * 0.8F;
        float g = 0.5F;
        float left = 1.8F / (0.6F * 1.4F);
        float lift = 0;
        int l = 0;
        while (left > 0) {
            Sprite sp = blockSprite(l % 2 == 0 ? FIRE_0 : FIRE_1);
            float w = 2 * g * f, h = 1.4F * f;
            float y0 = feet - (lift + 1.4F) * f;
            RenderSystem.color4f(1, 1, 1, 0.8F);
            quadKeepColor(m, SpriteAtlasTexture.BLOCK_ATLAS_TEX, sp, x - w / 2, y0, x + w / 2, y0 + h);
            RenderSystem.color4f(1, 1, 1, 1);
            left -= 0.45F;
            lift += 0.45F;
            g *= 0.9F;
            l++;
        }
    }

    /** quad と同じ(sprite 全体)だが、今の色(不透明度)をそのまま使う */
    static void quadKeepColor(MatrixStack m, Identifier atlas, Sprite sp, float x0, float y0, float x1, float y1) {
        RenderSystem.disableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableTexture();
        mc().getTextureManager().bindTexture(atlas);
        RenderSystem.disableAlphaTest();
        Matrix4f mat = m.peek().getModel();
        BufferBuilder bb = Tessellator.getInstance().getBuffer();
        bb.begin(GL11.GL_QUADS, VertexFormats.POSITION_TEXTURE);
        bb.vertex(mat, x0, y1, 0).texture(sp.getMinU(), sp.getMaxV()).next();
        bb.vertex(mat, x1, y1, 0).texture(sp.getMaxU(), sp.getMaxV()).next();
        bb.vertex(mat, x1, y0, 0).texture(sp.getMaxU(), sp.getMinV()).next();
        bb.vertex(mat, x0, y0, 0).texture(sp.getMinU(), sp.getMinV()).next();
        Tessellator.getInstance().draw();
        RenderSystem.enableAlphaTest();
    }

    /** sprite の一部(u0〜u1, v0〜v1 は 0〜1)を (x0, y0)〜(x1, y1) に描く */
    static void quad(MatrixStack m, Identifier atlas, Sprite sp, float x0, float y0, float x1, float y1,
                             float u0, float v0, float u1, float v1) {
        PreviewScene.flat();
        mc().getTextureManager().bindTexture(atlas);
        RenderSystem.disableAlphaTest();
        float a = sp.getFrameU(u0 * 16), b = sp.getFrameU(u1 * 16), c = sp.getFrameV(v0 * 16), d = sp.getFrameV(v1 * 16);
        Matrix4f mat = m.peek().getModel();
        BufferBuilder bb = Tessellator.getInstance().getBuffer();
        bb.begin(GL11.GL_QUADS, VertexFormats.POSITION_TEXTURE);
        bb.vertex(mat, x0, y1, 0).texture(a, d).next();
        bb.vertex(mat, x1, y1, 0).texture(b, d).next();
        bb.vertex(mat, x1, y0, 0).texture(b, c).next();
        bb.vertex(mat, x0, y0, 0).texture(a, c).next();
        Tessellator.getInstance().draw();
        RenderSystem.enableAlphaTest();
    }

    static Sprite particle(String name) {
        SpriteAtlasTexture atlas = (SpriteAtlasTexture) mc().getTextureManager().getTexture(SpriteAtlasTexture.PARTICLE_ATLAS_TEX);
        return atlas.getSprite(id("particle/" + name));
    }

    /** 粒子の絵を中心 (cx, cy)、一辺 size で */
    static void particleAt(MatrixStack m, String name, float cx, float cy, float size, int tint) {
        PreviewScene.flat();
        RenderSystem.color4f(((tint >> 16) & 255) / 255.0F, ((tint >> 8) & 255) / 255.0F, (tint & 255) / 255.0F, 1);
        quad(m, SpriteAtlasTexture.PARTICLE_ATLAS_TEX, particle(name), cx - size / 2, cy - size / 2, cx + size / 2, cy + size / 2, 0, 0, 1, 1);
        RenderSystem.color4f(1, 1, 1, 1);
    }

    /** 手を振る(6 tick で 1 回。LivingEntity.getHandSwingDuration)。p は 0〜1 */
    static double swingArm(double p) {
        if (p <= 0 || p >= 1) {
            return -Math.PI / 10;
        }
        return -Math.PI / 10 - Math.sin(Math.sqrt(p) * Math.PI) * 1.6;
    }
}
