package dev.acedia.mcsrpractice.mixin;
import dev.acedia.mcsrpractice.seed.assist.RampartAssist;
import net.minecraft.structure.pool.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import java.util.*;
@Mixin(StructurePool.class)
public abstract class SeedPoolAssistMixin {
 @Inject(method="getElementIndicesInRandomOrder",at=@At("RETURN"),cancellable=true)
 private void choose(Random r,CallbackInfoReturnable<List<StructurePoolElement>> ci){
  List<StructurePoolElement> before=ci.getReturnValue(),after=RampartAssist.choose((StructurePool)(Object)this,before);if(after!=before)ci.setReturnValue(after);
 }
}
