package dev.acedia.mcsrpractice.mixin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.hud.InGameOverlayRenderer;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 燃えているとき一人称で画面に出る炎を下にずらす。
 * - 炎の高さ: 画面の下端から炎の先までの見えている高さ(0.46)の何%を見せるか。0% なら描かない。
 *   renderFireOverlay は手と同じ画角(70°)で z = -0.5 に描くので、画面の下端は y = -tan(35°)×0.5 ≈ -0.35。
 *   板の上端は 0.5 - 0.3 = 0.2 だが、テクスチャの上の方は透明で、炎の先は y ≈ +0.13 まで
 *   (測定: 暗い地面を背景に、各高さ 16 コマの一番高い炎。25% ごとに画面の高さの約 13% ずつ等間隔に下がる)
 */
@Mixin(InGameOverlayRenderer.class)
public abstract class InGameOverlayRendererMixin {
    private static final double VISIBLE_HEIGHT = 0.46D;

    @Inject(method = "renderFireOverlay", at = @At("HEAD"), cancellable = true, require = 0)
    private static void mcsrpractice$fireDown(MinecraftClient client, MatrixStack matrices, CallbackInfo ci) {
        int height = dev.acedia.mcsrpractice.config.PracticeConfig.fireHeightNow();
        if (height <= 0) {
            ci.cancel(); // push する前に止める(RETURN の pop は呼ばれない)
            return;
        }
        matrices.push();
        double down = (100 - height) / 100.0D * VISIBLE_HEIGHT;
        if (down > 0.0D) {
            matrices.translate(0.0D, -down, 0.0D);
        }
    }

    @Inject(method = "renderFireOverlay", at = @At("RETURN"), require = 0)
    private static void mcsrpractice$fireDownEnd(MinecraftClient client, MatrixStack matrices, CallbackInfo ci) {
        matrices.pop();
    }
}
