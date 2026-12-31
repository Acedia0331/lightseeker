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
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Matrix4f;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.RayTraceContext;

import java.util.Locale;

/**
 * ダメージを受けた mob の頭の上に、ハートと残り体力を出す。壁越しには出さない。
 * ただし、mob は見えていて、頭のすぐ上のブロックに表示が埋まるときは、ブロックを透かして出す。
 * 体力はバニラがクライアントへ送っている値なので、マルチプレイでも出る
 */
public final class MobHealthRenderer {
    private static final double RANGE = 16.0D;
    /** 1px の大きさ(ブロック)。バニラの名札(EntityRenderer.renderLabelIfPresent)と同じで、距離で変えない */
    private static final float SCALE = 0.025F;
    /** 文字の下端の高さ(頭の上から)。名札があるときはその上 */
    private static final double ABOVE = 0.25D, ABOVE_NAME = 0.8D;
    private static final int HEART = 9, GAP = 2;

    private MobHealthRenderer() {
    }

    public static void render() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (!PracticeConfig.mobHealth || mc.world == null || mc.player == null || mc.options.hudHidden) {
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
            Box b = TrajectoryRenderer.renderBox(e);
            double up = above(mc, e);
            float health = ((LivingEntity) e).getHealth();
            boolean through = buried(mc, b, up, width(mc.textRenderer, health) * SCALE) && visible(mc, cam, b);
            MatrixStack ms = new MatrixStack();
            ms.multiply(Vector3f.POSITIVE_X.getDegreesQuaternion(camera.getPitch()));
            ms.multiply(Vector3f.POSITIVE_Y.getDegreesQuaternion(camera.getYaw() + 180.0F));
            ms.translate((b.minX + b.maxX) / 2.0D - cam.x, b.maxY + up - cam.y, (b.minZ + b.maxZ) / 2.0D - cam.z);
            ms.multiply(camera.getRotation());
            ms.scale(-SCALE, -SCALE, SCALE);
            if (through) {
                labelThrough(ms, vcp, mc.textRenderer, health);
            } else {
                label(ms, vcp, mc.textRenderer, health);
            }
        }
        vcp.draw();
        RenderSystem.popMatrix();
    }

    /** この mob に体力を出しているときの、表示の上端の高さ(頭の上から)。出していなければ 0 */
    static double top(MinecraftClient mc, Entity e) {
        if (!PracticeConfig.mobHealth || !shown(mc, e)) {
            return 0.0D;
        }
        return above(mc, e) + HEART * SCALE;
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

    /** 頭の上から表示の上端までに、ブロックがあるか。横の壁は数えない(mob の幅より外は見ない) */
    private static boolean buried(MinecraftClient mc, Box b, double up, double width) {
        double x = (b.minX + b.maxX) / 2.0D, z = (b.minZ + b.maxZ) / 2.0D;
        double half = Math.min(width, b.maxX - b.minX) / 2.0D - 0.01D;
        Box space = new Box(x - half, b.maxY, z - half, x + half, b.maxY + up + HEART * SCALE, z + half);
        return !mc.world.getBlockCollisions(null, space).allMatch(VoxelShape::isEmpty);
    }

    /** mob の体のどこかが、ブロックに隠れずに見えるか(ガラスは透ける) */
    private static boolean visible(MinecraftClient mc, Vec3d cam, Box b) {
        double x = (b.minX + b.maxX) / 2.0D, z = (b.minZ + b.maxZ) / 2.0D;
        double dx = x - cam.x, dz = z - cam.z, d = Math.max(1.0E-4D, Math.sqrt(dx * dx + dz * dz));
        double side = (b.maxX - b.minX) * 0.45D;
        for (double h : new double[]{0.9D, 0.5D, 0.1D}) {
            double y = b.minY + (b.maxY - b.minY) * h;
            for (int i = -1; i <= 1; i++) {
                Vec3d to = new Vec3d(x - dz / d * side * i, y, z + dx / d * side * i);
                if (mc.world.rayTrace(new RayTraceContext(cam, to, RayTraceContext.ShapeType.VISUAL,
                        RayTraceContext.FluidHandling.NONE, mc.player)).getType() == HitResult.Type.MISS) {
                    return true;
                }
            }
        }
        return false;
    }

    private static double above(MinecraftClient mc, Entity e) {
        return e.hasCustomName() && (e.isCustomNameVisible() || e == mc.targetedEntity) ? ABOVE_NAME : ABOVE;
    }

    /** 小数第1位まで。端数がなければ整数。生きている間は 0 にしない */
    static String text(float health) {
        long tenths = Math.max(1L, Math.round(health * 10.0D));
        return tenths % 10 == 0 ? String.valueOf(tenths / 10) : String.format(Locale.ROOT, "%.1f", tenths / 10.0D);
    }

    /** 原点を下端の中央にして描く(設定画面の見本からも使う) */
    public static void label(MatrixStack ms, VertexConsumerProvider vcp, TextRenderer tr, float health) {
        String s = text(health);
        float x = -width(tr, health) / 2.0F;
        VertexConsumer v = vcp.getBuffer(RenderLayer.getText(DrawableHelper.GUI_ICONS_TEXTURE));
        Matrix4f at = ms.peek().getModel().copy();
        heart(v, at, x, 16); // 縁
        at.addToLastColumn(new Vector3f(0.0F, 0.0F, 0.03F)); // 文字の影と同じだけ手前に
        heart(v, at, x, 52);
        tr.draw(s, x + HEART + GAP, -8.0F, 0xFFFFFFFF, true, ms.peek().getModel(), vcp, false, 0, 0xF000F0);
    }

    /** label と同じ見た目で、ブロックを透かして描く */
    private static void labelThrough(MatrixStack ms, VertexConsumerProvider.Immediate vcp, TextRenderer tr, float health) {
        String s = text(health);
        float x = -width(tr, health) / 2.0F;
        Matrix4f at = ms.peek().getModel();
        RenderLayer icons = RenderLayer.getTextSeeThrough(DrawableHelper.GUI_ICONS_TEXTURE);
        // 同じ束の中では描く順番が入れ替わるので、縁と影を描き切ってから中身と文字を描く
        vcp.draw();
        RenderSystem.disableDepthTest(); // 透かすレイヤーは、深度テストを自分では切らない
        heart(vcp.getBuffer(icons), at, x, 16);
        tr.draw(s, x + HEART + GAP + 1.0F, -7.0F, 0xFF3F3F3F, false, at, vcp, true, 0, 0xF000F0);
        vcp.draw();
        heart(vcp.getBuffer(icons), at, x, 52);
        tr.draw(s, x + HEART + GAP, -8.0F, 0xFFFFFFFF, false, at, vcp, true, 0, 0xF000F0);
        vcp.draw();
        RenderSystem.enableDepthTest();
    }

    private static int width(TextRenderer tr, float health) {
        return HEART + GAP + tr.getWidth(text(health));
    }

    private static void heart(VertexConsumer v, Matrix4f at, float x, int u) {
        float u1 = u / 256.0F, u2 = (u + HEART) / 256.0F, v2 = HEART / 256.0F;
        v.vertex(at, x, -HEART, 0.0F).color(255, 255, 255, 255).texture(u1, 0.0F).light(0xF000F0).next();
        v.vertex(at, x, 0.0F, 0.0F).color(255, 255, 255, 255).texture(u1, v2).light(0xF000F0).next();
        v.vertex(at, x + HEART, 0.0F, 0.0F).color(255, 255, 255, 255).texture(u2, v2).light(0xF000F0).next();
        v.vertex(at, x + HEART, -HEART, 0.0F).color(255, 255, 255, 255).texture(u2, 0.0F).light(0xF000F0).next();
    }
}
