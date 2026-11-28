package dev.acedia.mcsrpractice.mixin;

import dev.acedia.mcsrpractice.state.BoatEye;
import net.minecraft.client.Keyboard;
import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** F3+C を押した瞬間の角度・位置を記録する(クリップボードに入る値そのもの) */
@Mixin(Keyboard.class)
public abstract class KeyboardMixin {
    @Inject(method = "processF3(I)Z", at = @At("HEAD"))
    private void mcsrpractice$onF3(int key, CallbackInfoReturnable<Boolean> cir) {
        if (key == 67) { // C
            BoatEye.INSTANCE.onF3C(MinecraftClient.getInstance());
        }
    }
}
