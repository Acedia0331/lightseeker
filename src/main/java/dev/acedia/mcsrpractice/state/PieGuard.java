package dev.acedia.mcsrpractice.state;

import dev.acedia.mcsrpractice.config.PracticeConfig;
import net.minecraft.client.MinecraftClient;

/** Temporarily suppress this mod's auxiliary visuals while the native profiler pie is visible.
 * Settings and gameplay logic remain intact. This does not guarantee vanilla-equivalent timings. */
public final class PieGuard {
    private PieGuard() { }
    public static boolean shouldHide(boolean enabled,boolean debug,boolean pie,boolean hudHidden) {
        return enabled && debug && pie && !hudHidden;
    }
    public static boolean quiet() {
        MinecraftClient mc=MinecraftClient.getInstance();
        return mc != null && mc.options != null && shouldHide(PracticeConfig.hideAuxOnPie,mc.options.debugEnabled,mc.options.debugProfilerEnabled,mc.options.hudHidden);
    }
}
