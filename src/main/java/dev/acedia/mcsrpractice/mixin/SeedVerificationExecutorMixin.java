package dev.acedia.mcsrpractice.mixin;

import net.minecraft.server.MinecraftServer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;

import java.util.concurrent.*;

/** 検証コマンドでは生成順を揃える。通常のサーバーとプレイ時はバニラのExecutorを返す。 */
@Mixin(MinecraftServer.class)
public abstract class SeedVerificationExecutorMixin {
    @Redirect(
            method = "<init>",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/util/Util;getServerWorkerExecutor()Ljava/util/concurrent/Executor;"))
    private Executor seedpicker$worker() {
        return "verify".equals(System.getProperty("mcsrpractice.seed.command"))
                ? dev.acedia.mcsrpractice.seed.verify.VerificationEnvironment.executor()
                : net.minecraft.util.Util.getServerWorkerExecutor();
    }
}
