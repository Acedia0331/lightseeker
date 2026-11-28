package dev.acedia.mcsrpractice.mixin;
import dev.acedia.mcsrpractice.save.ClientCombatRestore;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.network.NetworkThreadUtils;
import net.minecraft.network.packet.s2c.play.CustomPayloadS2CPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(ClientPlayNetworkHandler.class)
public abstract class ClientCombatRestoreMixin {
 @Inject(method="onCustomPayload",at=@At("HEAD"),cancellable=true)
 private void p1$restore(CustomPayloadS2CPacket packet,CallbackInfo ci){
  if(!ClientCombatRestore.CHANNEL.equals(packet.getChannel()))return;
  MinecraftClient mc=MinecraftClient.getInstance();NetworkThreadUtils.forceMainThread(packet,(ClientPlayNetworkHandler)(Object)this,mc);
  ClientCombatRestore.receive(mc,packet.getData().readInt());ci.cancel();
 }
}
