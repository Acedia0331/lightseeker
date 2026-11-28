package dev.acedia.mcsrpractice.mixin;
import net.minecraft.entity.Entity;
import net.minecraft.server.world.ServerWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
@Mixin(net.minecraft.entity.Entity.class)
public abstract class EntityPortalTransitionMixin {
 @Redirect(method="tickNetherPortal",at=@At(value="INVOKE",target="Lnet/minecraft/entity/Entity;changeDimension(Lnet/minecraft/server/world/ServerWorld;)Lnet/minecraft/entity/Entity;"))
 private Entity p1$portal(Entity entity,ServerWorld destination){return dev.acedia.mcsrpractice.record.PortalTransitions.travel(entity,destination);}
}
