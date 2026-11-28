package dev.acedia.mcsrpractice.mixin;

import net.minecraft.block.BlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.ChunkRegion;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** ChunkRegion.setBlockState:湖が置いた実際の源を観測する。配置や戻り値は変えない。 */
@Mixin(ChunkRegion.class)
public abstract class SeedChunkRegionMixin {
    @Inject(
            method =
                    "setBlockState(Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/block/BlockState;II)Z",
            at = @At("RETURN"))
    private void seedpicker$observe(
            BlockPos p, BlockState s, int flags, int depth, CallbackInfoReturnable<Boolean> ci) {
        dev.acedia.mcsrpractice.seed.verify.GenerationEvidence.lakeBlock(p, s, ci.getReturnValue());
    }
}
