package dev.acedia.mcsrpractice.mixin;

import dev.acedia.mcsrpractice.seed.world.SharedGeneration;

import net.minecraft.structure.StructureManager;
import net.minecraft.structure.StructureStart;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.gen.chunk.ChunkGenerator;
import net.minecraft.world.gen.feature.FeatureConfig;
import net.minecraft.world.gen.feature.StructureFeature;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;

/** 要塞・ネザー要塞・エンドシティの部品の並びは、1つずつ決める(SharedGeneration) */
@Mixin(StructureFeature.class)
public abstract class SeedSharedStructureMixin {
    @SuppressWarnings({"unchecked", "rawtypes"})
    @Redirect(method = "method_28657", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/structure/StructureStart;init(Lnet/minecraft/world/gen/chunk/ChunkGenerator;Lnet/minecraft/structure/StructureManager;IILnet/minecraft/world/biome/Biome;Lnet/minecraft/world/gen/feature/FeatureConfig;)V"))
    private void seedpicker$init(StructureStart start, ChunkGenerator generator, StructureManager templates, int x, int z, Biome biome, FeatureConfig config) {
        Object self = this;
        if (!SharedGeneration.disabled && (self == StructureFeature.STRONGHOLD || self == StructureFeature.FORTRESS || self == StructureFeature.END_CITY)) {
            synchronized (self) {
                start.init(generator, templates, x, z, biome, config);
            }
        } else start.init(generator, templates, x, z, biome, config);
    }
}
