package dev.acedia.mcsrpractice.mixin;

import dev.acedia.mcsrpractice.visual.LavaVision;
import net.minecraft.client.render.BackgroundRenderer;
import net.minecraft.client.render.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 溶岩の中の濃い霧を水中のような霧に(LavaVision)、水の中の霧の濃さを設定に(WaterVision、) */
@Mixin(BackgroundRenderer.class)
public abstract class BackgroundRendererMixin {
    @Inject(method = "applyFog", at = @At("TAIL"), require = 0)
    private static void mcsrpractice$lavaFog(Camera camera, BackgroundRenderer.FogType fogType, float viewDistance,
                                             boolean thickFog, CallbackInfo ci) {
        LavaVision.afterFog(camera, viewDistance);
        dev.acedia.mcsrpractice.visual.WaterVision.afterFog(camera);
    }
}
