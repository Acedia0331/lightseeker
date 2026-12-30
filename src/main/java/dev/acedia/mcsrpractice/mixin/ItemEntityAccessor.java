package dev.acedia.mcsrpractice.mixin;

import net.minecraft.entity.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 落ちているアイテムを拾えるようになるまでの tick(拾えないものは Short.MAX_VALUE) */
@Mixin(ItemEntity.class)
public interface ItemEntityAccessor {
    @Accessor("pickupDelay")
    int mcsrpractice$getPickupDelay();
}
