package dev.acedia.mcsrpractice.mixin;

import net.minecraft.util.math.BlockPos;
import net.minecraft.world.ServerWorldAccess;
import net.minecraft.world.gen.StructureAccessor;
import net.minecraft.world.gen.chunk.ChunkGenerator;
import net.minecraft.world.gen.feature.DefaultFeatureConfig;
import net.minecraft.world.gen.feature.DungeonFeature;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Random;

/** スポナー部屋: カスタムの生成補助で、埋もれた宝の周りには置かない(GenerationAssist.suppressDungeon) */
@Mixin(DungeonFeature.class)
public abstract class SeedDungeonClearMixin {
    @Inject(
            method =
                    "generate(Lnet/minecraft/world/ServerWorldAccess;Lnet/minecraft/world/gen/StructureAccessor;Lnet/minecraft/world/gen/chunk/ChunkGenerator;Ljava/util/Random;Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/world/gen/feature/DefaultFeatureConfig;)Z",
            at = @At("HEAD"),
            cancellable = true)
    private void seedpicker$clear(
            ServerWorldAccess world,
            StructureAccessor accessor,
            ChunkGenerator g,
            Random random,
            BlockPos pos,
            DefaultFeatureConfig config,
            CallbackInfoReturnable<Boolean> ci) {
        if (dev.acedia.mcsrpractice.seed.assist.GenerationAssist.suppressDungeon(g, pos)) ci.setReturnValue(false);
    }
}
