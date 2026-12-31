package dev.acedia.mcsrpractice.mixin;

import dev.acedia.mcsrpractice.analysis.PiglinMonitor;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** ピグリンを怒らせるブロックを壊したとき、どのブロックかを PiglinMonitor に伝える(onGuardedBlockBroken にはブロックが渡らないため) */
@Mixin(Block.class)
public abstract class GuardedBlockMixin {
    @Inject(method = "onBreak", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/entity/mob/PiglinBrain;onGuardedBlockBroken(Lnet/minecraft/entity/player/PlayerEntity;Z)V"), require = 0)
    private void mcsrpractice$guardedBreak(World world, BlockPos pos, BlockState state, PlayerEntity player, CallbackInfo ci) {
        if (!world.isClient) {
            PiglinMonitor.INSTANCE.onGuardedBreak((Block) (Object) this);
        }
    }
}
