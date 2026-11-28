package dev.acedia.mcsrpractice.mixin;

import net.minecraft.entity.ai.brain.Brain;
import net.minecraft.entity.ai.brain.Memory;
import net.minecraft.entity.ai.brain.MemoryModuleType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Map;
import java.util.Optional;

/** 記憶の残り時間を読むため(Brain.getOptionalMemory は値しか返さない) */
@Mixin(Brain.class)
public interface BrainAccessor {
    @Accessor("memories")
    Map<MemoryModuleType<?>, Optional<? extends Memory<?>>> mcsrpractice$getMemories();
}
