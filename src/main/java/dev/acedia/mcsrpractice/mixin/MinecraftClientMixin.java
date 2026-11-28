package dev.acedia.mcsrpractice.mixin;

import dev.acedia.mcsrpractice.projectile.TrajectoryPredictor;
import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MinecraftClient.class)
public abstract class MinecraftClientMixin {
    @Inject(method = "tick()V", at = @At("TAIL"))
    private void mcsrpractice$tick(CallbackInfo ci) {
        if (dev.acedia.mcsrpractice.prenav.PrenavCalibration.isActive()) return;
        dev.acedia.mcsrpractice.seed.world.SeedClientLifecycle.tick((MinecraftClient) (Object) this);
        TrajectoryPredictor.INSTANCE.tick((MinecraftClient) (Object) this);
        dev.acedia.mcsrpractice.state.StateTracker.tick((MinecraftClient) (Object) this);
    }

    /** setWorld is used for both joinWorld and disconnect before the next client tick/render. */
    @Inject(method = "setWorld", at = @At("HEAD"))
    private void mcsrpractice$finderWorld(net.minecraft.client.world.ClientWorld world, CallbackInfo ci) {
        dev.acedia.mcsrpractice.analysis.SilverfishFinder.INSTANCE.worldChanged(world);
    }

    /** 左クリックした瞬間。照準の先がエンティティでなければ空振り(届かなかった距離を測る) */
    @Inject(method = "doAttack()V", at = @At("HEAD"), require = 0)
    private void mcsrpractice$onClick(CallbackInfo ci) {
        if (dev.acedia.mcsrpractice.prenav.PrenavCalibration.isActive()) return;
        dev.acedia.mcsrpractice.analysis.AttackTracker.INSTANCE.onClick((MinecraftClient) (Object) this);
    }

    /** 発光の輪郭を描くか(無敵時間中のモブ・怒っているピグリン。MobGlow) */
    @Inject(method = "method_27022", at = @At("HEAD"), cancellable = true, require = 0)
    private void mcsrpractice$glow(net.minecraft.entity.Entity entity,
                                   org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Boolean> cir) {
        if (dev.acedia.mcsrpractice.state.MobGlow.color(entity) >= 0) {
            cir.setReturnValue(true);
        }
    }

    /** Shift+F3 の円グラフを描いた直後に、スポナー探知のモブを円グラフの上に重ねる */
    @Inject(method = "drawProfilerResults", at = @At("RETURN"), require = 0)
    private void mcsrpractice$afterProfiler(net.minecraft.client.util.math.MatrixStack matrices,
                                            net.minecraft.util.profiler.ProfileResult result, CallbackInfo ci) {
        if (dev.acedia.mcsrpractice.prenav.PrenavCalibration.isActive()) return;
        if (dev.acedia.mcsrpractice.state.PieGuard.quiet()) {
            return; // 補助表示の停止中は探知パネルを描かない
        }
        dev.acedia.mcsrpractice.state.IconHud.renderOnProfiler((MinecraftClient) (Object) this);
    }
}
