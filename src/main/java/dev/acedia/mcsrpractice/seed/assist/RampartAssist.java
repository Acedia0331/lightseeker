package dev.acedia.mcsrpractice.seed.assist;
import com.google.gson.*;
import dev.acedia.mcsrpractice.seed.filter.Parameters;
import net.minecraft.structure.*;
import net.minecraft.structure.pool.*;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.gen.chunk.ChunkGenerator;
import java.util.*;

/** Changes only the choice of existing rampart pool elements. */
public final class RampartAssist {
 private static final class Context {
  final JsonObject prefs; final Set<Integer> fixed; String parent=""; int stableSlot; JsonObject choice;
  /** The first expanded piece (the start) fixes the canonical frame; parentCenter is the piece being expanded. */
  BlockPos origin,parentCenter,jigsaw; net.minecraft.util.BlockRotation originRot;
  Context(JsonObject plan){prefs=plan.getAsJsonObject("prefs");fixed=new HashSet<>();
   if(plan.has("selection_version")&&plan.get("selection_version").getAsInt()==2){
    int n=prefs.has("stable")?Parameters.integer(prefs.getAsJsonObject("stable"),"min_triple",0):0;
    fixed.addAll(stableSlots(plan.get("selection_seed").getAsLong(),plan.get("cx").getAsInt(),plan.get("cz").getAsInt(),n));
   }else if(prefs.has("stable")&&Parameters.integer(prefs.getAsJsonObject("stable"),"min_triple",0)>0)fixed.addAll(Arrays.asList(0,1,2));
  }
 }
 /** Independent fork of world seed; never consumes a vanilla pool or jigsaw draw. */
 public static List<Integer> stableSlots(long seed,int cx,int cz,int n){
  List<Integer> slots=new ArrayList<>(Arrays.asList(0,1,2));
  Collections.shuffle(slots,new Random(GenerationAssist.mix(seed^net.minecraft.util.math.ChunkPos.toLong(cx,cz)^0x535441424c453256L)));
  return new ArrayList<>(slots.subList(0,Math.max(0,Math.min(3,n))));
 }
 /** Optional validation observer; has no effect on pool choice. */
 public static volatile java.util.function.Consumer<JsonObject> observer;
 private static final ThreadLocal<Context> ACTIVE=new ThreadLocal<>();
 public static void begin(ChunkGenerator g,BlockPos start){
  ACTIVE.remove();JsonObject plan=GenerationAssist.binding(g);if(plan==null)return;
  for(JsonElement e:plan.getAsJsonArray("ramparts")){JsonObject p=e.getAsJsonObject();
   if(p.get("cx").getAsInt()==(start.getX()>>4) && p.get("cz").getAsInt()==(start.getZ()>>4)){ACTIVE.set(new Context(p));return;}
  }
 }
 public static void end(){ACTIVE.remove();}
 public static void parent(PoolStructurePiece piece){Context c=ACTIVE.get();if(c==null)return;c.parent=piece.getTag().getCompound("pool_element").getString("location");
  if(c.origin==null){c.origin=piece.getPos();c.originRot=piece.getRotation();}c.parentCenter=new BlockPos(piece.getBoundingBox().getCenter());}
 public static void jigsaw(BlockPos pos){Context c=ACTIVE.get();if(c!=null)c.jigsaw=pos;}
 /** Canonical z (start rotation undone) of a position, relative to the start piece. */
 private static int canonicalZ(Context c,BlockPos p){
  net.minecraft.util.BlockRotation r=c.originRot,inv=r==net.minecraft.util.BlockRotation.CLOCKWISE_90?net.minecraft.util.BlockRotation.COUNTERCLOCKWISE_90:r==net.minecraft.util.BlockRotation.COUNTERCLOCKWISE_90?net.minecraft.util.BlockRotation.CLOCKWISE_90:r;
  return p.subtract(c.origin).rotate(inv).getZ();
 }
 /** Stable rampart position from its parent wall : wall_base = middle; side walls by canonical z (smaller = left, as for the bridge). */
 private static String stableSide(Context c){
  if(c.parent.endsWith("hoglin_stable/walls/wall_base"))return "middle";
  if(!c.parent.contains("hoglin_stable/walls/side_wall")||c.origin==null||c.parentCenter==null)return "";
  // Audited (16 stables, all rotations): side walls at canonical z 7..8 and 39..40, wall_base at 23..24.
  return canonicalZ(c,c.parentCenter)<24?"left":"right";
 }
 public static List<StructurePoolElement> choose(StructurePool pool,List<StructurePoolElement> vanilla){
  Context c=ACTIVE.get();if(c==null)return vanilla;String id=pool.getId().getPath(),wanted=null;
  if(observer!=null&&!id.equals("empty"))c.choice=null;
  if(id.equals("bastion/units/ramparts")&&c.prefs.has("housing")){
   JsonObject p=c.prefs.getAsJsonObject("housing");String left=Parameters.text(p,"left","");
   if(Parameters.bool(p,"double_triple",false)||left.equals("triple"))wanted="bastion/units/ramparts/ramparts_0";
   else if(left.equals("single"))wanted="bastion/units/ramparts/ramparts_1";
   else if(left.equals("none"))wanted="bastion/units/ramparts/ramparts_2";
  }
  int slot=-1;
  if(id.equals("bastion/hoglin_stable/ramparts")){
   slot=c.stableSlot++;
   if(c.fixed.contains(slot))wanted="bastion/hoglin_stable/ramparts/ramparts_1";
   if(c.prefs.has("stable")){
    String kind=Parameters.text(c.prefs.getAsJsonObject("stable"),stableSide(c),"");
    if(kind.equals("triple"))wanted="bastion/hoglin_stable/ramparts/ramparts_1";
    else if(kind.equals("double"))wanted="bastion/hoglin_stable/ramparts/ramparts_2";
    else if(kind.equals("single"))wanted="bastion/hoglin_stable/ramparts/ramparts_3";
   }
  }
  // Stable lower walls : side_wall_1 = good (the gold gap, as GoalExtras counts it), side_wall_0 = bad.
  // The side comes from the jigsaw being expanded (same left/right as the ramparts above them).
  if(id.equals("bastion/hoglin_stable/walls")&&c.prefs.has("stable")&&c.origin!=null&&c.jigsaw!=null){
   String side=canonicalZ(c,c.jigsaw)<24?"bottom_left":"bottom_right";
   String gap=Parameters.text(c.prefs.getAsJsonObject("stable"),side,"");
   if(gap.equals("good"))wanted="bastion/hoglin_stable/walls/side_wall_1";
   else if(gap.equals("bad"))wanted="bastion/hoglin_stable/walls/side_wall_0";
  }
  if(id.equals("bastion/bridge/ramparts")&&c.prefs.has("bridge")){
   // Audited in all rotations: wall_base_0 is the smaller canonical z (existing left definition).
   String side=c.parent.endsWith("wall_base_0")?"left":c.parent.endsWith("wall_base_1")?"right":"";
   String kind=Parameters.text(c.prefs.getAsJsonObject("bridge"),side,"");
   if(kind.equals("triple"))wanted="bastion/bridge/ramparts/rampart_1";
   else if(kind.equals("single"))wanted="bastion/bridge/ramparts/rampart_0";
  }
  if(observer!=null&&(id.contains("/ramparts")||id.equals("bastion/hoglin_stable/walls"))){
   JsonObject row=new JsonObject();row.addProperty("pool",id);row.addProperty("slot",slot);row.addProperty("fixed",wanted!=null);row.addProperty("parent",c.parent);row.addProperty("vanilla_first",vanilla.isEmpty()?"":vanilla.get(0).toString());row.addProperty("selected",wanted);if(c.jigsaw!=null&&c.origin!=null)row.addProperty("jigsaw_z",canonicalZ(c,c.jigsaw));c.choice=row;observer.accept(row);
  }
  if(wanted==null)return vanilla;
  for(StructurePoolElement element:vanilla)if(element.toString().contains(wanted))return Collections.singletonList(element);
  throw new IllegalStateException("バニラの塁壁部品がありません: "+wanted);
 }
 public static void placed(PoolStructurePiece piece){
  java.util.function.Consumer<JsonObject> watch=observer;if(watch==null)return;Context c=ACTIVE.get();
  String template=piece.getTag().getCompound("pool_element").getString("location");if(!template.contains("/ramparts/"))return;
  JsonObject row=new JsonObject();row.addProperty("event","placed");row.addProperty("template",template);
  row.addProperty("x",piece.getPos().getX());row.addProperty("y",piece.getPos().getY());row.addProperty("z",piece.getPos().getZ());
  row.addProperty("fixed",c!=null&&c.choice!=null&&c.choice.get("fixed").getAsBoolean());
  watch.accept(row);
 }
 private RampartAssist(){}
}
