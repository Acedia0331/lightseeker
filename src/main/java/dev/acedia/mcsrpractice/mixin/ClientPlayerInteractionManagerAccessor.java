package dev.acedia.mcsrpractice.mixin;

import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.util.math.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** ブロック破壊の進み具合 */
@Mixin(ClientPlayerInteractionManager.class)
public interface ClientPlayerInteractionManagerAccessor {
    @Accessor("currentBreakingPos")
    BlockPos mcsrpractice$getCurrentBreakingPos();

    @Accessor("currentBreakingProgress")
    float mcsrpractice$getCurrentBreakingProgress();

    @Accessor("blockBreakingCooldown")
    int mcsrpractice$getBlockBreakingCooldown();

    @Accessor("breakingBlock")
    boolean mcsrpractice$isBreakingBlock();
}
