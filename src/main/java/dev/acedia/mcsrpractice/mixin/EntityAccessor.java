package dev.acedia.mcsrpractice.mixin;

import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 無敵時間(被ダメージで 20、毎tick -1)。11〜20 の間(当たってから最初の10tick)は、前回より大きい分だけダメージ・ノックバックなし */
@Mixin(Entity.class)
public interface EntityAccessor {
    @Accessor("timeUntilRegen")
    int mcsrpractice$getTimeUntilRegen();
}
