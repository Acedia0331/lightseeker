package dev.acedia.mcsrpractice.mixin;

import dev.acedia.mcsrpractice.projectile.ProjectileTracker;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.util.hit.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 全投射物の衝突。サブクラス(パール・ポーションなど)は最初に super.onCollision を呼ぶので、
 * ここの先頭はテレポートや割れる処理より前 = 弾はまだ衝突したtickの移動前の位置にいる。
 */
@Mixin(ProjectileEntity.class)
public abstract class ProjectileEntityMixin {
    @Inject(method = "onCollision", at = @At("HEAD"))
    private void mcsrpractice$onCollision(HitResult hitResult, CallbackInfo ci) {
        ProjectileEntity self = (ProjectileEntity) (Object) this;
        if (!self.world.isClient) {
            ProjectileTracker.onCollision(self, hitResult);
        }
    }
}
