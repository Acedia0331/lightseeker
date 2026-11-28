package dev.acedia.mcsrpractice.mixin;

import net.minecraft.entity.ai.brain.Memory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 記憶の残り tick(毎tick 1 減る。時間制限なしは Long.MAX_VALUE) */
@Mixin(Memory.class)
public interface MemoryAccessor {
    @Accessor("expiry")
    long mcsrpractice$getExpiry();
}
