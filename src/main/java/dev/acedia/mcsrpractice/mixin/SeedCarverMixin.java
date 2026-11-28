package dev.acedia.mcsrpractice.mixin;

import net.minecraft.world.biome.source.BiomeAccess;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.gen.GenerationStep;
import net.minecraft.world.gen.chunk.ChunkGenerator;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** ChunkGenerator.carve:非同期のcarverにも次元のシードを渡す観測用の範囲を作る。 */
@Mixin(ChunkGenerator.class)
public abstract class SeedCarverMixin {
    @Inject(method = "carve", at = @At("HEAD"))
    private void seedpicker$begin(
            long seed,
            BiomeAccess access,
            Chunk chunk,
            GenerationStep.Carver carver,
            CallbackInfo ci) {
        dev.acedia.mcsrpractice.seed.filter.VerificationProbe.generated((ChunkGenerator)(Object)this, chunk);
        dev.acedia.mcsrpractice.seed.verify.GenerationEvidence.carveBegin(seed, chunk);
    }

    @Inject(method = "carve", at = @At("RETURN"))
    private void seedpicker$end(
            long seed,
            BiomeAccess access,
            Chunk chunk,
            GenerationStep.Carver carver,
            CallbackInfo ci) {
        dev.acedia.mcsrpractice.seed.assist.GenerationAssist.carve((ChunkGenerator)(Object)this, seed, access, chunk, carver);
        dev.acedia.mcsrpractice.seed.verify.GenerationEvidence.carveEnd();
    }
}
