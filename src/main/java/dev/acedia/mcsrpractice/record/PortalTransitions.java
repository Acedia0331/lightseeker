package dev.acedia.mcsrpractice.record;
import net.minecraft.entity.Entity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.world.World;
/** Causes are captured at the vanilla portal call sites, never inferred from coordinates. */
public final class PortalTransitions {
 private static final ThreadLocal<Entity> TRAVELLER=new ThreadLocal<>();
 public static Entity travel(Entity e,ServerWorld destination){
  Entity previous=TRAVELLER.get();World before=e.world;TRAVELLER.set(e);
  try {Entity result=e.changeDimension(destination);
   if(e instanceof ServerPlayerEntity&&result!=null&&e.world!=before&&e.world==destination){
    String key=destination.getRegistryKey()==World.NETHER?"nether":before.getRegistryKey()==World.NETHER&&destination.getRegistryKey()==World.OVERWORLD?"blind":destination.getRegistryKey()==World.END?"end":null;
    if(key!=null)RunRecorder.INSTANCE.serverEvent("split",key,"","");
   }return result;
  }finally{if(previous==null)TRAVELLER.remove();else TRAVELLER.set(previous);}
 }
 public static void credits(ServerPlayerEntity p){if(TRAVELLER.get()==p)RunRecorder.INSTANCE.serverEvent("split","credits","","");}
 private PortalTransitions(){}
}
