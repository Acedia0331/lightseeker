package dev.acedia.mcsrpractice.mixin;

import dev.acedia.mcsrpractice.record.RunRecorder;
import net.minecraft.entity.projectile.thrown.EnderPearlEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.hit.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 記録: パールの着地。ルートで、パールでの移動を線でつなぐかを分けるのに使う。
 * ルートでパールの移動を実際の軌道で描くため、投げた人の足元と、毎 tick のパールの位置もためて渡す
 */
@Mixin(EnderPearlEntity.class)
public abstract class RecordPearlMixin {
    /** {投げた人の足元, 毎 tick のパールの位置…}(サーバーのパールだけ) */
    @Unique
    private java.util.List<double[]> mcsrpractice$arc;

    @Inject(method = "tick", at = @At("HEAD"), require = 0)
    private void mcsrpractice$track(CallbackInfo ci) {
        EnderPearlEntity self = (EnderPearlEntity) (Object) this;
        if (self.world.isClient || !(self.getOwner() instanceof ServerPlayerEntity)) {
            return;
        }
        if (mcsrpractice$arc == null) {
            ServerPlayerEntity owner = (ServerPlayerEntity) self.getOwner();
            mcsrpractice$arc = new java.util.ArrayList<>();
            mcsrpractice$arc.add(new double[]{owner.getX(), owner.getY(), owner.getZ()});
        }
        if (mcsrpractice$arc.size() < 20 * 60) {
            mcsrpractice$arc.add(new double[]{self.getX(), self.getY(), self.getZ()});
        }
    }

    @Inject(method = "onCollision", at = @At("HEAD"), require = 0)
    private void mcsrpractice$land(HitResult hit, CallbackInfo ci) {
        EnderPearlEntity self = (EnderPearlEntity) (Object) this;
        if (!self.world.isClient && self.getOwner() instanceof ServerPlayerEntity) {
            RunRecorder.INSTANCE.serverEvent("pearl", "", "", "");
            java.util.List<double[]> arc = mcsrpractice$arc == null ? new java.util.ArrayList<>() : new java.util.ArrayList<>(mcsrpractice$arc);
            arc.add(new double[]{self.getX(), self.getY(), self.getZ()}); // 移る所(当たる前の位置)
            dev.acedia.mcsrpractice.record.RouteRenderer.pearlLanded(arc.toArray(new double[0][]));
        }
    }
}
