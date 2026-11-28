package dev.acedia.mcsrpractice.mixin;

import dev.acedia.mcsrpractice.speed.GameSpeed;
import net.minecraft.client.render.RenderTickCounter;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** スローモーション: クライアントの 1 tick の長さ(50ms)を 50 / 速さ にする。GameSpeed */
@Mixin(RenderTickCounter.class)
public abstract class RenderTickCounterMixin {
    @Shadow
    @Final
    private float tickTime;

    @Redirect(method = "beginRenderTick", at = @At(value = "FIELD", target = "Lnet/minecraft/client/render/RenderTickCounter;tickTime:F"), require = 0)
    private float mcsrpractice$tickTime(RenderTickCounter self) {
        return GameSpeed.clientTickTime(this.tickTime);
    }
}
