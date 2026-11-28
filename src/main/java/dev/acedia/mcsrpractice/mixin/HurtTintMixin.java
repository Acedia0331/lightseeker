package dev.acedia.mcsrpractice.mixin;

import dev.acedia.mcsrpractice.config.PracticeConfig;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 無敵時間の表示が ON のときは、殴られたモブを赤くしない(水色の発光と見分けやすくする)。倒れたときの赤はそのまま */
@Mixin(LivingEntityRenderer.class)
public abstract class HurtTintMixin {
    @Inject(method = "getOverlay", at = @At("HEAD"), cancellable = true, require = 0)
    private static void mcsrpractice$noHurtTint(LivingEntity entity, float whiteOverlayProgress, CallbackInfoReturnable<Integer> cir) {
        if (PracticeConfig.mobInvulnerability && !(entity instanceof PlayerEntity) && entity.deathTime <= 0) {
            cir.setReturnValue(OverlayTexture.packUv(OverlayTexture.getU(whiteOverlayProgress), OverlayTexture.getV(false)));
        }
    }
}
