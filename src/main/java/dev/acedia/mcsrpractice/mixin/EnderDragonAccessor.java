package dev.acedia.mcsrpractice.mixin;

import net.minecraft.entity.boss.dragon.EnderDragonEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 爆破ダメージの波の未来予測用: ドラゴンが壊せないブロックに埋まって減速しているか */
@Mixin(EnderDragonEntity.class)
public interface EnderDragonAccessor {
    @Accessor("slowedDownByBlock")
    boolean mcsrpractice$isSlowedDownByBlock();
}
