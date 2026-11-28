package dev.acedia.mcsrpractice.mixin;

import net.minecraft.util.math.BlockPos;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.gen.carver.UnderwaterRavineCarver;

import org.apache.commons.lang3.mutable.MutableBoolean;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.*;
import java.util.function.Function;

/** UnderwaterRavineCarver.carveAtPoint:元からあった溶岩を除き、この渓谷が作った源だけ覚える。 */
@Mixin(UnderwaterRavineCarver.class)
public abstract class SeedUnderwaterRavineMixin {
    @Unique
    private static final ThreadLocal<Boolean> seedpicker$old = ThreadLocal.withInitial(() -> false);

    @Inject(method = "carveAtPoint", at = @At("HEAD"), cancellable = true)
    private void seedpicker$before(
            Chunk c,
            Function<BlockPos, Biome> f,
            BitSet mask,
            Random random,
            BlockPos.Mutable p,
            BlockPos.Mutable p2,
            BlockPos.Mutable p3,
            int sea,
            int cx,
            int cz,
            int x,
            int z,
            int rx,
            int y,
            int rz,
            MutableBoolean b,
            CallbackInfoReturnable<Boolean> ci) {
        if (dev.acedia.mcsrpractice.seed.assist.GenerationAssist.addedKind() != null
                && f.apply(new BlockPos(x, 64, z)).getCategory() != Biome.Category.OCEAN) {
            seedpicker$old.set(true); // A cancelled point must never be recorded as newly added lava.
            ci.setReturnValue(false);
            return;
        }
        if (dev.acedia.mcsrpractice.seed.verify.GenerationEvidence.carveSeed() != null)
            seedpicker$old.set(
                    c.getBlockState(new BlockPos(x, y, z)).isOf(net.minecraft.block.Blocks.LAVA));
    }

    @Inject(method = "carveAtPoint", at = @At("RETURN"))
    private void seedpicker$after(
            Chunk c,
            Function<BlockPos, Biome> f,
            BitSet mask,
            Random random,
            BlockPos.Mutable p,
            BlockPos.Mutable p2,
            BlockPos.Mutable p3,
            int sea,
            int cx,
            int cz,
            int x,
            int z,
            int rx,
            int y,
            int rz,
            MutableBoolean b,
            CallbackInfoReturnable<Boolean> ci) {
        if (dev.acedia.mcsrpractice.seed.verify.GenerationEvidence.carveSeed() != null) {
            dev.acedia.mcsrpractice.seed.verify.GenerationEvidence.ravineBlock(
                    c, x, y, z, seedpicker$old.get());
            seedpicker$old.remove();
        }
    }
}
