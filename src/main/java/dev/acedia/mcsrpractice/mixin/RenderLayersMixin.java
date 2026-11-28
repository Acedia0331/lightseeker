package dev.acedia.mcsrpractice.mixin;

import dev.acedia.mcsrpractice.visual.LavaVision;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.fluid.FluidState;
import net.minecraft.tag.FluidTags;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 溶岩を半透明の描き方にする(バニラは不透明) */
@Mixin(RenderLayers.class)
public abstract class RenderLayersMixin {
    @Inject(method = "getFluidLayer", at = @At("HEAD"), cancellable = true, require = 0)
    private static void mcsrpractice$lavaLayer(FluidState state, CallbackInfoReturnable<RenderLayer> cir) {
        if (LavaVision.translucentLayer() && state.isIn(FluidTags.LAVA)) {
            cir.setReturnValue(RenderLayer.getTranslucent());
        }
    }
}
