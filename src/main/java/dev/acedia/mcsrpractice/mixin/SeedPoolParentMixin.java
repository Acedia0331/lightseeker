package dev.acedia.mcsrpractice.mixin;
import dev.acedia.mcsrpractice.seed.assist.RampartAssist;
import net.minecraft.structure.PoolStructurePiece;
import net.minecraft.util.shape.VoxelShape;
import org.apache.commons.lang3.mutable.MutableObject;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(targets="net.minecraft.structure.pool.StructurePoolBasedGenerator$StructurePoolGenerator")
public abstract class SeedPoolParentMixin {
 @Inject(method="generatePiece",at=@At("HEAD"))
 private void parent(PoolStructurePiece p,MutableObject<VoxelShape> shape,int y,int size,boolean b,CallbackInfo ci){RampartAssist.parent(p);}
 /** The jigsaw being expanded, read before its pool is drawn (which side a stable side wall goes to). */
 @Redirect(method="generatePiece",at=@At(value="FIELD",target="Lnet/minecraft/structure/Structure$StructureBlockInfo;pos:Lnet/minecraft/util/math/BlockPos;",opcode=org.objectweb.asm.Opcodes.GETFIELD))
 private net.minecraft.util.math.BlockPos jigsaw(net.minecraft.structure.Structure.StructureBlockInfo info){RampartAssist.jigsaw(info.pos);return info.pos;}
 @Redirect(method="generatePiece",at=@At(value="INVOKE",target="Ljava/util/List;add(Ljava/lang/Object;)Z"))
 private boolean auditPlacement(java.util.List<Object> children,Object piece){
  RampartAssist.placed((PoolStructurePiece)piece);return children.add(piece);
 }
}
