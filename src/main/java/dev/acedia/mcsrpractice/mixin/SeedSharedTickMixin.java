package dev.acedia.mcsrpractice.mixin;

import dev.acedia.mcsrpractice.seed.world.SharedGeneration;

import net.minecraft.world.ScheduledTick;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;

/** 予約 tick の番号を、スレッドをまたいでも重ならないようにする(SharedGeneration)。SeedQueue も同じ所を直すので、そちらがあれば譲る */
@Mixin(value = ScheduledTick.class, priority = 500)
public abstract class SeedSharedTickMixin {
    @Redirect(method = "<init>(Lnet/minecraft/util/math/BlockPos;Ljava/lang/Object;JLnet/minecraft/world/TickPriority;)V", require = 0,
            at = @At(value = "FIELD", target = "Lnet/minecraft/world/ScheduledTick;idCounter:J", opcode = org.objectweb.asm.Opcodes.GETSTATIC))
    private long seedpicker$id() {
        return SharedGeneration.nextTickId();
    }
}
