package dev.acedia.mcsrpractice.mixin;

import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.Sprite;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 絵の画素(ミップマップの段ごと)。SpriteOpacity が溶岩・水の不透明度を書き換える */
@Mixin(Sprite.class)
public interface SpriteAccessor {
    @Accessor("images")
    NativeImage[] mcsrpractice$getImages();
}
