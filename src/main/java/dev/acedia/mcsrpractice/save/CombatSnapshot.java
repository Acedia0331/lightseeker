package dev.acedia.mcsrpractice.save;

import dev.acedia.mcsrpractice.mixin.*;
import net.minecraft.entity.*;
import net.minecraft.entity.player.*;
import net.minecraft.item.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Hand;
import java.util.*;

/** Volatile combat state omitted by vanilla entity NBT. Kept in the in-memory save only. */
final class CombatSnapshot {
 private int invul,attackTicks,useLeft,riptide,jump,hitTimer,age,attackedAt,attackAt;
 private float damage,horizontal,prevHorizontal;
 private boolean using,onGround,sprint,sneak;private Hand hand;
 private UUID attacker,attacking,player,target;private ItemStack selected;
 private Map<Item,Object> cooldowns;private int cooldownTick;
 static CombatSnapshot capture(LivingEntity e){
  CombatAccessor a=(CombatAccessor)e;CombatSnapshot s=new CombatSnapshot();
  s.invul=e.timeUntilRegen;s.damage=a.p1$getlastDamageTaken();s.attackTicks=a.p1$getlastAttackedTicks();s.useLeft=e.getItemUseTimeLeft();s.using=e.isUsingItem();if(s.using)s.hand=e.getActiveHand();
  s.riptide=a.p1$getriptideTicks();s.jump=a.p1$getjumpingCooldown();s.hitTimer=a.p1$getplayerHitTimer();s.age=e.age;s.attackedAt=a.p1$getlastAttackedTime();s.attackAt=a.p1$getlastAttackTime();
  s.attacker=id(a.p1$getattacker());s.attacking=id(a.p1$getattacking());s.player=id(a.p1$getattackingPlayer());if(e instanceof net.minecraft.entity.mob.MobEntity)s.target=id(((net.minecraft.entity.mob.MobEntity)e).getTarget());
  s.onGround=e.isOnGround();s.sprint=e.isSprinting();s.sneak=e.isSneaking();s.horizontal=e.horizontalSpeed;s.prevHorizontal=e.prevHorizontalSpeed;
  if(e instanceof PlayerEntity){PlayerEntity p=(PlayerEntity)e;s.selected=((PlayerCombatAccessor)p).p1$getSelectedItem().copy();CooldownAccessor c=(CooldownAccessor)p.getItemCooldownManager();s.cooldowns=new HashMap<>(c.p1$entries());s.cooldownTick=c.p1$tick();}
  return s;
 }
 void restore(LivingEntity e){
  CombatAccessor a=(CombatAccessor)e;e.timeUntilRegen=invul;a.p1$setlastDamageTaken(damage);a.p1$setlastAttackedTicks(attackTicks);a.p1$setjumpingCooldown(jump);a.p1$setriptideTicks(riptide);a.p1$flag(4,riptide>0);
  e.setOnGround(onGround);e.setSprinting(sprint);e.setSneaking(sneak);e.horizontalSpeed=horizontal;e.prevHorizontalSpeed=prevHorizontal;e.age=age;
  e.clearActiveItem();a.p1$flag(1,false);if(using&&!e.getStackInHand(hand).isEmpty()){e.setCurrentHand(hand);a.p1$flag(1,true);a.p1$flag(2,hand==Hand.OFF_HAND);a.p1$setactiveItemStack(e.getStackInHand(hand));a.p1$setitemUseTimeLeft(useLeft);}
  if(e instanceof PlayerEntity&&cooldowns!=null){PlayerEntity p=(PlayerEntity)e;((PlayerCombatAccessor)p).p1$setSelectedItem(selected.copy());ItemCooldownManager manager=p.getItemCooldownManager();CooldownAccessor c=(CooldownAccessor)manager;
   // Vanilla cooldown packets first, then the local marker restores the exact client phase.
   if(!e.world.isClient){for(Item i:new ArrayList<>(c.p1$entries().keySet()))manager.set(i,0);for(Map.Entry<Item,Object> en:cooldowns.entrySet())manager.set(en.getKey(),Math.max(0,((CooldownEntryAccessor)en.getValue()).p1$end()-cooldownTick));}
   c.p1$entries().clear();c.p1$entries().putAll(cooldowns);c.p1$tick(cooldownTick);
  }
 }
 void restoreReferences(LivingEntity e,Map<UUID,Entity> restored,MinecraftServer server){
  if(e instanceof net.minecraft.entity.mob.MobEntity)((net.minecraft.entity.mob.MobEntity)e).setTarget(living(find(target,restored,server)));
  CombatAccessor a=(CombatAccessor)e;a.p1$setattacker(living(find(attacker,restored,server)));a.p1$setattacking(living(find(attacking,restored,server)));Entity p=find(player,restored,server);a.p1$setattackingPlayer(p instanceof PlayerEntity?(PlayerEntity)p:null);a.p1$setplayerHitTimer(hitTimer);a.p1$setlastAttackedTime(attackedAt);a.p1$setlastAttackTime(attackAt);
 }
 private static UUID id(Entity e){return e==null?null:e.getUuid();}
 private static LivingEntity living(Entity e){return e instanceof LivingEntity?(LivingEntity)e:null;}
 private static Entity find(UUID id,Map<UUID,Entity> restored,MinecraftServer server){if(id==null)return null;if(restored.containsKey(id))return restored.get(id);for(ServerWorld w:server.getWorlds()){Entity e=w.getEntity(id);if(e!=null)return e;}return null;}
}
