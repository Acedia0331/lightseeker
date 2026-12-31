package dev.acedia.mcsrpractice.analysis;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.acedia.mcsrpractice.config.PracticeConfig;
import dev.acedia.mcsrpractice.state.ServerView;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.util.math.Vector3f;
import net.minecraft.util.math.Vec3d;

import java.util.Locale;

/** スポナーの上の文字(壁越し): 湧ける場所の割合(ブレイズだけ)と、次に湧くまでの秒数 */
public final class SpawnerRenderer {
    /** 1px の大きさ(ブロック)。バニラの名札と同じで、距離で変えない */
    private static final float SCALE = 0.025F;

    private SpawnerRenderer() {
    }

    public static void render() {
        MinecraftClient mc = MinecraftClient.getInstance();
        SpawnerMonitor.Snapshot s = SpawnerMonitor.INSTANCE.current;
        if (mc.world == null || mc.player == null || s == null || PracticeConfig.spawnerMode != PracticeConfig.DisplayLevel.ICON
                || s.world != ServerView.world(mc) || System.currentTimeMillis() - s.ms >= 1500L) {
            return;
        }
        Camera camera = mc.gameRenderer.getCamera();
        Vec3d cam = camera.getPos();
        double dx = s.pos.getX() + 0.5D - cam.x;
        double dy = s.pos.getY() + 1.4D - cam.y;
        double dz = s.pos.getZ() + 0.5D - cam.z;
        MatrixStack ms = new MatrixStack();
        ms.multiply(Vector3f.POSITIVE_X.getDegreesQuaternion(camera.getPitch()));
        ms.multiply(Vector3f.POSITIVE_Y.getDegreesQuaternion(camera.getYaw() + 180.0F));
        ms.translate(dx, dy, dz);
        ms.multiply(camera.getRotation());
        ms.scale(-SCALE, -SCALE, SCALE);

        VertexConsumerProvider.Immediate vcp = mc.getBufferBuilders().getEntityVertexConsumers();
        RenderSystem.pushMatrix();
        RenderSystem.loadIdentity();
        RenderSystem.disableDepthTest(); // 透かすレイヤーは、深度テストを自分では切らない
        label(ms, vcp, mc.textRenderer, s.spawnDelay / 20.0D, s.open, s.color());
        RenderSystem.enableDepthTest();
        RenderSystem.popMatrix();
    }

    /** 秒数の色: 緑 = 湧ける / 赤 = 周りが満杯で湧かない / 灰 = 遠すぎて止まっている */
    public static int color(boolean inRange, boolean full) {
        return !inRange ? 0xFF808080 : full ? 0xFFFF4040 : 0xFF40E060;
    }

    /** 原点を下端の中央にして描く(設定画面の見本からも使う)。open が NaN なら秒数だけ */
    public static void label(MatrixStack ms, VertexConsumerProvider.Immediate vcp, TextRenderer tr, double seconds, double open, int color) {
        String left = String.format(Locale.ROOT, "%.1fs", seconds);
        // 同じ束の中では描く順番が入れ替わるので、影を描き切ってから文字を描く
        for (int shadow = 1; shadow >= 0; shadow--) {
            line(tr, ms, vcp, left, -8, shadow, color);
            if (!Double.isNaN(open)) {
                line(tr, ms, vcp, SpawnSpace.percent(open) + "%", -18, shadow, 0xFFFFFFFF);
            }
            vcp.draw();
        }
    }

    private static void line(TextRenderer tr, MatrixStack ms, VertexConsumerProvider vcp, String text, int y, int shadow, int color) {
        tr.draw(text, -tr.getWidth(text) / 2.0F + shadow, y + shadow, shadow == 1 ? 0xFF202020 : color, false,
                ms.peek().getModel(), vcp, true, 0, 0xF000F0);
    }
}
