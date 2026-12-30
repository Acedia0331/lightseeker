package dev.acedia.mcsrpractice.mixin;

import dev.acedia.mcsrpractice.seed.world.SharedGeneration;

import net.minecraft.util.math.BlockPos;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.gen.carver.*;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;

import java.util.BitSet;
import java.util.Random;
import java.util.function.Function;

/** 渓谷の広がりの表をスレッドごとに分ける(SharedGeneration) */
@Mixin(ConfiguredCarver.class)
public abstract class SeedSharedCarverMixin {
    @SuppressWarnings("unchecked")
    @Redirect(method = "carve", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/gen/carver/Carver;carve(Lnet/minecraft/world/chunk/Chunk;Ljava/util/function/Function;Ljava/util/Random;IIIIILjava/util/BitSet;Lnet/minecraft/world/gen/carver/CarverConfig;)Z"))
    private boolean seedpicker$carve(Carver<CarverConfig> shared, Chunk chunk, Function<BlockPos, Biome> biomes, Random random,
            int seaLevel, int chunkX, int chunkZ, int mainChunkX, int mainChunkZ, BitSet mask, CarverConfig config) {
        return ((Carver<CarverConfig>) SharedGeneration.carver(shared))
                .carve(chunk, biomes, random, seaLevel, chunkX, chunkZ, mainChunkX, mainChunkZ, mask, config);
    }
}
