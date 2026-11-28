package dev.acedia.mcsrpractice.seed.world;

import dev.acedia.mcsrpractice.seed.*;

import net.minecraft.util.registry.*;
import net.minecraft.world.dimension.*;
import net.minecraft.world.gen.GeneratorOptions;

/**
 * ワールドの生成設定を、選んだシードに作り直す(SeedPlay・検証 CLI が使う)。
 */
public final class SeedCreation {
    /** 生成器自身の乱数とバイオーム源を、バニラ withSeed と同じ作り方で次元ごとのシードに置き換える */
    public static GeneratorOptions options(GeneratorOptions original, SeedValues seeds) {
        SimpleRegistry<DimensionOptions> map =
                new SimpleRegistry<>(
                        Registry.DIMENSION_OPTIONS, com.mojang.serialization.Lifecycle.stable());
        for (java.util.Map.Entry<RegistryKey<DimensionOptions>, DimensionOptions> e :
                original.getDimensionMap().getEntries()) {
            SeedDimension d = null;
            for (SeedDimension candidate : SeedDimension.values())
                if (candidate.optionsKey.equals(e.getKey())) d = candidate;
            DimensionOptions old = e.getValue();
            map.add(
                    e.getKey(),
                    new DimensionOptions(
                            old::getDimensionType,
                            d == null
                                    ? old.getChunkGenerator()
                                    : GeneratorSeeds.reseed(
                                            old.getChunkGenerator(), seeds.get(d))));
            map.markLoaded(e.getKey());
        }
        return new GeneratorOptions(
                seeds.overworld,
                original.shouldGenerateStructures(),
                original.hasBonusChest(),
                map);
    }

    private SeedCreation() {}
}
