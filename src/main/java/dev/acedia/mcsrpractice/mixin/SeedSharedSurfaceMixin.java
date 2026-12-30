package dev.acedia.mcsrpractice.mixin;

import dev.acedia.mcsrpractice.seed.world.SharedGeneration;

import net.minecraft.block.BlockState;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.gen.surfacebuilder.*;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;

import java.util.Random;

/** 地表のノイズをシードごとに分ける(SharedGeneration) */
@Mixin(ConfiguredSurfaceBuilder.class)
public abstract class SeedSharedSurfaceMixin {
    @Redirect(method = "initSeed", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/gen/surfacebuilder/SurfaceBuilder;initSeed(J)V"))
    private void seedpicker$init(SurfaceBuilder<?> shared, long seed) {
        if (!SharedGeneration.remembersSeed(shared)) shared.initSeed(seed);
    }

    @Redirect(method = "generate", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/gen/surfacebuilder/SurfaceBuilder;generate(Ljava/util/Random;Lnet/minecraft/world/chunk/Chunk;Lnet/minecraft/world/biome/Biome;IIIDLnet/minecraft/block/BlockState;Lnet/minecraft/block/BlockState;IJLnet/minecraft/world/gen/surfacebuilder/SurfaceConfig;)V"))
    private void seedpicker$generate(SurfaceBuilder<SurfaceConfig> shared, Random random, Chunk chunk, Biome biome, int x, int z, int height,
            double noise, BlockState block, BlockState fluid, int seaLevel, long seed, SurfaceConfig config) {
        SharedGeneration.surface(shared, seed).generate(random, chunk, biome, x, z, height, noise, block, fluid, seaLevel, seed, config);
    }
}
