package dev.acedia.mcsrpractice.mixin;

import dev.acedia.mcsrpractice.config.PracticeConfig;
import net.minecraft.client.render.entity.EnderDragonEntityRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** 無敵時間の表示が ON のときは、殴られたドラゴンも赤くしない(ドラゴンは別の描き方なのでこちらで) */
@Mixin(EnderDragonEntityRenderer.class)
public abstract class DragonHurtTintMixin {
    @ModifyArg(method = "render(Lnet/minecraft/entity/boss/dragon/EnderDragonEntity;FFLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/OverlayTexture;getUv(FZ)I"), index = 1, require = 0)
    private boolean mcsrpractice$noHurtTint(boolean hurt) {
        return hurt && !PracticeConfig.mobInvulnerability;
    }
}
