package dev.acedia.mcsrpractice.mixin;

import dev.acedia.mcsrpractice.record.RunRecorder;
import net.minecraft.advancement.Advancement;
import net.minecraft.advancement.PlayerAdvancementTracker;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 進捗を達成した瞬間(スプリットの区切りに使う) */
@Mixin(PlayerAdvancementTracker.class)
public abstract class PlayerAdvancementTrackerMixin {
    @Shadow
    private ServerPlayerEntity owner;

    @Shadow
    public abstract net.minecraft.advancement.AdvancementProgress getProgress(Advancement advancement);

    @Inject(method = "grantCriterion", at = @At("RETURN"), require = 0)
    private void mcsrpractice$onGrant(Advancement advancement, String criterion, CallbackInfoReturnable<Boolean> cir) {
        if (Boolean.TRUE.equals(cir.getReturnValue()) && owner != null && getProgress(advancement).isDone()) {
            RunRecorder.INSTANCE.onAdvancement(owner, advancement.getId().toString());
        }
    }
}
