package dev.acedia.mcsrpractice.mixin;

import dev.acedia.mcsrpractice.record.RunRecorder;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.registry.Registry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 記録: プレイヤーがブロックを置いた場所(ゴーストに出す) */
@Mixin(BlockItem.class)
public abstract class RecordBlockPlaceMixin {
    @Inject(method = "place(Lnet/minecraft/item/ItemPlacementContext;)Lnet/minecraft/util/ActionResult;", at = @At("RETURN"), require = 0)
    private void mcsrpractice$placed(ItemPlacementContext context, CallbackInfoReturnable<ActionResult> cir) {
        if (cir.getReturnValue() == null || !cir.getReturnValue().isAccepted() || context.getWorld().isClient
                || !(context.getPlayer() instanceof ServerPlayerEntity)) {
            return;
        }
        BlockPos pos = context.getBlockPos();
        RunRecorder.INSTANCE.serverEvent("place", Registry.BLOCK.getId(((BlockItem) (Object) this).getBlock()).getPath(),
                pos.getX() + ";" + pos.getY() + ";" + pos.getZ(), String.valueOf(RunRecorder.dimOf(context.getWorld().getRegistryKey())));
    }
}
