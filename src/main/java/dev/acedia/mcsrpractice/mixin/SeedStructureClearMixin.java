package dev.acedia.mcsrpractice.mixin;

import net.minecraft.structure.StructureManager;
import net.minecraft.structure.StructureStart;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.biome.source.BiomeSource;
import net.minecraft.world.gen.ChunkRandom;
import net.minecraft.world.gen.chunk.ChunkGenerator;
import net.minecraft.world.gen.chunk.StructureConfig;
import net.minecraft.world.gen.feature.FeatureConfig;
import net.minecraft.world.gen.feature.StructureFeature;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** StructureFeature の始まりを作る所: カスタムの生成補助で、埋もれた宝の周りの廃坑などを作らない(GenerationAssist.suppressStart) */
@Mixin(StructureFeature.class)
public abstract class SeedStructureClearMixin {
    @Inject(method = "method_28657", at = @At("HEAD"), cancellable = true)
    private void seedpicker$clear(
            ChunkGenerator g,
            BiomeSource source,
            StructureManager manager,
            long seed,
            ChunkPos pos,
            Biome biome,
            int references,
            ChunkRandom random,
            StructureConfig config,
            FeatureConfig featureConfig,
            CallbackInfoReturnable<StructureStart<?>> ci) {
        if (dev.acedia.mcsrpractice.seed.assist.GenerationAssist.suppressStart(g, (StructureFeature<?>) (Object) this, pos))
            ci.setReturnValue(StructureStart.DEFAULT);
    }
}
