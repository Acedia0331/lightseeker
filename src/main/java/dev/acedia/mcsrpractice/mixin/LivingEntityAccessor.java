package dev.acedia.mcsrpractice.mixin;

import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 無敵時間中に比べる「最後に受けたダメージ量」 */
@Mixin(LivingEntity.class)
public interface LivingEntityAccessor {
    @Accessor("lastDamageTaken")
    float mcsrpractice$getLastDamageTaken();
}
