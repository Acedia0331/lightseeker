package dev.acedia.mcsrpractice.mixin;

import net.minecraft.client.Mouse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 右ボタンを押した「本当の瞬間」。右クリックの処理はその後のクライアントの tick で行われるので、
 * interactBlock の時刻は最大 50ms 遅れる。押したずれ(音との差)はこちらの時刻で測る。
 */
@Mixin(Mouse.class)
public abstract class MouseMixin {
    @Inject(method = "onMouseButton", at = @At("HEAD"), require = 0)
    private void mcsrpractice$onMouseButton(long window, int button, int action, int mods, CallbackInfo ci) {
        if (button == 1 && action == 1) {
            long now = System.nanoTime();
            dev.acedia.mcsrpractice.analysis.DamageWave.pressNanos = now;
        }
    }
}
