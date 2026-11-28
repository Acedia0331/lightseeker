package dev.acedia.mcsrpractice.mixin;

import dev.acedia.mcsrpractice.state.MobGlow;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 発光の輪郭の色(MobGlow) */
@Mixin(Entity.class)
public abstract class EntityGlowMixin {
    @Inject(method = "getTeamColorValue", at = @At("HEAD"), cancellable = true, require = 0)
    private void mcsrpractice$glowColor(CallbackInfoReturnable<Integer> cir) {
        int c = MobGlow.color((Entity) (Object) this);
        if (c >= 0) {
            cir.setReturnValue(c);
        }
    }
}
