package dev.acedia.mcsrpractice.state;

import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.server.integrated.IntegratedServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;

/**
 * シングルプレイ(内蔵サーバー)の「サーバー側の本当の状態」を読むための入口。
 * マルチプレイでは全部 null を返す(クライアントの値だけで表示する)。
 * 読むだけで書き換えはしない。別スレッドの値なので1tickずれることはある。
 */
public final class ServerView {
    private ServerView() {
    }

    public static ServerPlayerEntity player(MinecraftClient mc) {
        IntegratedServer server = mc.getServer();
        if (server == null || mc.player == null || server.getPlayerManager() == null) {
            return null;
        }
        return server.getPlayerManager().getPlayer(mc.player.getUuid());
    }

    /** このワールドにいる、自分のプレイヤー(LAN に公開しているときのほかの人は見ない)。いなければ null。サーバースレッドから */
    public static ServerPlayerEntity host(ServerWorld world) {
        for (ServerPlayerEntity p : world.getPlayers()) {
            if (world.getServer().isHost(p.getGameProfile())) {
                return p;
            }
        }
        return null;
    }

    /** クライアントが今いるディメンションのサーバー側ワールド */
    public static ServerWorld world(MinecraftClient mc) {
        IntegratedServer server = mc.getServer();
        if (server == null || mc.world == null) {
            return null;
        }
        try {
            return server.getWorld(mc.world.getRegistryKey());
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** クライアントのエンティティに対応するサーバー側のエンティティ(同じ id) */
    public static Entity entity(MinecraftClient mc, Entity client) {
        if (client == null) {
            return null;
        }
        ServerWorld w = world(mc);
        if (w == null) {
            return null;
        }
        try {
            return w.getEntityById(client.getEntityId());
        } catch (RuntimeException e) {
            return null;
        }
    }
}
