package dev.acedia.mcsrpractice.mixin;

import dev.acedia.mcsrpractice.save.QuickSave;
import net.minecraft.block.BlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * クイックセーブの後に変わったブロックを、変わる前の状態で覚える(ロードで戻すため)。
 * ブロックの変更は setBlockState(pos, state, flags) → setBlockState(pos, state, flags, 512) を必ず通る。
 */
@Mixin(World.class)
public abstract class WorldMixin {
    @Inject(method = "setBlockState(Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/block/BlockState;II)Z",
            at = @At("HEAD"), require = 0)
    private void mcsrpractice$beforeSetBlockState(BlockPos pos, BlockState state, int flags, int maxUpdateDepth,
                                                  CallbackInfoReturnable<Boolean> cir) {
        QuickSave.INSTANCE.onSetBlockState((World) (Object) this, pos);
        dev.acedia.mcsrpractice.record.RunSections.touch((World) (Object) this, pos);
    }
}
