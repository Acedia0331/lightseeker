package dev.acedia.mcsrpractice.mixin;

import dev.acedia.mcsrpractice.state.GhostItems;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.screen.slot.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** インベントリを開いた画面で、自分のインベントリのゴーストアイテムの欄を紫で囲む */
@Mixin(HandledScreen.class)
public abstract class GhostItemSlotMixin {
    @Inject(method = "drawSlot", at = @At("TAIL"))
    private void mcsrpractice$ghostItem(MatrixStack matrices, Slot slot, CallbackInfo ci) {
        if (dev.acedia.mcsrpractice.prenav.PrenavCalibration.isActive()) return;
        if (dev.acedia.mcsrpractice.state.PieGuard.quiet()) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player != null && slot.inventory == mc.player.inventory
                && GhostItems.INSTANCE.isGhost(((SlotIndexAccessor) slot).mcsrpractice$getIndex())) {
            GhostItems.outline(matrices, slot.x, slot.y);
        }
    }
}
