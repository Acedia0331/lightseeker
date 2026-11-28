package dev.acedia.mcsrpractice.mixin;

import dev.acedia.mcsrpractice.record.RunRecorder;
import net.minecraft.block.BlockState;
import net.minecraft.server.network.ServerPlayerInteractionManager;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.registry.Registry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 記録: プレイヤーがブロックを壊した場所(ゴーストに出す) */
@Mixin(ServerPlayerInteractionManager.class)
public abstract class RecordBlockBreakMixin {
    @Shadow
    public ServerWorld world;

    @Unique
    private BlockState mcsrpractice$breaking;

    @Inject(method = "tryBreakBlock", at = @At("HEAD"), require = 0)
    private void mcsrpractice$before(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        mcsrpractice$breaking = world.getBlockState(pos);
    }

    @Inject(method = "tryBreakBlock", at = @At("RETURN"), require = 0)
    private void mcsrpractice$after(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        BlockState state = mcsrpractice$breaking;
        mcsrpractice$breaking = null;
        if (Boolean.TRUE.equals(cir.getReturnValue()) && state != null && !state.isAir()) {
            RunRecorder.INSTANCE.serverEvent("break", Registry.BLOCK.getId(state.getBlock()).getPath(),
                    pos.getX() + ";" + pos.getY() + ";" + pos.getZ(), String.valueOf(RunRecorder.dimOf(world.getRegistryKey())));
        }
    }
}
