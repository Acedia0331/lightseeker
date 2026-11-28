package dev.acedia.mcsrpractice.seed.assist;
import com.google.gson.*;
import dev.acedia.mcsrpractice.seed.filter.*;
import net.minecraft.structure.*;
import net.minecraft.world.gen.ChunkRandom;
import net.minecraft.world.gen.feature.*;
import net.minecraft.util.math.BlockPos;
import java.util.*;

/** Only a pre-cull. Actual blocks, chests and bartering remain phase-three decisions. */
public final class ShapePrefilter {
 public static volatile boolean benchmarkReference;
 private static final ThreadLocal<Boolean> disabled=ThreadLocal.withInitial(()->false);
 public static boolean allow(String kind,JsonObject p,EvaluationContext c,VanillaStructures.Hit h){
  if(benchmarkReference||disabled.get()||!kind.equals("bastion")||!h.variant.equals("housing")||!p.has("housing")
     ||!Parameters.bool(p.getAsJsonObject("housing"),"double_triple",false)
     ||Parameters.bool(p,"fix_ramparts",false))return true;
  // A pure vanilla piece layout; no chunks, loot contexts or ServerWorld.
  synchronized(VanillaTemplates.class){
   BastionRemnantFeatureConfig config=null;
   for(ConfiguredStructureFeature<?,?> f:h.biome.method_28413())if(f.field_24835==StructureFeature.BASTION_REMNANT)config=(BastionRemnantFeatureConfig)f.field_24836;
   if(config==null)return true;
   ChunkRandom random=new ChunkRandom();random.setCarverSeed(c.seed(),h.pos.x,h.pos.z);
   List<StructurePiece> pieces=new ArrayList<>();
   BastionRemnantGenerator.addPieces(c.generator(),VanillaTemplates.manager(),new BlockPos(h.pos.x*16,33,h.pos.z*16),pieces,random,config);
   int triples=0;
   for(StructurePiece piece:pieces){String t=piece.getTag().getCompound("pool_element").getString("location");
    if(t.contains("/ramparts/")&&VanillaTemplates.chests(t)>=3)triples++;
   }
   return triples>=2;
  }
 }
 private ShapePrefilter(){}
}
