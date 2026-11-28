package dev.acedia.mcsrpractice.mixin;

import dev.acedia.mcsrpractice.visual.LavaVision;
import net.minecraft.client.texture.SpriteAtlasTexture;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** ブロックのアトラスが作り直されたら(リソースの再読み込み)、溶岩と水の絵の濃さをもう一度かける */
@Mixin(SpriteAtlasTexture.class)
public abstract class SpriteAtlasTextureMixin {
    @Inject(method = "upload", at = @At("TAIL"), require = 0)
    private void mcsrpractice$afterUpload(SpriteAtlasTexture.Data data, CallbackInfo ci) {
        SpriteAtlasTexture self = (SpriteAtlasTexture) (Object) this;
        if (SpriteAtlasTexture.BLOCK_ATLAS_TEX.equals(self.getId())) {
            dev.acedia.mcsrpractice.visual.SpriteOpacity.reset();
            LavaVision.onAtlasUploaded(self);
            dev.acedia.mcsrpractice.visual.WaterVision.onAtlasUploaded(self);
        }
    }
}
