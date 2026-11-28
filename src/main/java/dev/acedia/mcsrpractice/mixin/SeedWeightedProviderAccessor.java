package dev.acedia.mcsrpractice.mixin;

import net.minecraft.block.BlockState;
import net.minecraft.util.collection.WeightedList;
import net.minecraft.world.gen.stateprovider.WeightedBlockStateProvider;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 検証CLIだけが、共有される装飾リストを同じ初期順に戻すための口。通常プレイでは呼ばない。 */
@Mixin(WeightedBlockStateProvider.class)
public interface SeedWeightedProviderAccessor {
    @Accessor("states")
    WeightedList<BlockState> seedpicker$getStates();

    @Mutable
    @Accessor("states")
    void seedpicker$setStates(WeightedList<BlockState> list);
}
