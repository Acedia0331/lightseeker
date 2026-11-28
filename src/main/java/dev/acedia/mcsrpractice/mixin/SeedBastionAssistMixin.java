package dev.acedia.mcsrpractice.mixin;
import dev.acedia.mcsrpractice.seed.assist.RampartAssist;
import net.minecraft.structure.*;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.gen.ChunkRandom;
import net.minecraft.world.gen.chunk.ChunkGenerator;
import net.minecraft.world.gen.feature.BastionRemnantFeatureConfig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import java.util.List;
@Mixin(BastionRemnantGenerator.class)
public abstract class SeedBastionAssistMixin {
 @Inject(method="addPieces",at=@At("HEAD"))
 private static void begin(ChunkGenerator g,StructureManager m,BlockPos pos,List<StructurePiece> pieces,ChunkRandom r,BastionRemnantFeatureConfig f,CallbackInfo ci){RampartAssist.begin(g,pos);}
 @Inject(method="addPieces",at=@At("RETURN"))
 private static void end(ChunkGenerator g,StructureManager m,BlockPos pos,List<StructurePiece> pieces,ChunkRandom r,BastionRemnantFeatureConfig f,CallbackInfo ci){RampartAssist.end();}
}
