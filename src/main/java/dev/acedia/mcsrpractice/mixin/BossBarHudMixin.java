package dev.acedia.mcsrpractice.mixin;

import dev.acedia.mcsrpractice.state.IconHud;
import net.minecraft.client.gui.hud.BossBarHud;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.boss.BossBar;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** ドラゴンの体力バーを、ドラゴンの無敵時間で色分けする(最初の10tick = 中身が水色、その後の10tick = 緑の縁) */
@Mixin(BossBarHud.class)
public abstract class BossBarHudMixin {
    @Inject(method = "renderBossBar(Lnet/minecraft/client/util/math/MatrixStack;IILnet/minecraft/entity/boss/BossBar;)V",
            at = @At("TAIL"))
    private void mcsrpractice$afterBossBar(MatrixStack matrices, int x, int y, BossBar bar, CallbackInfo ci) {
        if (dev.acedia.mcsrpractice.prenav.PrenavCalibration.isActive()
                || dev.acedia.mcsrpractice.state.PieGuard.quiet()) {
            return;
        }
        IconHud.renderBossBorder((BossBarHud) (Object) this, matrices, x, y, bar);
    }
}
