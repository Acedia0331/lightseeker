package dev.acedia.mcsrpractice.mixin;

import net.minecraft.server.world.ServerWorld;
import net.minecraft.world.gen.GeneratorOptions;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** getSeed:装飾・ChunkRegionの種。<init>:EnderDragonFightのゲートウェイのシャッフルも次元の種にする。 */
@Mixin(ServerWorld.class)
public abstract class SeedServerWorldMixin {
    @Inject(method = "<init>", at = @At("RETURN"))
    private void seedpicker$assist(org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        dev.acedia.mcsrpractice.seed.assist.GenerationAssist.bind((ServerWorld)(Object)this);
    }

    @Inject(method = "getSeed", at = @At("HEAD"), cancellable = true)
    private void seedpicker$seed(CallbackInfoReturnable<Long> ci) {
        ServerWorld self = (ServerWorld) (Object) this;
        Long seed =
                dev.acedia.mcsrpractice.seed.world.WorldSeeds.seed(
                        self.getServer(), self.getRegistryKey());
        if (seed != null) ci.setReturnValue(seed);
    }

    @Redirect(
            method = "<init>",
            at =
                    @At(
                            value = "INVOKE",
                            target = "Lnet/minecraft/world/gen/GeneratorOptions;getSeed()J"))
    private long seedpicker$dragon(GeneratorOptions options) {
        return dev.acedia.mcsrpractice.seed.world.SeedWorldHooks.dragonSeed(
                (ServerWorld) (Object) this, options);
    }
}
