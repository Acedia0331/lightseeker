package dev.acedia.mcsrpractice.mixin;

import dev.acedia.mcsrpractice.sound.SoundVolumes;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.client.sound.SoundSystem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 音ごとの音量。鳴らし始め・毎 tick・音量設定を変えたときに使われる最終的な音量に、音ごとの % をかける。
 * 0% になった音は鳴らし始めの時点でバニラと同じく飛ばされる。
 * ゲームスピードを遅くしている間(効果音もスロー再生にする が ON)は、BGM と画面のボタンの音以外を、その速さでゆっくり鳴らす(高さも同じだけ下がる)。
 */
@Mixin(SoundSystem.class)
public abstract class SoundSystemMixin {
    @Inject(method = "getAdjustedVolume", at = @At("RETURN"), cancellable = true, require = 0)
    private void mcsrpractice$soundVolume(SoundInstance instance, CallbackInfoReturnable<Float> cir) {
        float v = cir.getReturnValueF();
        float adjusted = SoundVolumes.adjust(instance, v);
        if (adjusted != v) {
            cir.setReturnValue(adjusted);
        }
    }

    @Inject(method = "getAdjustedPitch", at = @At("RETURN"), cancellable = true, require = 0)
    private void mcsrpractice$slowPitch(SoundInstance instance, CallbackInfoReturnable<Float> cir) {
        float f = dev.acedia.mcsrpractice.speed.GameSpeed.factor();
        net.minecraft.sound.SoundCategory c = instance.getCategory();
        // 画面を開いている間のボタンの音などはそのまま
        boolean ui = c == net.minecraft.sound.SoundCategory.MASTER
                && net.minecraft.client.MinecraftClient.getInstance().currentScreen != null;
        if (dev.acedia.mcsrpractice.config.PracticeConfig.slowSound && f < 1.0F && f > 0.0F
                && c != net.minecraft.sound.SoundCategory.MUSIC && !ui) {
            cir.setReturnValue(cir.getReturnValueF() * f);
        }
    }
}
