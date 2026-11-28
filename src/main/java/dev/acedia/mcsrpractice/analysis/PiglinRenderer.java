package dev.acedia.mcsrpractice.analysis;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.acedia.mcsrpractice.config.PracticeConfig;
import dev.acedia.mcsrpractice.projectile.TrajectoryRenderer;
import dev.acedia.mcsrpractice.state.ServerView;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.model.json.ModelTransformation;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.util.math.Vector3f;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.opengl.GL11;

import java.util.Map;

/**
 * ピグリンの表示(⑤)。画面ではなくピグリンそのものに付ける。
 * - 敵対しているピグリン: 頭の上に原因のアイコン(光らせるのは MobGlow)
 *   (チェスト = チェスト等を開けた / 金ブロック = 金のブロックを壊した / 剣 = 攻撃した / 金のヘルメット = 金の防具なし。分からなければ出さない)
 * - 金を眺めているピグリン: 頭の上に金色の線。短くなって消えた瞬間に交易の品を落とす
 */
public final class PiglinRenderer {
    private static final int[] ADMIRE = {255, 215, 40};
    private static final ItemStack CHEST = new ItemStack(Items.CHEST);
    private static final ItemStack GOLD_BLOCK = new ItemStack(Items.GOLD_BLOCK);
    private static final ItemStack SWORD = new ItemStack(Items.IRON_SWORD);
    private static final ItemStack HELMET = new ItemStack(Items.GOLDEN_HELMET);

    private PiglinRenderer() {
    }

    public static void render() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null || mc.player == null || !PracticeConfig.piglinDisplay) {
            return;
        }
        PiglinMonitor pm = PiglinMonitor.INSTANCE;
        if (pm.snapshotWorld == null || pm.snapshotWorld != ServerView.world(mc)) {
            return;
        }
        Map<Integer, PiglinMonitor.Info> snap = pm.snapshot;
        if (snap.isEmpty()) {
            return;
        }
        Camera camera = mc.gameRenderer.getCamera();
        Vec3d cam = camera.getPos();

        // 線(眺めている残り時間)
        RenderSystem.matrixMode(GL11.GL_MODELVIEW);
        RenderSystem.pushMatrix();
        RenderSystem.loadIdentity();
        RenderSystem.rotatef(camera.getPitch(), 1.0F, 0.0F, 0.0F);
        RenderSystem.rotatef(camera.getYaw() + 180.0F, 0.0F, 1.0F, 0.0F);
        RenderSystem.disableTexture();
        RenderSystem.disableLighting();
        RenderSystem.disableFog();
        RenderSystem.disableAlphaTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(false);
        RenderSystem.disableDepthTest();
        RenderSystem.lineWidth(2.0F);
        // カメラから見て横向きのベクトル(線を画面に平行に引く)
        double yawR = Math.toRadians(camera.getYaw());
        double rx = -Math.cos(yawR);
        double rz = -Math.sin(yawR);
        for (Map.Entry<Integer, PiglinMonitor.Info> en : snap.entrySet()) {
            Entity e = mc.world.getEntityById(en.getKey());
            if (e == null) {
                continue;
            }
            PiglinMonitor.Info in = en.getValue();
            Box b = TrajectoryRenderer.renderBox(e);
            // 怒っているピグリンは枠ではなく発光で出す(MobGlow)
            if (in.admireLeft >= 0 && PracticeConfig.piglinAdmireLine) {
                double t = MathHelper.clamp(in.admireLeft / (double) PiglinMonitor.ADMIRE_TICKS, 0.0D, 1.0D);
                double half = 0.45D * t;
                double cx = (b.minX + b.maxX) / 2.0D;
                double cz = (b.minZ + b.maxZ) / 2.0D;
                double y = b.maxY + 0.25D;
                TrajectoryRenderer.drawBox(cam, cx - rx * half, y, cz - rz * half, cx + rx * half, y, cz + rz * half, ADMIRE, 255);
            }
        }
        RenderSystem.enableDepthTest();
        RenderSystem.lineWidth(1.0F);
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
        RenderSystem.enableAlphaTest();
        RenderSystem.enableTexture();
        RenderSystem.popMatrix();

        // 敵対の原因のアイコン(常にカメラの方を向く)
        VertexConsumerProvider.Immediate vcp = mc.getBufferBuilders().getEntityVertexConsumers();
        RenderSystem.pushMatrix();
        RenderSystem.loadIdentity();
        for (Map.Entry<Integer, PiglinMonitor.Info> en : snap.entrySet()) {
            PiglinMonitor.Info in = en.getValue();
            // 理由が分からないとき(Cause.OTHER)はアイコンを出さない
            if (!in.angry || in.cause == null || in.cause == PiglinMonitor.Cause.OTHER || !PracticeConfig.piglinAngryIcon) {
                continue;
            }
            Entity e = mc.world.getEntityById(en.getKey());
            if (e == null) {
                continue;
            }
            Box b = TrajectoryRenderer.renderBox(e);
            MatrixStack ms = new MatrixStack();
            ms.multiply(Vector3f.POSITIVE_X.getDegreesQuaternion(camera.getPitch()));
            ms.multiply(Vector3f.POSITIVE_Y.getDegreesQuaternion(camera.getYaw() + 180.0F));
            ms.translate((b.minX + b.maxX) / 2.0D - cam.x, b.maxY + 0.55D - cam.y, (b.minZ + b.maxZ) / 2.0D - cam.z);
            ms.multiply(camera.getRotation());
            ms.scale(0.4F, 0.4F, 0.4F);
            mc.getItemRenderer().renderItem(icon(in.cause), ModelTransformation.Mode.FIXED, 0xF000F0,
                    OverlayTexture.DEFAULT_UV, ms, vcp);
        }
        vcp.draw();
        RenderSystem.popMatrix();
    }

    private static ItemStack icon(PiglinMonitor.Cause c) {
        switch (c) {
            case CHEST:
                return CHEST;
            case GOLD_BLOCK:
                return GOLD_BLOCK;
            case ATTACKED:
                return SWORD;
            case NO_GOLD:
                return HELMET;
            default:
                return ItemStack.EMPTY;
        }
    }
}
