package dev.acedia.mcsrpractice.seed.assist;
import net.minecraft.util.math.*;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.gen.ProbabilityConfig;
import net.minecraft.world.gen.carver.UnderwaterRavineCarver;
import java.util.*;
import java.util.function.Function;

/** Runs the actual vanilla curve RNG, without a world or synthetic terrain. */
public final class DeepRavineProbe extends UnderwaterRavineCarver {
 private boolean deep;
 private DeepRavineProbe(){super(ProbabilityConfig.CODEC);}
 public static boolean reachesLava(long seed,int cx,int cz){
  DeepRavineProbe p=new DeepRavineProbe();Random random=new Random(seed);random.nextFloat();
  p.carve(null,pos->null,random,63,cx,cz,cx,cz,new BitSet(),new ProbabilityConfig(.02f));return p.deep;
 }
 @Override protected boolean carveRegion(Chunk chunk,Function<BlockPos,Biome> biome,long seed,int sea,int cx,int cz,double x,double y,double z,double horizontal,double vertical,BitSet mask){
  // Same bounding and exclusion tests as Carver.carveRegion, using vanilla's private stretch table through the inherited method.
  if(deep||9<=Math.max(MathHelper.floor(y-vertical)-1,1)||9>Math.min(MathHelper.floor(y+vertical)+1,248))return false;
  double dy=(9-.5-y)/vertical;
  for(int bx=MathHelper.floor(x-horizontal)-1;bx<=MathHelper.floor(x+horizontal)+1;bx++)
   for(int bz=MathHelper.floor(z-horizontal)-1;bz<=MathHelper.floor(z+horizontal)+1;bz++){
    double dx=(bx+.5-x)/horizontal,dz=(bz+.5-z)/horizontal;
    if(dx*dx+dz*dz<1&&!isPositionExcluded(dx,dy,dz,9)){deep=true;return false;}
   }return false;
 }
}
