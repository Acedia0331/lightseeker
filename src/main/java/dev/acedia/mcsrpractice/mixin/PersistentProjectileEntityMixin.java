package dev.acedia.mcsrpractice.mixin;

import dev.acedia.mcsrpractice.projectile.ProjectileTracker;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 矢・トライデント: 移動後の位置を記録する(実際の軌道の表示用) */
@Mixin(PersistentProjectileEntity.class)
public abstract class PersistentProjectileEntityMixin {
    @Inject(method = "tick()V", at = @At("TAIL"))
    private void mcsrpractice$afterTick(CallbackInfo ci) {
        PersistentProjectileEntity self = (PersistentProjectileEntity) (Object) this;
        if (!self.world.isClient) {
            ProjectileTracker.onTick(self);
        }
    }
}
