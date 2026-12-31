package dev.acedia.mcsrpractice.mixin;

import dev.acedia.mcsrpractice.projectile.TrajectoryRenderer;
import net.minecraft.client.render.WorldRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(WorldRenderer.class)
public abstract class WorldRendererMixin {
    // render(MatrixStack, float, long, boolean, Camera, GameRenderer, LightmapTextureManager, Matrix4f)
    @Inject(method = "render", at = @At("RETURN"))
    private void mcsrpractice$renderTrajectory(CallbackInfo ci) {
        if (dev.acedia.mcsrpractice.prenav.PrenavCalibration.isActive()) return;
        // 爆破ダメージの波の音(毎フレーム、ms 単位で鳴らす)
        dev.acedia.mcsrpractice.analysis.DamageWave.INSTANCE.frame(net.minecraft.client.MinecraftClient.getInstance());
        if (dev.acedia.mcsrpractice.state.PieGuard.quiet()) {
            return; // 補助表示の停止中は追加描画を行わない。音は継続
        }
        TrajectoryRenderer.render();
        dev.acedia.mcsrpractice.state.StateRenderer.render();
        dev.acedia.mcsrpractice.record.RouteRenderer.render();
        dev.acedia.mcsrpractice.analysis.SpawnerRenderer.render();
    }

    /** このフレームの補間の割合。一時停止中は止めたときの値のまま(MinecraftClient.getTickDelta は止まらない) */
    @ModifyVariable(method = "render", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private float mcsrpractice$tickDelta(float tickDelta) {
        TrajectoryRenderer.tickDelta = tickDelta;
        return tickDelta;
    }

    /** mob の頭の上の表示は、バニラの名札と同じく水やガラスより先に描く(後から描くと、水やガラスの奥にあるものは消える) */
    @Inject(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/render/VertexConsumerProvider$Immediate;draw()V", ordinal = 0, shift = At.Shift.AFTER))
    private void mcsrpractice$renderMobLabels(CallbackInfo ci) {
        if (dev.acedia.mcsrpractice.prenav.PrenavCalibration.isActive() || dev.acedia.mcsrpractice.state.PieGuard.quiet()) return;
        dev.acedia.mcsrpractice.analysis.MobHealthRenderer.render();
        dev.acedia.mcsrpractice.analysis.PiglinRenderer.render();
    }

    /** スポナー探知: ゲームがこのフレームで使う視錐台(サブチャンクの描画判定に使うもの)を覚える */
    @Inject(method = "setupTerrain(Lnet/minecraft/client/render/Camera;Lnet/minecraft/client/render/Frustum;ZIZ)V",
            at = @At("HEAD"), require = 0)
    private void mcsrpractice$captureFrustum(net.minecraft.client.render.Camera camera, net.minecraft.client.render.Frustum frustum,
                                            boolean hasForcedFrustum, int frame, boolean spectator, CallbackInfo ci) {
        if (dev.acedia.mcsrpractice.prenav.PrenavCalibration.isActive()) return;
        if (!dev.acedia.mcsrpractice.state.PieGuard.quiet()) dev.acedia.mcsrpractice.analysis.SilverfishFinder.frustum = frustum;
    }
}
