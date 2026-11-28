package dev.acedia.mcsrpractice.mixin;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;
@Mixin(LivingEntity.class)
public interface CombatAccessor {
    @Accessor("lastDamageTaken") float p1$getlastDamageTaken();
    @Accessor("lastDamageTaken") void p1$setlastDamageTaken(float value);
    @Accessor("lastAttackedTicks") int p1$getlastAttackedTicks();
    @Accessor("lastAttackedTicks") void p1$setlastAttackedTicks(int value);
    @Accessor("itemUseTimeLeft") int p1$getitemUseTimeLeft();
    @Accessor("itemUseTimeLeft") void p1$setitemUseTimeLeft(int value);
    @Accessor("activeItemStack") net.minecraft.item.ItemStack p1$getactiveItemStack();
    @Accessor("activeItemStack") void p1$setactiveItemStack(net.minecraft.item.ItemStack value);
    @Accessor("riptideTicks") int p1$getriptideTicks();
    @Accessor("riptideTicks") void p1$setriptideTicks(int value);
    @Accessor("jumpingCooldown") int p1$getjumpingCooldown();
    @Accessor("jumpingCooldown") void p1$setjumpingCooldown(int value);
    @Accessor("playerHitTimer") int p1$getplayerHitTimer();
    @Accessor("playerHitTimer") void p1$setplayerHitTimer(int value);
    @Accessor("attackingPlayer") net.minecraft.entity.player.PlayerEntity p1$getattackingPlayer();
    @Accessor("attackingPlayer") void p1$setattackingPlayer(net.minecraft.entity.player.PlayerEntity value);
    @Accessor("attacker") net.minecraft.entity.LivingEntity p1$getattacker();
    @Accessor("attacker") void p1$setattacker(net.minecraft.entity.LivingEntity value);
    @Accessor("attacking") net.minecraft.entity.LivingEntity p1$getattacking();
    @Accessor("attacking") void p1$setattacking(net.minecraft.entity.LivingEntity value);
    @Accessor("lastAttackedTime") int p1$getlastAttackedTime();
    @Accessor("lastAttackedTime") void p1$setlastAttackedTime(int value);
    @Accessor("lastAttackTime") int p1$getlastAttackTime();
    @Accessor("lastAttackTime") void p1$setlastAttackTime(int value);
    @Invoker("setLivingFlag") void p1$flag(int mask, boolean value);
}
