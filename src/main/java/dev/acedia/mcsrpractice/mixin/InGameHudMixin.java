package dev.acedia.mcsrpractice.mixin;

import dev.acedia.mcsrpractice.projectile.TrajectoryHud;
import dev.acedia.mcsrpractice.state.HudLayout;
import dev.acedia.mcsrpractice.state.IconHud;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(InGameHud.class)
public abstract class InGameHudMixin {
    @Inject(method = "render(Lnet/minecraft/client/util/math/MatrixStack;F)V", at = @At("TAIL"))
    private void mcsrpractice$renderHud(MatrixStack matrices, float tickDelta, CallbackInfo ci) {
        if (dev.acedia.mcsrpractice.prenav.PrenavCalibration.isActive()) return;
        if (dev.acedia.mcsrpractice.state.PieGuard.quiet()) {
            return; // 補助表示の停止中は追加HUDを描かない
        }
        // 位置は HUD配置エディタで動かせる(HudLayout が初期位置からのずれだけ平行移動する)
        TrajectoryHud.render(matrices);
        if (HudLayout.begin(HudLayout.Element.STRIP)) {
            try {
                IconHud.renderStrip(matrices);
            } finally {
                HudLayout.end();
            }
        }
        if (HudLayout.begin(HudLayout.Element.WAVE)) {
            try {
                dev.acedia.mcsrpractice.state.DamageWaveHud.render(matrices);
            } finally {
                HudLayout.end();
            }
        }
        if (HudLayout.begin(HudLayout.Element.MISSION)) {
            try {
                dev.acedia.mcsrpractice.mission.MissionHud.render(matrices);
            } finally {
                HudLayout.end();
            }
        }
    }

    /** 体力・満腹度バーを描く前に、ハート(無敵中)と食料(隠し満腹度)の形の縁だけを描いておく */
    /** ゴーストアイテムの紫の枠(ホットバーとオフハンド)。 */
    @Inject(method = "renderHotbar(FLnet/minecraft/client/util/math/MatrixStack;)V", at = @At("TAIL"))
    private void mcsrpractice$ghostItems(float tickDelta, MatrixStack matrices, CallbackInfo ci) {
        if (dev.acedia.mcsrpractice.prenav.PrenavCalibration.isActive()) return;
        if (dev.acedia.mcsrpractice.state.PieGuard.quiet()) return;
        net.minecraft.client.MinecraftClient mc = net.minecraft.client.MinecraftClient.getInstance();
        dev.acedia.mcsrpractice.state.GhostItems.INSTANCE.renderHotbar(mc, matrices,
                mc.getWindow().getScaledWidth(), mc.getWindow().getScaledHeight());
    }

    @Inject(method = "renderStatusBars(Lnet/minecraft/client/util/math/MatrixStack;)V", at = @At("HEAD"))
    private void mcsrpractice$beforeStatusBars(MatrixStack matrices, CallbackInfo ci) {
        if (dev.acedia.mcsrpractice.prenav.PrenavCalibration.isActive()) return;
        dev.acedia.mcsrpractice.save.QuickSave.settleHearts((InGameHud) (Object) this);
        if (dev.acedia.mcsrpractice.state.PieGuard.quiet()) {
            return;
        }
        IconHud.renderStatusUnder((InGameHud) (Object) this, matrices);
    }

    /** 描き終わった後に、無敵中のハートを水色に塗り、消耗度の線を重ねる */
    @Inject(method = "renderStatusBars(Lnet/minecraft/client/util/math/MatrixStack;)V", at = @At("TAIL"))
    private void mcsrpractice$afterStatusBars(MatrixStack matrices, CallbackInfo ci) {
        if (dev.acedia.mcsrpractice.prenav.PrenavCalibration.isActive()) return;
        if (dev.acedia.mcsrpractice.state.PieGuard.quiet()) {
            return;
        }
        IconHud.renderStatusOver((InGameHud) (Object) this, matrices);
    }
}
