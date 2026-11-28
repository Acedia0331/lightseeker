package dev.acedia.mcsrpractice.seed.world;

import dev.acedia.mcsrpractice.mixin.*;

import net.minecraft.world.biome.source.*;
import net.minecraft.world.gen.chunk.*;

/** SurfaceChunkGenerator.withSeedと各BiomeSource.withSeed(1.16.1)と同じコンストラクタを呼ぶ。 */
public final class GeneratorSeeds {
    public static ChunkGenerator reseed(ChunkGenerator generator, long seed) {
        if (!(generator instanceof SurfaceChunkGenerator))
            throw new IllegalArgumentException("通常のSurfaceChunkGeneratorだけに対応しています");
        BiomeSource source = generator.getBiomeSource(), updated;
        if (source instanceof VanillaLayeredBiomeSource) {
            SeedLayeredBiomeAccessor settings = (SeedLayeredBiomeAccessor) source;
            updated =
                    new VanillaLayeredBiomeSource(
                            seed,
                            settings.seedpicker$getLegacy(),
                            settings.seedpicker$getLargeBiomes());
        } else if (source instanceof MultiNoiseBiomeSource) {
            SeedNoiseBiomeAccessor settings = (SeedNoiseBiomeAccessor) source;
            updated =
                    new MultiNoiseBiomeSource(
                            seed, settings.seedpicker$getPoints(), settings.seedpicker$getPreset());
        } else if (source instanceof TheEndBiomeSource) updated = new TheEndBiomeSource(seed);
        else throw new IllegalArgumentException("未対応のバイオーム源: " + source.getClass().getName());
        return new SurfaceChunkGenerator(
                updated, seed, ((SeedSurfaceGeneratorAccessor) generator).seedpicker$getSettings());
    }

    private GeneratorSeeds() {}
}
