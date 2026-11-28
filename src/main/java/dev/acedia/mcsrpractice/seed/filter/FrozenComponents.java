package dev.acedia.mcsrpractice.seed.filter;
import java.util.*;
import java.util.function.Predicate;
import net.minecraft.util.math.BlockPos;

/** 生成済み・不変の源の集合のみを数える。後から源が増える途中のグラフには使わない。 */
final class FrozenComponents {
 static int count(Set<BlockPos> sources,Predicate<BlockPos> visible,int stopAt){
  if(stopAt<1)throw new IllegalArgumentException("正のしきい値");int count=0;
  while(!sources.isEmpty()){
   BlockPos start=sources.iterator().next();sources.remove(start);ArrayDeque<BlockPos> queue=new ArrayDeque<>();queue.add(start);boolean exposed=false;
   while(!queue.isEmpty()){
    BlockPos p=queue.remove();exposed |= visible.test(p);
    for(int dx=-3;dx<=3;dx++)for(int dy=-3;dy<=3;dy++)for(int dz=-3;dz<=3;dz++){BlockPos next=p.add(dx,dy,dz);if(sources.remove(next))queue.add(next);}
   }
   if(exposed&&++count>=stopAt)return count;
  }
  return count;
 }
}
