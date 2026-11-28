package dev.acedia.mcsrpractice.mixin;

import dev.acedia.mcsrpractice.record.RunRecorder;
import net.minecraft.block.entity.LootableContainerBlockEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 開けたチェストの中身の表(どの構造物のチェストか。練習の記録の OW の構造物) */
@Mixin(LootableContainerBlockEntity.class)
public abstract class RecordLootMixin {
    @Shadow
    protected Identifier lootTableId;

    @Inject(method = "checkLootInteraction", at = @At("HEAD"), require = 0)
    private void mcsrpractice$loot(PlayerEntity player, CallbackInfo ci) {
        net.minecraft.block.entity.BlockEntity be = (net.minecraft.block.entity.BlockEntity) (Object) this;
        if (be.getWorld() != null) {
            dev.acedia.mcsrpractice.record.RunSections.touch(be.getWorld(), be.getPos());
        }
        if (lootTableId != null && player instanceof ServerPlayerEntity) {
            RunRecorder.INSTANCE.serverEvent("loot", lootTableId.getPath(), "", "");
        }
    }
}
