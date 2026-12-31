package dev.acedia.mcsrpractice.mixin;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.WorldGenerationProgressListener;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

/** createWorlds:ServerWorldの生成前に生成器とBiomeAccessを揃え、スポーン確定後に検証する。 */
@Mixin(MinecraftServer.class)
public abstract class SeedServerCreationMixin {
    @ModifyArgs(
            method = "createWorlds",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/server/world/ServerWorld;<init>(Lnet/minecraft/server/MinecraftServer;Ljava/util/concurrent/Executor;Lnet/minecraft/world/level/storage/LevelStorage$Session;Lnet/minecraft/world/level/ServerWorldProperties;Lnet/minecraft/util/registry/RegistryKey;Lnet/minecraft/util/registry/RegistryKey;Lnet/minecraft/world/dimension/DimensionType;Lnet/minecraft/server/WorldGenerationProgressListener;Lnet/minecraft/world/gen/chunk/ChunkGenerator;ZJLjava/util/List;Z)V"))
    private void seedpicker$dimensions(Args args) {
        dev.acedia.mcsrpractice.seed.world.SeedWorldHooks.creation(args);
    }

    /**
     * 遊ぶワールドを作るときは、裏の確認をやめて、終わるまで待つ(生成の共有の状態を同時に触らない)。
     * SeedQueue のように、ゲームのサーバーにしないままワールドを作る mod もあるので、ここで探すのも止める
     */
    @Inject(method = "createWorlds", at = @At("HEAD"))
    private void seedpicker$waitVerifier(WorldGenerationProgressListener listener, CallbackInfo ci) {
        if ((Object) this instanceof dev.acedia.mcsrpractice.seed.verify.HeadlessWorld) return;
        dev.acedia.mcsrpractice.seed.world.SeedPlay.worldCreating();
        dev.acedia.mcsrpractice.seed.verify.BackgroundVerifier.stop();
        dev.acedia.mcsrpractice.seed.verify.BackgroundVerifier.awaitIdle(60_000L);
    }

    @Inject(method = "createWorlds", at = @At("TAIL"))
    private void seedpicker$verify(WorldGenerationProgressListener listener, CallbackInfo ci) {
        dev.acedia.mcsrpractice.seed.verify.SeedVerification.onCreated(
                (MinecraftServer) (Object) this);
    }

    @Inject(method = "shutdown", at = @At("HEAD"))
    private void seedpicker$close(CallbackInfo ci) {
        dev.acedia.mcsrpractice.seed.world.SeedWorldHooks.closing((MinecraftServer) (Object) this);
    }
}
