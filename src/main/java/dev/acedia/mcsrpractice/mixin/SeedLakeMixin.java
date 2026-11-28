package dev.acedia.mcsrpractice.mixin;

import net.minecraft.util.math.BlockPos;
import net.minecraft.world.ServerWorldAccess;
import net.minecraft.world.gen.StructureAccessor;
import net.minecraft.world.gen.chunk.ChunkGenerator;
import net.minecraft.world.gen.feature.*;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Random;

/** LakeFeature.generate:溶岩湖の実生成中だけ、置いた源の出どころを記録する。 */
@Mixin(LakeFeature.class)
public abstract class SeedLakeMixin {
    @Inject(
            method =
                    "generate(Lnet/minecraft/world/ServerWorldAccess;Lnet/minecraft/world/gen/StructureAccessor;Lnet/minecraft/world/gen/chunk/ChunkGenerator;Ljava/util/Random;Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/world/gen/feature/SingleStateFeatureConfig;)Z",
            at = @At("HEAD"))
    private void seedpicker$begin(
            ServerWorldAccess w,
            StructureAccessor a,
            ChunkGenerator g,
            Random r,
            BlockPos p,
            SingleStateFeatureConfig config,
            CallbackInfoReturnable<Boolean> ci) {
        dev.acedia.mcsrpractice.seed.verify.GenerationEvidence.lakeBegin(w, config);
    }

    @Inject(
            method =
                    "generate(Lnet/minecraft/world/ServerWorldAccess;Lnet/minecraft/world/gen/StructureAccessor;Lnet/minecraft/world/gen/chunk/ChunkGenerator;Ljava/util/Random;Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/world/gen/feature/SingleStateFeatureConfig;)Z",
            at = @At("RETURN"))
    private void seedpicker$end(
            ServerWorldAccess w,
            StructureAccessor a,
            ChunkGenerator g,
            Random r,
            BlockPos p,
            SingleStateFeatureConfig config,
            CallbackInfoReturnable<Boolean> ci) {
        dev.acedia.mcsrpractice.seed.verify.GenerationEvidence.lakeEnd();
    }
}
