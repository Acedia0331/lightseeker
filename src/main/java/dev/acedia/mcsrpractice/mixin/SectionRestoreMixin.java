package dev.acedia.mcsrpractice.mixin;

import dev.acedia.mcsrpractice.record.RunSections;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.WorldGenerationProgressListener;
import net.minecraft.world.SaveProperties;
import net.minecraft.world.level.LevelProperties;
import net.minecraft.world.level.storage.LevelStorage;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 区間の練習: ワールドを読み込む前に、残したチャンク・プレイヤー・時刻を書く */
@Mixin(MinecraftServer.class)
public abstract class SectionRestoreMixin {
    @Shadow
    @Final
    protected LevelStorage.Session session;

    @Shadow
    @Final
    protected SaveProperties saveProperties;

    @Inject(method = "createWorlds", at = @At("HEAD"))
    private void mcsrpractice$restoreSection(WorldGenerationProgressListener listener, CallbackInfo ci) {
        if (saveProperties instanceof LevelProperties) {
            RunSections.apply(session, (LevelProperties) saveProperties);
        }
    }

    @Inject(method = "createWorlds", at = @At("TAIL"))
    private void mcsrpractice$afterSection(WorldGenerationProgressListener listener, CallbackInfo ci) {
        RunSections.afterWorlds((MinecraftServer) (Object) this);
    }
}
