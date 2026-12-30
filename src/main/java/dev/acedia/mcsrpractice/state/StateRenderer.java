package dev.acedia.mcsrpractice.state;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.acedia.mcsrpractice.config.PracticeConfig;
import dev.acedia.mcsrpractice.projectile.TrajectoryRenderer;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EyeOfEnderEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.opengl.GL11;

import java.util.List;

/** 幽霊ブロック(紫)、投げたアイの同期状態、無敵中のモブ(赤)、ボート測量の答えの線。壁越しでも見える */
public final class StateRenderer {
    private static final int[] GHOST = {255, 60, 255};
    private static final int[] ANSWER = {80, 230, 255};

    private StateRenderer() {
    }

    public static void render() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null || mc.player == null) {
            return;
        }
        List<BlockPos> ghosts = PracticeConfig.ghostBlocks
                ? SyncMonitor.INSTANCE.ghosts : java.util.Collections.<BlockPos>emptyList();
        // F3+B が ON なら、アイとモブの枠は当たり判定そのものの色を変える(HitboxColors)ので、ここでは描かない
        boolean vanillaBoxes = HitboxColors.vanillaHitboxes();
        List<BoatEye.Target> eyes = PracticeConfig.eyeSyncOutline && !vanillaBoxes
                ? BoatEye.recentEyes() : java.util.Collections.<BoatEye.Target>emptyList();
        BoatEye.Target answer = null;
        List<dev.acedia.mcsrpractice.analysis.SilverfishFinder.Spawner> silverfish = PracticeConfig.silverfishFinder && PracticeConfig.silverfishBox
                ? dev.acedia.mcsrpractice.analysis.SilverfishFinder.INSTANCE.boxedSpawners(mc.gameRenderer.getCamera().getPos())
                : java.util.Collections.<dev.acedia.mcsrpractice.analysis.SilverfishFinder.Spawner>emptyList();
        if (ghosts.isEmpty() && eyes.isEmpty() && answer == null && silverfish.isEmpty()) {
            return;
        }
        Camera camera = mc.gameRenderer.getCamera();
        Vec3d cam = camera.getPos();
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
        for (BlockPos b : ghosts) {
            TrajectoryRenderer.drawBox(cam, b.getX() + 0.02D, b.getY() + 0.02D, b.getZ() + 0.02D,
                    b.getX() + 0.98D, b.getY() + 0.98D, b.getZ() + 0.98D, GHOST, 200);
        }
        // 投げたエンダーアイ: 投げた瞬間に同期していたかで色分け(緑 = 同期 / 黄 = わずか / 赤 = デシンク)
        for (BoatEye.Target t : eyes) {
            if (t.sync == null) {
                continue;
            }
            Entity e = mc.world.getEntityById(t.eyeId);
            if (!(e instanceof EyeOfEnderEntity)) {
                continue;
            }
            if (BoatEye.eyeTargetFor(mc, e) == null) {
                continue; // 別ワールドの記録(同じIDの別のアイ)は囲まない
            }
            Box b = TrajectoryRenderer.renderBox(e);
            TrajectoryRenderer.drawBox(cam, b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ, t.sync.rgb, 230);
        }
        // 探知したスポナー(壁越し)。種類の色で囲む
        for (dev.acedia.mcsrpractice.analysis.SilverfishFinder.Spawner sp : silverfish) {
            BlockPos b = sp.pos;
            int c = sp.kind.color;
            TrajectoryRenderer.drawBox(cam, b.getX() - 0.05D, b.getY() - 0.05D, b.getZ() - 0.05D,
                    b.getX() + 1.05D, b.getY() + 1.05D, b.getZ() + 1.05D,
                    new int[]{(c >> 16) & 0xFF, (c >> 8) & 0xFF, c & 0xFF}, 255);
        }
        // 無敵時間中のモブは枠ではなく発光で出す(MobGlow)
        // 練習用の答え: 今の位置から見た、アイが飛んでいく先(サーバーが moveTowards に渡した座標)の方向
        if (answer != null) {
            double dx = answer.stronghold.getX() - cam.x;
            double dz = answer.stronghold.getZ() - cam.z;
            double len = Math.sqrt(dx * dx + dz * dz);
            if (len > 1.0E-3D) {
                double qx = cam.x + dx / len * 64.0D;
                double qz = cam.z + dz / len * 64.0D;
                RenderSystem.lineWidth(1.0F);
                TrajectoryRenderer.drawBox(cam, qx, cam.y - 48.0D, qz, qx, cam.y + 48.0D, qz, ANSWER, 255);
            }
        }
        RenderSystem.enableDepthTest();
        RenderSystem.lineWidth(1.0F);
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
        RenderSystem.enableAlphaTest();
        RenderSystem.enableTexture();
        RenderSystem.popMatrix();
    }
}
