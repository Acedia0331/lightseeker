package dev.acedia.mcsrpractice.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** CLIENT専用withSeedと同じ設定をサーバーでも引き継ぐための読み取り口。 */
@Mixin(net.minecraft.world.biome.source.MultiNoiseBiomeSource.class)
public interface SeedNoiseBiomeAccessor {
    @Accessor("biomePoints")
    java.util.List<
                    com.mojang.datafixers.util.Pair<
                            net.minecraft.world.biome.Biome.MixedNoisePoint,
                            net.minecraft.world.biome.Biome>>
            seedpicker$getPoints();

    @Accessor("field_24721")
    java.util.Optional<net.minecraft.world.biome.source.MultiNoiseBiomeSource.Preset>
            seedpicker$getPreset();
}
