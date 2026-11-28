package dev.acedia.mcsrpractice.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** CLIENT専用withSeedと同じ設定をサーバーでも引き継ぐための読み取り口。 */
@Mixin(net.minecraft.world.biome.source.VanillaLayeredBiomeSource.class)
public interface SeedLayeredBiomeAccessor {
    @Accessor("field_24498")
    boolean seedpicker$getLegacy();

    @Accessor("field_24729")
    boolean seedpicker$getLargeBiomes();
}
