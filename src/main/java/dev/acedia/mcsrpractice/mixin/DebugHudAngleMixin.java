package dev.acedia.mcsrpractice.mixin;

import dev.acedia.mcsrpractice.config.PracticeConfig;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.hud.DebugHud;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.MathHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;
import java.util.Locale;

/**
 * 精密角度: F3 の左の「Facing: … (yaw / pitch)」の角度を、設定した小数の桁数で出し直す(バニラは小数1桁)。
 */
@Mixin(DebugHud.class)
public abstract class DebugHudAngleMixin {
    @Inject(method = "getLeftText", at = @At("RETURN"), require = 0)
    private void mcsrpractice$preciseAngle(CallbackInfoReturnable<List<String>> cir) {
        if (!PracticeConfig.preciseAngle) {
            return;
        }
        List<String> list = cir.getReturnValue();
        MinecraftClient mc = MinecraftClient.getInstance();
        Entity e = mc.getCameraEntity();
        if (list == null || e == null) {
            return;
        }
        String fmt = "%." + PracticeConfig.angleDigits + "f";
        for (int i = 0; i < list.size(); i++) {
            String s = list.get(i);
            if (s == null || !s.startsWith("Facing: ")) {
                continue;
            }
            int cut = s.lastIndexOf(" (");
            if (cut < 0) {
                return;
            }
            String yaw = String.format(Locale.ROOT, fmt, MathHelper.wrapDegrees(e.yaw));
            String pitch = String.format(Locale.ROOT, fmt, MathHelper.wrapDegrees(e.pitch));
            list.set(i, s.substring(0, cut) + " (" + yaw + " / " + pitch + ")");
            return;
        }
    }
}
