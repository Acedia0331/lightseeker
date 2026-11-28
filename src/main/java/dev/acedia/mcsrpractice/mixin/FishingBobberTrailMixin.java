package dev.acedia.mcsrpractice.mixin;

import dev.acedia.mcsrpractice.projectile.ProjectileTracker;
import net.minecraft.entity.projectile.FishingBobberEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 釣り竿のウキ: 移動後の位置を記録する(実際の軌道の表示用)。
 * ウキは ThrownEntity ではないので、これがないと投げた所と今の位置を結ぶ線になる。
 * 水・溶岩に入る、地面に着く、エンティティに掛かるまで(その後の浮き沈みや引っぱられた動きは軌道ではない)
 */
@Mixin(FishingBobberEntity.class)
public abstract class FishingBobberTrailMixin {
    @Unique
    private boolean mcsrpractice$settled;

    @Inject(method = "tick()V", at = @At("TAIL"))
    private void mcsrpractice$afterTick(CallbackInfo ci) {
        FishingBobberEntity self = (FishingBobberEntity) (Object) this;
        if (self.world.isClient || mcsrpractice$settled || self.removed) {
            return;
        }
        ProjectileTracker.onTick(self);
        if (self.isOnGround() || self.isTouchingWater() || self.isInLava() || self.getHookedEntity() != null) {
            mcsrpractice$settled = true;
        }
    }
}
