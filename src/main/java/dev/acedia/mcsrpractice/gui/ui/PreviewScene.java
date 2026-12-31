package dev.acedia.mcsrpractice.gui.ui;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.MinecraftClient;
import dev.acedia.mcsrpractice.state.IconHud;
import net.minecraft.item.ItemStack;
import net.minecraft.client.gui.DrawableHelper;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.DiffuseLighting;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.model.*;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.texture.SpriteAtlasTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.util.math.Vector3f;
import net.minecraft.client.util.math.Vector4f;
import net.minecraft.util.Identifier;
import org.lwjgl.opengl.GL11;

/** A clipped, texture-backed GUI scene. Models are rendered directly: no entity or world is created. */
final class PreviewScene implements AutoCloseable {
    enum Sky { OVERWORLD, NETHER, END }
    enum Kind { PLAYER, ZOMBIE, CREEPER, PIGLIN }

    static final Identifier GRASS = id("block/grass_block_side");
    static final Identifier DIRT = id("block/dirt");
    static final Identifier LOG = id("block/oak_log");
    static final Identifier LEAVES = id("block/oak_leaves");
    static final Identifier PEARL = id("item/ender_pearl");
    private static final Identifier[] CRACKS = new Identifier[10];
    private static final Identifier[] EXPLOSIONS = new Identifier[16];
    static {
        for (int i = 0; i < CRACKS.length; i++) CRACKS[i] = id("block/destroy_stage_" + i);
        for (int i = 0; i < EXPLOSIONS.length; i++) EXPLOSIONS[i] = id("particle/explosion_" + i);
    }

    /** Immutable pose inputs, recomputed from the preview clock on every draw. */
    static final class Pose {
        final double walk, swing, white, swell;
        final boolean hurt;
        Pose(double walk, double swing, boolean hurt, double white, double swell) {
            this.walk = walk; this.swing = swing; this.hurt = hurt;
            this.white = white; this.swell = swell;
        }
        static Pose still() { return new Pose(0, 0, false, 0, 0); }
        /** 死んで倒れる角度(度。画面の中で、足元を中心に後ろへ倒れる) */
        float tilt;
        Pose tilt(double deg) { tilt = (float) deg; return this; }
    }

    private static final class Models {
        static final PlayerEntityModel<?> PLAYER = new PlayerEntityModel<>(0, false);
        static final ZombieEntityModel<?> ZOMBIE = new ZombieEntityModel<>(0, false);
        static final CreeperEntityModel<?> CREEPER = new CreeperEntityModel<>();
        static final PiglinEntityModel<?> PIGLIN = new PiglinEntityModel<>(0, 64, 64);
    }

    private final int availableWidth;
    private MatrixStack matrices;
    private int width, height;
    private float scale;
    private boolean previousScissor, previousDepth, previousDepthMask;
    private final int[] scissorBox = new int[4];

    PreviewScene(int availableWidth) { this.availableWidth = availableWidth; }
    private static MinecraftClient mc() { return MinecraftClient.getInstance(); }
    private static Identifier id(String path) { return new Identifier("minecraft", path); }
    /** 0〜1 に収める */
    static double clamp(double v) {
        return Math.max(0, Math.min(1, v));
    }
    /** 時刻 t が from から to まで進んだ割合(0〜1) */
    static double span(long t, long from, long to) {
        return clamp((t - from) / (double) (to - from));
    }
    /** {r, g, b}(0〜255)を不透明の ARGB に */
    static int argb(int[] rgb) {
        return 0xFF000000 | rgb[0] << 16 | rgb[1] << 8 | rgb[2];
    }
    /** 四角を塗る(GUI の座標) */
    static void fill(MatrixStack m, int x1, int y1, int x2, int y2, int c) {
        DrawableHelper.fill(m, x1, y1, x2, y2, c);
    }
    /** 四角の枠(幅 1) */
    static void outline(MatrixStack m, int x1, int y1, int x2, int y2, int c) {
        DrawableHelper.fill(m, x1, y1, x2, y1 + 1, c);
        DrawableHelper.fill(m, x1, y2 - 1, x2, y2, c);
        DrawableHelper.fill(m, x1, y1, x1 + 1, y2, c);
        DrawableHelper.fill(m, x2 - 1, y1, x2, y2, c);
    }
    static double ease(double t) {
        t = clamp(t);
        return t * t * (3 - 2 * t);
    }

    /** Begin a window; its unscaled pixel origin is now (0,0). Call close() in a finally/try-resource block. */
    int window(MatrixStack m, int x, int y, int cols, int rows, Sky sky) {
        if (matrices != null) throw new IllegalStateException("Scene already open");
        width = cols * 16; height = rows * 16;
        scale = Math.min(1.0F, Math.max(1, availableWidth) / (float) width);
        previousScissor = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
        GL11.glGetIntegerv(GL11.GL_SCISSOR_BOX, scissorBox);
        previousDepth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        previousDepthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        matrices = m;
        m.push(); m.translate(x, y, 0); m.scale(scale, scale, 1);
        Vector4f a = new Vector4f(0, 0, 0, 1), b = new Vector4f(width, height, 0, 1);
        a.transform(m.peek().getModel()); b.transform(m.peek().getModel());
        double guiScale = mc().getWindow().getScaleFactor();
        int left = (int) Math.ceil(a.getX() * guiScale);
        int right = (int) Math.floor(b.getX() * guiScale);
        int bottom = mc().getWindow().getFramebufferHeight() - (int) Math.floor(b.getY() * guiScale);
        int top = mc().getWindow().getFramebufferHeight() - (int) Math.ceil(a.getY() * guiScale);
        if (previousScissor) {
            left = Math.max(left, scissorBox[0]); right = Math.min(right, scissorBox[0] + scissorBox[2]);
            bottom = Math.max(bottom, scissorBox[1]); top = Math.min(top, scissorBox[1] + scissorBox[3]);
        }
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor(left, bottom, Math.max(0, right - left), Math.max(0, top - bottom));
        flat();
        for (int py = 0; py < height; py++) {
            double p = py / (double) (height - 1);
            int color = sky == Sky.NETHER ? 0xFF4A1A1A : sky == Sky.END ? 0xFF14101C
                    : 0xFF000000 | (mix(0x8A, 0xC4, p) << 16) | (mix(0xB4, 0xDB, p) << 8) | 0xFF;
            DrawableHelper.fill(m, 0, py, width, py + 1, color);
        }
        return (int) Math.ceil(height * scale);
    }
    private static int mix(int a, int b, double p) { return (int) Math.round(a + (b - a) * p); }
    /** 2D の見本を描く前の状態(深度なし・半透明あり・色は白) */
    static void flat() {
        RenderSystem.disableDepthTest(); RenderSystem.depthMask(false);
        DiffuseLighting.disable();
        RenderSystem.enableTexture(); RenderSystem.enableAlphaTest();
        RenderSystem.enableBlend(); RenderSystem.defaultBlendFunc();
        RenderSystem.color4f(1, 1, 1, 1);
    }

    void block(MatrixStack m, Identifier id, int col, int row) {
        block(m, id, col * 16.0F, height - (row + 1) * 16.0F, 1);
    }
    void block(MatrixStack m, Identifier id, float px, float py, float alpha) {
        int tint = id.equals(LEAVES) ? 0x48B518 : 0xFFFFFF;
        sprite(m, SpriteAtlasTexture.BLOCK_ATLAS_TEX, mc().getSpriteAtlas(SpriteAtlasTexture.BLOCK_ATLAS_TEX).apply(id),
                px, py, 16, alpha, tint);
    }
    void crack(MatrixStack m, int col, int row, int stage) {
        Identifier id = CRACKS[Math.max(0, Math.min(9, stage))];
        sprite(m, SpriteAtlasTexture.BLOCK_ATLAS_TEX, mc().getSpriteAtlas(SpriteAtlasTexture.BLOCK_ATLAS_TEX).apply(id),
                col * 16, height - (row + 1) * 16, 16, 1, 0xFFFFFF);
    }
    void item(MatrixStack m, Identifier id, float px, float py, int size) {
        sprite(m, SpriteAtlasTexture.BLOCK_ATLAS_TEX, mc().getSpriteAtlas(SpriteAtlasTexture.BLOCK_ATLAS_TEX).apply(id),
                px, py, size, 1, 0xFFFFFF);
    }
    private static void sprite(MatrixStack m, Identifier atlas, Sprite sprite, float x, float y,
                               int size, float alpha, int tint) {
        if (alpha <= 0) return;
        flat();
        mc().getTextureManager().bindTexture(atlas);
        RenderSystem.color4f(((tint >> 16) & 255) / 255.0F, ((tint >> 8) & 255) / 255.0F,
                (tint & 255) / 255.0F, Math.max(0, Math.min(1, alpha)));
        RenderSystem.disableAlphaTest();
        m.push(); m.translate(x, y, 0);
        DrawableHelper.drawSprite(m, 0, 0, 0, size, size, sprite);
        m.pop(); RenderSystem.enableAlphaTest(); RenderSystem.color4f(1, 1, 1, 1);
    }
    /** クリティカルのパーティクル(critical_hit)。t は 0〜1、中心から外へ飛んで消える */
    void crit(MatrixStack m, float cx, float cy, double t) {
        if (t < 0 || t >= 1) return;
        SpriteAtlasTexture atlas = (SpriteAtlasTexture) mc().getTextureManager().getTexture(SpriteAtlasTexture.PARTICLE_ATLAS_TEX);
        Sprite s = atlas.getSprite(id("particle/critical_hit")); // パーティクルの絵の名前は particle/ から(無いと紫と黒の絵になる)
        for (int i = 0; i < 7; i++) {
            double a = i * 2.39996 + 0.4;
            double r = 3 + t * 12 * (0.7 + (i % 3) * 0.2);
            sprite(m, SpriteAtlasTexture.PARTICLE_ATLAS_TEX, s, (float) (cx + Math.cos(a) * r - 2), (float) (cy + Math.sin(a) * r - 2 + t * 4),
                    4, (float) (1 - t), 0xFFFFFF);
        }
    }
    /** 死んで倒れる角度(LivingEntityRenderer: sqrt((死んでからの tick - 1) / 20 * 1.6) * 90、最大 90)。20 tick で消える */
    static double deathTilt(double deadTicks) {
        return Math.min(1, Math.sqrt(Math.max(0, (deadTicks - 1) / 20 * 1.6))) * 90;
    }
    /** 殴られた mob のノックバック: 7 tick の放物線で、最高 0.5 ブロック。進んだ割合(横は等速)と、高さ(ブロック) */
    static double knockAlong(double ticks) {
        return Math.max(0, Math.min(1, ticks / 7));
    }
    static double knockUp(double ticks) {
        double u = knockAlong(ticks);
        return 4 * 0.5 * u * (1 - u);
    }
    /** 死んだ mob が消えるときの煙(poof。explosion の絵を小さく) */
    void poof(MatrixStack m, float cx, float cy, double t) {
        if (t < 0 || t >= 1) return;
        SpriteAtlasTexture atlas = (SpriteAtlasTexture) mc().getTextureManager().getTexture(SpriteAtlasTexture.PARTICLE_ATLAS_TEX);
        for (int i = 0; i < 4; i++) {
            double a = i * 1.7 + 0.3;
            sprite(m, SpriteAtlasTexture.PARTICLE_ATLAS_TEX, atlas.getSprite(EXPLOSIONS[Math.min(15, (int) (t * 16))]),
                    (float) (cx + Math.cos(a) * 5 - 5), (float) (cy + Math.sin(a) * 4 - 5 - t * 4), 10, 0.8F, 0xFFFFFF);
        }
    }
    void explosion(MatrixStack m, float cx, float cy, int size, double t) {
        if (t < 0 || t >= 1) return;
        SpriteAtlasTexture atlas = (SpriteAtlasTexture) mc().getTextureManager().getTexture(SpriteAtlasTexture.PARTICLE_ATLAS_TEX);
        sprite(m, SpriteAtlasTexture.PARTICLE_ATLAS_TEX, atlas.getSprite(EXPLOSIONS[Math.min(15, (int) (t * 16))]),
                cx - size / 2.0F, cy - size / 2.0F, size, 1, 0xFFFFFF);
    }

    void model(MatrixStack m, Kind kind, float px, float py, boolean facingRight, Pose pose) {
        EntityModel<?> model;
        Identifier texture;
        switch (kind) {
            case CREEPER: model = Models.CREEPER; texture = id("textures/entity/creeper/creeper.png"); break;
            case ZOMBIE: model = Models.ZOMBIE; texture = id("textures/entity/zombie/zombie.png"); break;
            case PIGLIN: model = Models.PIGLIN; texture = id("textures/entity/piglin/piglin.png"); break;
            default: model = Models.PLAYER; texture = id("textures/entity/steve.png");
        }
        model.child = false; model.riding = false; model.handSwingProgress = 0;
        float stride = (float) Math.sin(pose.walk * Math.PI * 2) * 0.65F;
        if (model instanceof BipedEntityModel) {
            BipedEntityModel<?> biped = (BipedEntityModel<?>) model;
            for (ModelPart part : new ModelPart[]{biped.head, biped.torso, biped.leftArm, biped.rightArm, biped.leftLeg, biped.rightLeg}) reset(part);
            biped.isSneaking = false;
            biped.leftLeg.pitch = stride; biped.rightLeg.pitch = -stride;
            biped.leftArm.pitch = -stride; biped.rightArm.pitch = stride;
            if (kind == Kind.ZOMBIE) biped.leftArm.pitch = biped.rightArm.pitch = -(float) Math.PI / 2;
            if (pose.swing > 0) biped.rightArm.pitch = -(float) (Math.sin(ease(pose.swing) * Math.PI) * 2.4D);
            biped.helmet.copyPositionAndRotation(biped.head);
            if (model instanceof PlayerEntityModel) {
                PlayerEntityModel<?> player = (PlayerEntityModel<?>) model;
                player.leftSleeve.copyPositionAndRotation(player.leftArm); player.rightSleeve.copyPositionAndRotation(player.rightArm);
                player.leftPantLeg.copyPositionAndRotation(player.leftLeg); player.rightPantLeg.copyPositionAndRotation(player.rightLeg);
                player.jacket.copyPositionAndRotation(player.torso);
            }
            if (kind == Kind.PIGLIN) {
                Models.PIGLIN.leftEar.roll = 0.5235988F; Models.PIGLIN.rightEar.roll = -0.5235988F;
            }
        } else {
            int i = 0;
            for (ModelPart part : Models.CREEPER.getParts()) {
                reset(part);
                if (i >= 2) part.pitch = (i == 2 || i == 5) ? stride : -stride;
                i++;
            }
        }
        float unit = 16;
        float swell = (float) Math.max(0, Math.min(1, pose.swell));
        VertexConsumerProvider.Immediate vertices = mc().getBufferBuilders().getEntityVertexConsumers();
        vertices.draw();
        m.push();
        try {
            m.translate(px, py, 200);
            if (pose.tilt != 0) {
                m.multiply(Vector3f.POSITIVE_Z.getDegreesQuaternion(facingRight ? -pose.tilt : pose.tilt));
            }
            // CreeperEntityRenderer.scale と同じ: 膨らみは 横 1 + 0.4 / 縦 1 + 0.1(swell は fuse^4)
            m.scale(unit * (1 + swell * 0.4F), unit * (1 + swell * 0.1F), -unit * (1 + swell * 0.4F));
            m.multiply(Vector3f.POSITIVE_Y.getDegreesQuaternion(facingRight ? -90 : 90));
            m.translate(0, -1.5D, 0);
            RenderSystem.enableDepthTest(); RenderSystem.depthMask(true);
            DiffuseLighting.enableGuiDepthLighting(); DiffuseLighting.enable();
            int overlay = OverlayTexture.getUv((float) pose.white, pose.hurt);
            model.render(m, vertices.getBuffer(model.getLayer(texture)), 0xF000F0, overlay, 1, 1, 1, 1);
            vertices.draw();
        } finally {
            m.pop(); DiffuseLighting.disableGuiDepthLighting(); flat();
        }
    }
    private static void reset(ModelPart part) { part.pitch = part.yaw = part.roll = 0; }

    void text(MatrixStack m, String value, int x, int y, float size, int color) {
        flat(); m.push(); m.translate(x, y, 300); m.scale(size, size, 1);
        mc().textRenderer.draw(m, value, 0, 0, color); m.pop();
    }
    /** HUD helpers take screen coordinates and are called outside a scene window. */
    static void hudItem(MatrixStack m, ItemStack stack, int x, int y, int ring, String number,
                        int numberColor, double gauge, int gaugeColor) {
        IconHud.itemWithRing(mc(), stack, x, y, ring);
        if (number != null) IconHud.number(m, mc().textRenderer, number, x, y, numberColor);
        if (!Double.isNaN(gauge)) IconHud.gauge(m, x, y + 17, gauge, gaugeColor);
    }

    /** 縁取りがゲージのアイコン(燃焼時間) */
    static void hudLevelItem(MatrixStack m, ItemStack stack, int x, int y, int ring, String number, int numberColor, double level) {
        IconHud.itemWithLevelRing(mc(), stack, x, y, ring, level);
        if (number != null) IconHud.number(m, mc().textRenderer, number, x, y, numberColor);
    }

    @Override public void close() {
        if (matrices == null) return;
        flat();
        DrawableHelper.fill(matrices, 0, 0, width, 1, 0x40FFFFFF);
        DrawableHelper.fill(matrices, 0, height - 1, width, height, 0x40FFFFFF);
        DrawableHelper.fill(matrices, 0, 0, 1, height, 0x40FFFFFF);
        DrawableHelper.fill(matrices, width - 1, 0, width, height, 0x40FFFFFF);
        matrices.pop(); matrices = null;
        GL11.glScissor(scissorBox[0], scissorBox[1], scissorBox[2], scissorBox[3]);
        if (previousScissor) GL11.glEnable(GL11.GL_SCISSOR_TEST); else GL11.glDisable(GL11.GL_SCISSOR_TEST);
        RenderSystem.depthMask(previousDepthMask);
        if (previousDepth) RenderSystem.enableDepthTest(); else RenderSystem.disableDepthTest();
    }
}
