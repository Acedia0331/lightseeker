package dev.acedia.mcsrpractice.mixin;

import dev.acedia.mcsrpractice.record.RunRecorder;
import net.minecraft.network.packet.s2c.play.PlayerPositionLookS2CPacket;
import net.minecraft.server.command.TeleportCommand;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.Set;

/**
 * 記録: /tp(/teleport)コマンドでプレイヤーが動いた瞬間。練習マップのコマンドブロックやデータパックが
 * スタート地点へ戻すときに使うので、練習の回の区切りにする。パールやコーラスフルーツはここを通らない。
 */
@Mixin(TeleportCommand.class)
public abstract class RecordTeleportCommandMixin {
    @Redirect(method = "teleport", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/network/ServerPlayNetworkHandler;teleportRequest(DDDFFLjava/util/Set;)V"))
    private static void mcsrpractice$sameWorld(ServerPlayNetworkHandler handler, double x, double y, double z, float yaw, float pitch,
                                               Set<PlayerPositionLookS2CPacket.Flag> flags) {
        handler.teleportRequest(x, y, z, yaw, pitch, flags);
        mcsrpractice$record(handler.player);
    }

    @Redirect(method = "teleport", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/network/ServerPlayerEntity;teleport(Lnet/minecraft/server/world/ServerWorld;DDDFF)V"))
    private static void mcsrpractice$otherWorld(ServerPlayerEntity player, ServerWorld world, double x, double y, double z, float yaw, float pitch) {
        player.teleport(world, x, y, z, yaw, pitch);
        mcsrpractice$record(player);
    }

    private static void mcsrpractice$record(ServerPlayerEntity p) {
        RunRecorder.INSTANCE.serverEvent("tp", "", p.getX() + ";" + p.getY() + ";" + p.getZ(),
                String.valueOf(RunRecorder.dimOf(p.world.getRegistryKey())));
    }
}
