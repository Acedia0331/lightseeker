package dev.acedia.mcsrpractice.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 検証専用の起動オプションがある場合だけ、描画なしで検証CLIを呼ぶ(開発用。公開版では何もしない)。ネットワークサーバーは開かない。 */
@Mixin(net.minecraft.server.Main.class)
public abstract class SeedCommandMixin {
    @Inject(method = "main", at = @At("HEAD"), cancellable = true)
    private static void seedpicker$command(String[] vanillaArgs, CallbackInfo ci) throws Exception {
        if ("verify".equals(System.getProperty("mcsrpractice.seed.command"))) {
            String s = System.getProperty("mcsrpractice.seed.args", "");
            String[] args = s.isEmpty() ? new String[0] : s.split("\\u001f");
            if (dev.acedia.mcsrpractice.DevHooks.seedVerify(args)) {
                ci.cancel();
            }
        }
    }
}
