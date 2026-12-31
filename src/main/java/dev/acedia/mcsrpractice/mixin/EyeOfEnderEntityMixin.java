package dev.acedia.mcsrpractice.mixin;

import dev.acedia.mcsrpractice.state.BoatEye;
import net.minecraft.entity.EyeOfEnderEntity;
import net.minecraft.util.math.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * サーバー側でエンダーアイの行き先(要塞の座標)が決まった瞬間を捕まえる。
 * EnderEyeItem: new EyeOfEnderEntity(プレイヤーの位置) → moveTowards(要塞) → addEntity
 */
@Mixin(EyeOfEnderEntity.class)
public abstract class EyeOfEnderEntityMixin {
    @Inject(method = "moveTowards(Lnet/minecraft/util/math/BlockPos;)V", at = @At("HEAD"))
    private void mcsrpractice$onTarget(BlockPos pos, CallbackInfo ci) {
        EyeOfEnderEntity self = (EyeOfEnderEntity) (Object) this;
        if (self.world != null && !self.world.isClient) {
            BoatEye.onServerEyeTarget(self, pos);
        }
    }

    /** アイが落ちる・割れるまでの時間(tick の 80 を設定の秒数 × 20 に) */
    @ModifyConstant(method = "tick", constant = @Constant(intValue = 80))
    private int mcsrpractice$lifetime(int original) {
        return dev.acedia.mcsrpractice.config.PracticeConfig.eyeLifetimeSeconds() * 20;
    }
}
