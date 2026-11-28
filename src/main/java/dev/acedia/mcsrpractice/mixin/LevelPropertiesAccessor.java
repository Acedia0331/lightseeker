package dev.acedia.mcsrpractice.mixin;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.LevelProperties;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 区間の練習: 新しいワールドに、残したプレイヤーを level.dat のプレイヤーとして渡す */
@Mixin(LevelProperties.class)
public interface LevelPropertiesAccessor {
    @Accessor("playerData")
    void mcsrpractice$setPlayerData(CompoundTag tag);

    @Accessor("playerDataLoaded")
    void mcsrpractice$setPlayerDataLoaded(boolean loaded);
}
