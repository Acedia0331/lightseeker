package dev.acedia.mcsrpractice.mixin;

import dev.acedia.mcsrpractice.state.SyncMonitor;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.network.packet.s2c.play.PlayerPositionLookS2CPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * サーバーからの瞬間移動(ボートを降りたとき、/tp など)を受けると、クライアントは移動先の座標をそのまま送り返すが、
 * ClientPlayerEntity.lastX は変えない。同期の判定が「最後に送った位置」を正しく持てるように知らせる。
 * 別スレッドで呼ばれた分は forceMainThread が例外で抜けるので、TAIL に来るのはメインスレッドで処理したときだけ
 */
@Mixin(ClientPlayNetworkHandler.class)
public abstract class ClientPlayNetworkHandlerMixin {
    @Inject(method = "onPlayerPositionLook", at = @At("TAIL"))
    private void mcsrpractice$teleportAck(PlayerPositionLookS2CPacket packet, CallbackInfo ci) {
        PlayerEntity p = MinecraftClient.getInstance().player;
        if (p != null) {
            SyncMonitor.INSTANCE.onTeleportAck(p.getX(), p.getY(), p.getZ());
        }
    }
}
