package dev.acedia.mcsrpractice.save;
import io.netty.buffer.Unpooled;
import net.minecraft.client.MinecraftClient;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.packet.s2c.play.CustomPayloadS2CPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/** Marker ordered after inventory/respawn packets; never changes the play instance on disk. */
public final class ClientCombatRestore {
 public static final Identifier CHANNEL=new Identifier("lightseeker","quickload_combat");
 private static final AtomicInteger NEXT=new AtomicInteger();
 private static final ConcurrentHashMap<Integer,Pending> PENDING=new ConcurrentHashMap<>();
 private static final class Pending {final MinecraftServer server;final UUID player;final CombatSnapshot state;Pending(ServerPlayerEntity p,CombatSnapshot s){server=p.getServer();player=p.getUuid();state=s;}}
 static void send(ServerPlayerEntity p,CombatSnapshot state){PENDING.clear();int id=NEXT.incrementAndGet();PENDING.put(id,new Pending(p,state));PacketByteBuf b=new PacketByteBuf(Unpooled.buffer());b.writeInt(id);p.networkHandler.sendPacket(new CustomPayloadS2CPacket(CHANNEL,b));}
 public static void receive(MinecraftClient mc,int id){Pending p=PENDING.remove(id);if(p!=null&&mc.getServer()==p.server&&mc.player!=null&&mc.player.getUuid().equals(p.player)){p.state.restore(mc.player);mc.player.hurtTime=0;}}
 private ClientCombatRestore(){}
}
