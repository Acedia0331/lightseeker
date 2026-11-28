package dev.acedia.mcsrpractice.mixin;

import net.minecraft.screen.slot.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 欄がインベントリの何番か(ゴーストアイテム) */
@Mixin(Slot.class)
public interface SlotIndexAccessor {
    @Accessor("index")
    int mcsrpractice$getIndex();
}
