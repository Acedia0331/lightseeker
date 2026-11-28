package dev.acedia.mcsrpractice.mixin;

import dev.acedia.mcsrpractice.record.RunRecorder;
import net.minecraft.entity.Entity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Locale;

/** 自分が受けたダメージ(何から・実際に減った体力) */
@Mixin(ServerPlayerEntity.class)
public abstract class ServerPlayerEntityMixin {
    @Inject(method = "changeDimension", at = @At(value = "FIELD", target = "Lnet/minecraft/network/packet/s2c/play/GameStateChangeS2CPacket;GAME_WON:Lnet/minecraft/network/packet/s2c/play/GameStateChangeS2CPacket$Reason;"))
    private void p1$credits(net.minecraft.server.world.ServerWorld destination, CallbackInfoReturnable<Entity> ci) {
        dev.acedia.mcsrpractice.record.PortalTransitions.credits((ServerPlayerEntity)(Object)this);
    }

    @Unique
    private float mcsrpractice$healthBefore;

    @Inject(method = "damage", at = @At("HEAD"), require = 0)
    private void mcsrpractice$beforeDamage(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        ServerPlayerEntity self = (ServerPlayerEntity) (Object) this;
        mcsrpractice$healthBefore = self.getHealth() + self.getAbsorptionAmount();
    }

    @Inject(method = "damage", at = @At("RETURN"), require = 0)
    private void mcsrpractice$afterDamage(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        if (!Boolean.TRUE.equals(cir.getReturnValue())) {
            return;
        }
        ServerPlayerEntity self = (ServerPlayerEntity) (Object) this;
        float lost = mcsrpractice$healthBefore - (self.getHealth() + self.getAbsorptionAmount());
        Entity attacker = source.getAttacker();
        RunRecorder.INSTANCE.serverEvent("damage", source.getName(), String.format(Locale.ROOT, "%.2f", lost),
                attacker == null ? "" : attacker.getType().getTranslationKey());
    }
}
