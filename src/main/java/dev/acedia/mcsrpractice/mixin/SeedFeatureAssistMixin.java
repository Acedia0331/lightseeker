package dev.acedia.mcsrpractice.mixin;

import net.minecraft.world.ChunkRegion;
import net.minecraft.world.gen.StructureAccessor;
import net.minecraft.world.gen.chunk.ChunkGenerator;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * ChunkGenerator.generateFeatures: カスタムの生成補助。
 * 最初に、決めたチャンクへ地表の溶岩湖を置く(装飾より前なので、木や草はその後に生える)。
 * 最後に、決めたチェストの中身の種を差し替える(構造物はこのチャンクの装飾の中で置かれる)
 */
@Mixin(ChunkGenerator.class)
public abstract class SeedFeatureAssistMixin {
    @Inject(method = "generateFeatures", at = @At("HEAD"))
    private void seedpicker$lava(ChunkRegion region, StructureAccessor accessor, CallbackInfo ci) {
        dev.acedia.mcsrpractice.seed.assist.GenerationAssist.lavaLakes((ChunkGenerator) (Object) this, region, accessor);
    }

    @Inject(method = "generateFeatures", at = @At("RETURN"))
    private void seedpicker$chests(ChunkRegion region, StructureAccessor accessor, CallbackInfo ci) {
        dev.acedia.mcsrpractice.seed.assist.GenerationAssist.chests((ChunkGenerator) (Object) this, region);
    }
}
