package dev.acedia.mcsrpractice.mixin;

import dev.acedia.mcsrpractice.save.QuickSave;
import net.minecraft.world.chunk.WorldChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** クイックセーブ: セーブの後に初めて読み込まれたチャンクの中身を、世界に入る前に覚える */
@Mixin(WorldChunk.class)
public abstract class QuickSaveChunkMixin {
    @Inject(method = "setLoadedToWorld", at = @At("HEAD"), require = 0)
    private void mcsrpractice$onLoaded(boolean loaded, CallbackInfo ci) {
        if (loaded) {
            QuickSave.INSTANCE.onChunkLoaded((WorldChunk) (Object) this);
        }
    }
}
