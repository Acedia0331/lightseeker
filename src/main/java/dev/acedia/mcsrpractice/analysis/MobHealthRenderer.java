package dev.acedia.mcsrpractice.analysis;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.acedia.mcsrpractice.config.PracticeConfig;
import dev.acedia.mcsrpractice.projectile.TrajectoryRenderer;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawableHelper;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.util.math.Vector3f;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.boss.WitherEntity;
import net.minecraft.entity.boss.dragon.EnderDragonEntity;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Matrix4f;
import net.minecraft.util.math.Vec3d;

import java.util.Locale;

/**
 * ダメージを受けた mob の頭の上に、ハートと残り体力を出す。壁越しには出さない。
 * 体力はバニラがクライアントへ送っている値なので、マルチプレイでも出る
 */
public final class MobHealthRenderer {
    private static final double RANGE = 32.0D;
    /** この距離までは大きさを変えず、離れたら同じ大きさに見えるように広げる(SpawnerRenderer と同じ) */
    private static final double FULL_SIZE = 5.0D;
    /** 文字の下端の高さ(頭の上から)。名札があるときはその上 */
    private static final double ABOVE = 0.25D, ABOVE_NAME = 0.8D;
    private static final int HEART = 9, GAP = 2;

    private MobHealthRenderer() {
    }

    public static void render() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (!PracticeConfig.mobHealth || mc.world == null || mc.player == null) {
            return;
        }
        Camera camera = mc.gameRenderer.getCamera();
        Vec3d cam = camera.getPos();
        VertexConsumerProvider.Immediate vcp = mc.getBufferBuilders().getEntityVertexConsumers();
        RenderSystem.pushMatrix();
        RenderSystem.loadIdentity();
        for (Entity e : mc.world.getEntities()) {
            if (!shown(mc, e)) {
                continue;
            }
            Vec3d at = anchor(mc, e);
            float scale = scale(at.distanceTo(cam));
            MatrixStack ms = new MatrixStack();
            ms.multiply(Vector3f.POSITIVE_X.getDegreesQuaternion(camera.getPitch()));
            ms.multiply(Vector3f.POSITIVE_Y.getDegreesQuaternion(camera.getYaw() + 180.0F));
            ms.translate(at.x - cam.x, at.y - cam.y, at.z - cam.z);
            ms.multiply(camera.getRotation());
            ms.scale(-scale, -scale, scale);
            label(ms, vcp, mc.textRenderer, ((LivingEntity) e).getHealth());
        }
        vcp.draw();
        RenderSystem.popMatrix();
    }

    /** この mob に体力を出しているときの、表示の上端の高さ(頭の上から)。出していなければ 0 */
    static double top(MinecraftClient mc, Entity e) {
        if (!PracticeConfig.mobHealth || !shown(mc, e)) {
            return 0.0D;
        }
        return above(mc, e) + HEART * scale(anchor(mc, e).distanceTo(mc.gameRenderer.getCamera().getPos()));
    }

    private static boolean shown(MinecraftClient mc, Entity e) {
        // エンダードラゴンとウィザーは体力バーがある
        if (!(e instanceof LivingEntity) || e instanceof PlayerEntity || e instanceof ArmorStandEntity
                || e instanceof EnderDragonEntity || e instanceof WitherEntity) {
            return false;
        }
        LivingEntity mob = (LivingEntity) e;
        return mob.getHealth() > 0.0F && mob.getHealth() < mob.getMaxHealth()
                && !mob.isInvisibleTo(mc.player) && mob != mc.player.getRootVehicle()
                && mob.squaredDistanceTo(mc.gameRenderer.getCamera().getPos()) <= RANGE * RANGE;
    }

    private static Vec3d anchor(MinecraftClient mc, Entity e) {
        Box b = TrajectoryRenderer.renderBox(e);
        return new Vec3d((b.minX + b.maxX) / 2.0D, b.maxY + above(mc, e), (b.minZ + b.maxZ) / 2.0D);
    }

    private static double above(MinecraftClient mc, Entity e) {
        return e.hasCustomName() && (e.isCustomNameVisible() || e == mc.targetedEntity) ? ABOVE_NAME : ABOVE;
    }

    private static float scale(double distance) {
        return 0.025F * (float) Math.max(1.0D, distance / FULL_SIZE);
    }

    /** 小数第1位まで。端数がなければ整数。生きている間は 0 にしない */
    static String text(float health) {
        long tenths = Math.max(1L, Math.round(health * 10.0D));
        return tenths % 10 == 0 ? String.valueOf(tenths / 10) : String.format(Locale.ROOT, "%.1f", tenths / 10.0D);
    }

    /** 原点を下端の中央にして描く(設定画面の見本からも使う) */
    public static void label(MatrixStack ms, VertexConsumerProvider vcp, TextRenderer tr, float health) {
        String s = text(health);
        float x = -(HEART + GAP + tr.getWidth(s)) / 2.0F;
        VertexConsumer v = vcp.getBuffer(RenderLayer.getText(DrawableHelper.GUI_ICONS_TEXTURE));
        Matrix4f at = ms.peek().getModel().copy();
        heart(v, at, x, 16); // 縁
        at.addToLastColumn(new Vector3f(0.0F, 0.0F, 0.03F)); // 文字の影と同じだけ手前に
        heart(v, at, x, 52);
        tr.draw(s, x + HEART + GAP, -8.0F, 0xFFFFFFFF, true, ms.peek().getModel(), vcp, false, 0, 0xF000F0);
    }

    private static void heart(VertexConsumer v, Matrix4f at, float x, int u) {
        float u1 = u / 256.0F, u2 = (u + HEART) / 256.0F, v2 = HEART / 256.0F;
        v.vertex(at, x, -HEART, 0.0F).color(255, 255, 255, 255).texture(u1, 0.0F).light(0xF000F0).next();
        v.vertex(at, x, 0.0F, 0.0F).color(255, 255, 255, 255).texture(u1, v2).light(0xF000F0).next();
        v.vertex(at, x + HEART, 0.0F, 0.0F).color(255, 255, 255, 255).texture(u2, v2).light(0xF000F0).next();
        v.vertex(at, x + HEART, -HEART, 0.0F).color(255, 255, 255, 255).texture(u2, 0.0F).light(0xF000F0).next();
    }
}
