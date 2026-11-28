package dev.acedia.mcsrpractice.mixin;

import dev.acedia.mcsrpractice.projectile.ProjectileTracker;
import net.minecraft.entity.projectile.thrown.ThrownEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** パール・雪玉・卵・ポーション・経験値瓶: 移動後の位置を記録する(実際の軌道の表示用) */
@Mixin(ThrownEntity.class)
public abstract class ThrownEntityMixin {
    @Inject(method = "tick()V", at = @At("TAIL"))
    private void mcsrpractice$afterTick(CallbackInfo ci) {
        ThrownEntity self = (ThrownEntity) (Object) this;
        if (!self.world.isClient) {
            ProjectileTracker.onTick(self);
        }
    }
}
