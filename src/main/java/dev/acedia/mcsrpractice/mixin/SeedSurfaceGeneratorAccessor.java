package dev.acedia.mcsrpractice.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** CLIENT専用withSeedと同じ設定をサーバーでも引き継ぐための読み取り口。 */
@Mixin(net.minecraft.world.gen.chunk.SurfaceChunkGenerator.class)
public interface SeedSurfaceGeneratorAccessor {
    @Accessor("field_24774")
    net.minecraft.world.gen.chunk.ChunkGeneratorType seedpicker$getSettings();
}
