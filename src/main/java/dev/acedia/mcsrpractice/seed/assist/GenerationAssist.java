package dev.acedia.mcsrpractice.seed.assist;
import com.google.gson.*;
import dev.acedia.mcsrpractice.seed.*;
import dev.acedia.mcsrpractice.seed.filter.*;
import dev.acedia.mcsrpractice.seed.verify.*;
import dev.acedia.mcsrpractice.seed.world.*;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.*;
import net.minecraft.world.biome.source.BiomeAccess;
import net.minecraft.world.chunk.*;
import net.minecraft.world.gen.*;
import net.minecraft.world.gen.carver.*;
import net.minecraft.world.gen.chunk.ChunkGenerator;
import java.util.*;

/**
 * Versioned, persisted deterministic plans. Ordinary worlds have no binding.
 * カスタムのとき自動で、チェストの中身(chests)・溶岩湖(lava_lakes)・埋もれた宝の周りの構造物とスポナー部屋(clear_areas)も合わせる。
 * どれも乱数を引く回数は変えず、決めたチャンク・決めたチェストだけを変える。
 */
public final class GenerationAssist {
 private static final Map<ChunkGenerator,JsonObject> BINDINGS=Collections.synchronizedMap(new WeakHashMap<>());
 private static final int[][] CAPS=loadCaps("caps"), ALL_CAPS=loadCaps("all_caps");
 private static final ThreadLocal<String> ADDED_SOURCE=new ThreadLocal<>();
 public static String addedKind(){return ADDED_SOURCE.get();}
 private static int[][] loadCaps(String key){
  try(java.io.Reader r=new java.io.InputStreamReader(GenerationAssist.class.getResourceAsStream("/seedpicker/ravine-density-v1.json"),java.nio.charset.StandardCharsets.UTF_8)){
   JsonArray a=new JsonParser().parse(r).getAsJsonObject().getAsJsonArray(key);int[][] v=new int[a.size()][4];for(int i=0;i<a.size();i++)for(int j=0;j<4;j++)v[i][j]=a.get(i).getAsJsonArray().get(j).getAsInt();return v;
  }catch(Exception e){throw new IllegalStateException("渓谷密度の基準が読めません",e);}
 }
 public static int cap(int radius,double fraction){return CAPS[radius-1][Math.min(3,(int)(fraction*4))];}
 public static int allCap(int radius,double fraction){return ALL_CAPS[radius-1][Math.min(3,(int)(fraction*4))];}
 /** こだわりに書く、生成補助のスイッチ(SeedPlayOptions がカスタムのとき自動で書く) */
 public static final List<String> ASSIST_KEYS=Arrays.asList("ravine_assist","fix_ramparts","loot_assist","lava_assist","clear_assist");
 /** 計画に入る並び(古い記録には無いものもある) */
 static final List<String> PLAN_KEYS=Arrays.asList("ravines","ravine_candidates","ramparts","chests","lava_lakes","targets","clear_areas","keep");
 public static JsonObject empty(){JsonObject p=new JsonObject();p.addProperty("version",1);for(String k:PLAN_KEYS)p.add(k,new JsonArray());return p;}
 static JsonArray arr(JsonObject plan,String key){if(!plan.has(key)||!plan.get(key).isJsonArray())plan.add(key,new JsonArray());return plan.getAsJsonArray(key);}
 public static boolean requested(JsonElement e){
  if(e==null)return false;if(e.isJsonArray()){for(JsonElement v:e.getAsJsonArray())if(requested(v))return true;}
  if(e.isJsonObject())for(Map.Entry<String,JsonElement> v:e.getAsJsonObject().entrySet()){
   if(ASSIST_KEYS.contains(v.getKey())&&v.getValue().isJsonPrimitive()&&v.getValue().getAsBoolean())return true;
   if((v.getValue().isJsonObject()||v.getValue().isJsonArray())&&requested(v.getValue()))return true;
  }return false;
 }
 public static JsonObject prepare(FilterSet f,SeedValues values,SeedDimension dimension){
  if(!requested(f.json))return null;EvaluationContext c=new EvaluationContext(values);f.evaluate(c,2,dimension,new JsonObject());return c.assistPlan;
 }
 /** Chosen phase-two goal locations. No world or blocks are consulted. */
 public static void goal(JsonObject prefs,EvaluationContext c,VanillaStructures.Hit hit){
  boolean any=false;for(String k:ASSIST_KEYS)any|=Parameters.bool(prefs,k,false);
  if(any&&c.assistPlan==null)c.assistPlan=empty();
  if(c.assistPlan!=null){
   // 目当ての構造物そのものは、周りの構造物を消すときも残す
   JsonObject k=new JsonObject();k.addProperty("kind",hit.feature.getName());k.addProperty("cx",hit.pos.x);k.addProperty("cz",hit.pos.z);arr(c.assistPlan,"keep").add(k);
  }
  if(Parameters.bool(prefs,"clear_assist",false)){
   // スポーン地点は段階2の見積もり(実際のスポーン地点は数チャンクずれることがあるので広めに消す)
   BlockPos sp=c.spawn();
   JsonObject a=new JsonObject();a.addProperty("cx",sp.getX()>>4);a.addProperty("cz",sp.getZ()>>4);a.addProperty("radius",GoalExtras.CLEAR_RANGE+SPAWN_MARGIN);arr(c.assistPlan,"clear_areas").add(a);
   JsonObject b=new JsonObject();b.addProperty("cx",hit.pos.x);b.addProperty("cz",hit.pos.z);b.addProperty("radius",GoalExtras.CLEAR_RANGE);arr(c.assistPlan,"clear_areas").add(b);
  }
  boolean loot=Parameters.bool(prefs,"loot_assist",false)&&(Parameters.integer(prefs,"min_iron_total",0)>0||Parameters.integer(prefs,"min_food",0)>0||Parameters.bool(prefs,"looting_sword",false));
  boolean lava=Parameters.bool(prefs,"lava_assist",false)&&Parameters.integer(prefs,"min_lava_lakes",0)>0;
  if(loot||lava){
   JsonObject t=new JsonObject();t.addProperty("kind",hit.feature.getName());t.addProperty("cx",hit.pos.x);t.addProperty("cz",hit.pos.z);
   t.add("prefs",SeedFiles.copy(prefs));t.addProperty("loot",loot);t.addProperty("lava",lava);arr(c.assistPlan,"targets").add(t);
  }
  if(Parameters.bool(prefs,"fix_ramparts",false)) {
   if(c.assistPlan==null)c.assistPlan=empty();
   JsonObject r=new JsonObject();r.addProperty("cx",hit.pos.x);r.addProperty("cz",hit.pos.z);r.add("prefs",SeedFiles.copy(prefs));r.addProperty("selection_version",2);r.addProperty("selection_seed",Long.toString(c.seed()));
   c.assistPlan.getAsJsonArray("ramparts").add(r);
  }
  if(!Parameters.bool(prefs,"ravine_assist",false)||Parameters.integer(prefs,"min_ravines",0)==0)return;
  if(c.assistPlan==null)c.assistPlan=empty();
  int radius=Parameters.integer(prefs,"ravine_within",4),x=hit.pos.x,z=hit.pos.z,required=Parameters.integer(prefs,"min_ravines",0);
  ChunkGenerator g=c.generator();double water=RavineSurvey.fraction(g,x,z,radius);int limit=cap(radius,water);
  List<int[]> natural=RavineSurvey.starts(c.seed(),x,z,radius+8,g,false);
  int in=RavineSurvey.starts(c.seed(),x,z,radius,g,true).size(), allInside=0;
  for(int[] n:natural)if(Math.abs(n[0]-x)<=radius&&Math.abs(n[1]-z)<=radius)allInside++;
  int allLimit=allCap(radius,water);
  JsonObject target=new JsonObject();target.addProperty("cx",x);target.addProperty("cz",z);target.addProperty("kind",hit.feature.getName());target.addProperty("radius",radius);target.addProperty("required",required);target.addProperty("ocean",water);target.addProperty("natural_starts",in);target.addProperty("cap",limit);target.addProperty("natural_all_starts",allInside);target.addProperty("all_cap",allLimit);
  JsonArray candidates=new JsonArray();List<int[]> positions=new ArrayList<>();
  for(int a=x-radius;a<=x+radius;a++)for(int b=z-radius;b<=z+radius;b++)if(RavineSurvey.ocean(g,a,b)&&RavineSurvey.fraction(g,a,b,2)>=.8)positions.add(new int[]{a,b});
  final long worldSeed=c.seed();positions.sort(Comparator.comparingLong(p->mix(worldSeed^ChunkPos.toLong(p[0],p[1]))));
  for(int[] pos:positions){
   if(candidates.size()>=Math.min(required,Math.max(0,Math.min(limit-in,allLimit-allInside))))break;
   boolean close=false;for(int[] n:natural)if(Math.hypot(n[0]-pos[0],n[1]-pos[1])<4){close=true;break;}
   if(close)continue;
   for(JsonElement te:c.assistPlan.getAsJsonArray("ravine_candidates"))for(JsonElement ce:te.getAsJsonObject().getAsJsonArray("candidates")){
    JsonObject q=ce.getAsJsonObject();if(Math.hypot(q.get("cx").getAsInt()-pos[0],q.get("cz").getAsInt()-pos[1])<4)close=true;
   }
   if(close)continue;
   int existingHere=0;
   for(JsonElement te:c.assistPlan.getAsJsonArray("ravine_candidates")){
    JsonObject other=te.getAsJsonObject();int ox=other.get("cx").getAsInt(),oz=other.get("cz").getAsInt(),rr=other.get("radius").getAsInt();
    int otherCount=other.get("natural_starts").getAsInt(),otherAll=other.get("natural_all_starts").getAsInt();
    for(JsonElement oe:c.assistPlan.getAsJsonArray("ravine_candidates"))for(JsonElement ce:oe.getAsJsonObject().getAsJsonArray("candidates")){
     JsonObject q=ce.getAsJsonObject();if(Math.abs(q.get("cx").getAsInt()-ox)<=rr&&Math.abs(q.get("cz").getAsInt()-oz)<=rr){otherCount++;otherAll++;}
    }
    for(JsonElement ce:other.getAsJsonArray("candidates")){JsonObject q=ce.getAsJsonObject();if(Math.abs(q.get("cx").getAsInt()-x)<=radius&&Math.abs(q.get("cz").getAsInt()-z)<=radius)existingHere++;}
    for(JsonElement ce:candidates){JsonObject q=ce.getAsJsonObject();if(Math.abs(q.get("cx").getAsInt()-ox)<=rr&&Math.abs(q.get("cz").getAsInt()-oz)<=rr){otherCount++;otherAll++;}}
    if(Math.abs(pos[0]-ox)<=rr&&Math.abs(pos[1]-oz)<=rr&&(otherCount>=other.get("cap").getAsInt()||otherAll>=other.get("all_cap").getAsInt()))close=true;
   }
   if(close||in+existingHere+candidates.size()>=limit||allInside+existingHere+candidates.size()>=allLimit)continue;
   JsonObject start=new JsonObject();start.addProperty("cx",pos[0]);start.addProperty("cz",pos[1]);start.addProperty("seed",Long.toString(shapeSeed(worldSeed,pos[0],pos[1])));candidates.add(start);natural.add(pos);
  }
  target.add("candidates",candidates);c.assistPlan.getAsJsonArray("ravine_candidates").add(target);
 }
 public static long mix(long value){value=(value^(value>>>30))*0xbf58476d1ce4e5b9L;value=(value^(value>>>27))*0x94d049bb133111ebL;return value^(value>>>31);}
 public static long shapeSeed(long seed,int cx,int cz){
  long base=mix(seed^ChunkPos.toLong(cx,cz)^0x524156494e453136L);
  for(int i=0;i<1000000;i++){
   long n=mix(base+i);Random r=new Random(n);if(r.nextFloat()>.02f)continue;
   r.nextInt(16);int y=r.nextInt(r.nextInt(40)+8)+20;r.nextInt(16);r.nextFloat();r.nextFloat();float width=(r.nextFloat()*2+r.nextFloat())*2;
   if(y<=24&&width>=4.5f&&DeepRavineProbe.reachesLava(n,cx,cz))return n;
  }throw new IllegalStateException("渓谷の形が見つかりません");
 }
 /** Only real natural blocks determine the deficit; locations and seeds were planned in phase two. */
 public static JsonObject activate(JsonObject planned,HeadlessWorld natural,SeedValues values){
  JsonObject result=SeedFiles.copy(planned);JsonArray added=result.getAsJsonArray("ravines");
  EvaluationContext c=new EvaluationContext(values,natural);c.dimension=SeedDimension.OVERWORLD;
  // チェストの中身と溶岩湖: 自然のワールドで足りない分だけ
  for(JsonElement e:arr(result,"targets")){
   JsonObject t=e.getAsJsonObject();
   VanillaStructures.Hit hit=VanillaStructures.fromWorld(natural.getOverworld(),t.get("kind").getAsString(),t.get("cx").getAsInt(),t.get("cz").getAsInt());
   if(hit.start==null||!hit.start.hasChildren())continue;
   JsonObject prefs=t.getAsJsonObject("prefs");
   if(t.get("loot").getAsBoolean())planLoot(result,natural.getOverworld(),hit,prefs,values.overworld,t);
   if(t.get("lava").getAsBoolean())planLava(result,c,hit,prefs,values.overworld,t);
  }
  for(JsonElement e:result.getAsJsonArray("ravine_candidates")){
   JsonObject t=e.getAsJsonObject();int required=t.get("required").getAsInt();
   int found=GoalExtras.naturalRavines(c,t.get("cx").getAsInt(),t.get("cz").getAsInt(),t.get("radius").getAsInt());t.addProperty("natural_visible",found);
   int deficit=Math.max(0,required-found),used=0;
   t.addProperty("deficit",deficit);
  }
  for(JsonElement e:result.getAsJsonArray("ravine_candidates")){
   JsonObject t=e.getAsJsonObject();int used=0;
   for(JsonElement candidate:t.getAsJsonArray("candidates")){
    JsonObject start=candidate.getAsJsonObject();int sx=start.get("cx").getAsInt(),sz=start.get("cz").getAsInt();boolean full=false;
    for(JsonElement oe:result.getAsJsonArray("ravine_candidates")){
     JsonObject o=oe.getAsJsonObject();int radius=o.get("radius").getAsInt(),ox=o.get("cx").getAsInt(),oz=o.get("cz").getAsInt(),n=0;
     if(Math.abs(sx-ox)>radius||Math.abs(sz-oz)>radius)continue;
     for(JsonElement ce:added){JsonObject q=ce.getAsJsonObject();if(Math.abs(q.get("cx").getAsInt()-ox)<=radius&&Math.abs(q.get("cz").getAsInt()-oz)<=radius)n++;}
     if(n>=o.get("deficit").getAsInt())full=true;
    }
    if(!full){added.add(candidate);used++;}
   }t.addProperty("added",used);
  }return result;
 }
 public static void bind(ServerWorld world){
  ChunkGenerator g=world.getChunkManager().getChunkGenerator();BINDINGS.remove(g);
  JsonObject record=WorldSeeds.record(world.getServer());
  if(record==null||!record.has("practice_only")||!record.get("practice_only").getAsBoolean()||!record.has("generation_assist"))return;
  JsonObject plan=record.getAsJsonObject("generation_assist");if(plan.get("version").getAsInt()!=1)throw new IllegalStateException("未対応の生成補助記録");
  SeedDimension dimension=SeedDimension.of(world.getRegistryKey());
  if(dimension!=SeedDimension.END)BINDINGS.put(g,forPlay(plan,dimension));
 }
 /**
  * 実際に遊ぶワールドで使う計画。溶岩湖・チェスト・周りの構造物・海溝はオーバーワールドの条件なので、
  * ネザー(と不明な次元)では塁壁の固定だけを使う。計画そのものは書き換えない。
  */
 public static JsonObject forPlay(JsonObject plan,SeedDimension dimension){
  if(dimension==SeedDimension.OVERWORLD)return plan;
  JsonObject copy=SeedFiles.copy(plan);
  for(String key:Arrays.asList("ravines","ravine_candidates","chests","lava_lakes","targets","clear_areas","keep"))copy.add(key,new JsonArray());
  return copy;
 }
 /** 自然のワールドを先に作って、足りない分を測る必要があるか */
 public static boolean needsNatural(JsonObject plan){return hasRavineCandidates(plan)||(plan!=null&&arr(plan,"targets").size()>0);}
 /** 自然のワールドから足したものがあるか(あれば作り直して確かめる) */
 public static boolean added(JsonObject plan){return plan!=null&&(arr(plan,"ravines").size()>0||arr(plan,"chests").size()>0||arr(plan,"lava_lakes").size()>0);}
 public static boolean hasRavineCandidates(JsonObject plan){
  if(plan==null)return false;for(JsonElement e:plan.getAsJsonArray("ravine_candidates"))if(e.getAsJsonObject().getAsJsonArray("candidates").size()>0)return true;return false;
 }
 public static JsonObject binding(ChunkGenerator g){return BINDINGS.get(g);}
 public static void carve(ChunkGenerator g,long seed,BiomeAccess access,Chunk chunk,GenerationStep.Carver step){
  if(step!=GenerationStep.Carver.LIQUID)return;JsonObject plan=binding(g);if(plan==null||plan.getAsJsonArray("ravines").size()==0)return;
  ChunkPos target=chunk.getPos();if(!RavineSurvey.ocean(g,target.x,target.z))return;
  UnderwaterRavineCarver carver=new UnderwaterRavineCarver(ProbabilityConfig.CODEC);
  for(JsonElement e:plan.getAsJsonArray("ravines")){
   JsonObject p=e.getAsJsonObject();int x=p.get("cx").getAsInt(),z=p.get("cz").getAsInt();if(Math.abs(x-target.x)>8||Math.abs(z-target.z)>8)continue;
   Random r=new Random(p.get("seed").getAsLong());r.nextFloat();
   ADDED_SOURCE.set("assisted_"+x+"_"+z);
   try {carver.carve(chunk,access.withSource(g.getBiomeSource())::getBiome,r,g.getSeaLevel(),x,z,target.x,target.z,((ProtoChunk)chunk).getOrCreateCarvingMask(step),new ProbabilityConfig(.02f));}
   finally{ADDED_SOURCE.remove();}
  }
 }
 public static JsonObject reserved(SeedPicker picker,FilterSet filter,SeedValues values)throws java.io.IOException{
  if(!requested(filter.json))return null;JsonObject result=empty();
  for(SeedDimension d:SeedDimension.values()){
   SeedDimension selected=filter.mode.equals("single")?null:d;long seed=selected==null?values.overworld:values.get(d);
   for(JsonObject row:picker.pool(filter,selected).list())if(row.get("seed").getAsLong()==seed){
    JsonObject m=row.has("measured")?row.getAsJsonObject("measured"):new JsonObject();
    if(!row.has("verified")||!row.get("verified").getAsBoolean())throw new IllegalStateException("生成補助は確認済みシードだけです");
    if(m.has("generation_assist"))for(String key:PLAN_KEYS)for(JsonElement e:arr(m.getAsJsonObject("generation_assist"),key))arr(result,key).add(e);
    break;
   }
   if(selected==null)break;
  }return result;
 }
 public static boolean verified(net.minecraft.server.MinecraftServer server,SeedValues values,SeedDimension dimension,JsonObject measured){
  if(dimension!=null&&dimension!=SeedDimension.OVERWORLD)return true;
  JsonObject record=WorldSeeds.record(server);if(record==null||!record.has("generation_assist"))return true;
  JsonObject plan=record.getAsJsonObject("generation_assist");ServerWorld w=server.getOverworld();boolean all=true;JsonArray evidence=new JsonArray();
  for(JsonElement e:plan.getAsJsonArray("ravines")){
   JsonObject start=e.getAsJsonObject();int x=start.get("cx").getAsInt(),z=start.get("cz").getAsInt(),visible=0;
   for(BlockPos p:GenerationEvidence.sources(values.overworld,"assisted_"+x+"_"+z)){
    if(!w.getBlockState(p).isOf(net.minecraft.block.Blocks.LAVA)||w.getTopY(net.minecraft.world.Heightmap.Type.OCEAN_FLOOR,p.getX(),p.getZ())>11)continue;
    boolean inside=false;
    for(JsonElement te:plan.getAsJsonArray("ravine_candidates")){JsonObject t=te.getAsJsonObject();int radius=t.get("radius").getAsInt();if(Math.abs((p.getX()>>4)-t.get("cx").getAsInt())<=radius&&Math.abs((p.getZ()>>4)-t.get("cz").getAsInt())<=radius)inside=true;}
    if(inside)visible++;
   }
   JsonObject row=SeedFiles.copy(start);row.addProperty("visible_lava_sources",visible);evidence.add(row);all&=visible>0;
  }
  if(evidence.size()>0)measured.add("assisted_ravine_evidence",evidence);return all&&densityOkay(plan,values.overworld,measured);
 }
 public static boolean densityOkay(JsonObject plan,long seed,JsonObject measured){
  boolean okay=true;JsonArray evidence=new JsonArray();
  for(JsonElement te:plan.getAsJsonArray("ravine_candidates")){
   JsonObject t=te.getAsJsonObject();int x=t.get("cx").getAsInt(),z=t.get("cz").getAsInt(),r=t.get("radius").getAsInt(),added=0;
   for(JsonElement e:plan.getAsJsonArray("ravines")){JsonObject s=e.getAsJsonObject();if(Math.abs(s.get("cx").getAsInt()-x)<=r&&Math.abs(s.get("cz").getAsInt()-z)<=r)added++;}
   if(added==0)continue;int natural=RavineSurvey.starts(seed,x,z,r,null,false).size(),cap=allCap(r,t.get("ocean").getAsDouble());
   JsonObject row=new JsonObject();row.addProperty("cx",x);row.addProperty("cz",z);row.addProperty("natural_all_starts",natural);row.addProperty("added",added);row.addProperty("all_cap",cap);evidence.add(row);okay&=natural+added<=cap;
  }
  if(evidence.size()>0)measured.add("assisted_density_evidence",evidence);return okay;
 }

 /** 段階2のスポーン地点と実際のスポーン地点のずれの分、スポーン地点の周りは広めに消す(チャンク) */
 static final int SPAWN_MARGIN=2;
 private static final List<String> CLEAR_KINDS=Arrays.asList("mineshaft","ocean_ruin","shipwreck","ruined_portal");

 private static boolean inAreas(JsonObject plan,int x,int z){
  for(JsonElement e:arr(plan,"clear_areas")){JsonObject a=e.getAsJsonObject();int r=a.get("radius").getAsInt();
   if(Math.abs(x-a.get("cx").getAsInt())<=r&&Math.abs(z-a.get("cz").getAsInt())<=r)return true;}
  return false;
 }
 /** 埋もれた宝の周りに、廃坑・海底遺跡・沈没船・廃ポータルの始まりを作らない(目当ての構造物は残す) */
 public static boolean suppressStart(ChunkGenerator g,net.minecraft.world.gen.feature.StructureFeature<?> f,ChunkPos pos){
  JsonObject plan=binding(g);if(plan==null||!plan.has("clear_areas"))return false;
  String name=f.getName();if(!CLEAR_KINDS.contains(name)||!inAreas(plan,pos.x,pos.z))return false;
  for(JsonElement e:arr(plan,"keep")){JsonObject k=e.getAsJsonObject();
   if(k.get("kind").getAsString().equals(name)&&k.get("cx").getAsInt()==pos.x&&k.get("cz").getAsInt()==pos.z)return false;}
  return true;
 }
 /** 埋もれた宝の周りにスポナー部屋を置かない(ほかの装飾は種類ごとに乱数を引き直すので変わらない) */
 public static boolean suppressDungeon(ChunkGenerator g,BlockPos pos){
  JsonObject plan=binding(g);return plan!=null&&plan.has("clear_areas")&&inAreas(plan,pos.getX()>>4,pos.getZ()>>4);
 }

 /** チェスト1つの中身(鉄インゴット・鉄塊・食べ物・ドロップ増加の剣)。WorldInspector.inspectChest と同じ作り方 */
 static int[] loot(ServerWorld w,String table,BlockPos pos,long seed){
  net.minecraft.inventory.SimpleInventory inv=new net.minecraft.inventory.SimpleInventory(27);
  w.getServer().getLootManager().getTable(new net.minecraft.util.Identifier(table)).supplyInventory(inv,
   new net.minecraft.loot.context.LootContext.Builder(w).parameter(net.minecraft.loot.context.LootContextParameters.POSITION,pos)
    .random(seed).luck(0).build(net.minecraft.loot.context.LootContextTypes.CHEST));
  int[] v=new int[4];
  for(int i=0;i<inv.size();i++){net.minecraft.item.ItemStack s=inv.getStack(i);if(s.isEmpty())continue;
   if(s.getItem()==net.minecraft.item.Items.IRON_INGOT)v[0]+=s.getCount();
   if(s.getItem()==net.minecraft.item.Items.IRON_NUGGET)v[1]+=s.getCount();
   if(s.getItem().isFood())v[2]+=s.getCount();
   if(net.minecraft.util.registry.Registry.ITEM.getId(s.getItem()).getPath().endsWith("_sword")
     &&net.minecraft.enchantment.EnchantmentHelper.getLevel(net.minecraft.enchantment.Enchantments.LOOTING,s)>0)v[3]=1;
  }return v;
 }
 private static boolean lootOk(int[] sum,int iron,int food,boolean sword){return sum[0]+sum[1]/9>=iron&&sum[2]>=food&&(!sword||sum[3]>0);}

 /**
  * 構造物のチェストの中身の種を、条件を満たす組み合わせの中から乱数で選ぶ。種を引く回数は変えないので、ほかの生成は変わらない。
  * 自然の中身で足りていれば変えない。鉄はチェストの分だけ(アイアンゴーレムは数えない)
  */
 static void planLoot(JsonObject result,ServerWorld w,VanillaStructures.Hit hit,JsonObject prefs,long seed,JsonObject t){
  WorldInspector.Snapshot s=WorldInspector.inspect(w,hit);
  int iron=Parameters.integer(prefs,"min_iron_total",0),food=Parameters.integer(prefs,"min_food",0);
  boolean sword=Parameters.bool(prefs,"looting_sword",false);
  List<JsonObject> chests=new ArrayList<>();
  for(JsonElement e:s.chests){JsonObject r=e.getAsJsonObject();if(!r.get("table").getAsString().isEmpty())chests.add(r);}
  t.addProperty("chests",chests.size());
  if(chests.isEmpty())return;
  int n=chests.size();int[][] natural=new int[n][];int[] sum=new int[4];
  for(int i=0;i<n;i++){JsonObject r=chests.get(i);natural[i]=loot(w,r.get("table").getAsString(),pos(r),Long.parseLong(r.get("seed").getAsString()));for(int j=0;j<4;j++)sum[j]+=natural[i][j];}
  if(lootOk(sum,iron,food,sword)){t.addProperty("loot_natural",true);return;}
  // チェストごとに候補の種を作り、組み合わせを乱数で選んで、最初に条件を満たしたものにする
  // (候補はチェストが少ないほど多く作る。全部で 2万回くらい中身を作る)
  final int pool=Math.max(64,Math.min(20000,20000/n));Random rng=new Random(mix(seed^ChunkPos.toLong(hit.pos.x,hit.pos.z)^0x4C4F4F5441535354L));
  long[][] seeds=new long[n][pool];int[][][] got=new int[n][pool][];
  for(int i=0;i<n;i++){JsonObject r=chests.get(i);for(int k=0;k<pool;k++){long v;do v=rng.nextLong();while(v==0);seeds[i][k]=v;got[i][k]=loot(w,r.get("table").getAsString(),pos(r),v);}}
  int[] pick=new int[n];
  for(int tries=0;tries<200000;tries++){
   int[] total=new int[4];
   for(int i=0;i<n;i++){pick[i]=rng.nextInt(pool);for(int j=0;j<4;j++)total[j]+=got[i][pick[i]][j];}
   if(!lootOk(total,iron,food,sword))continue;
   for(int i=0;i<n;i++){JsonObject r=chests.get(i),q=new JsonObject();q.add("x",r.get("x"));q.add("y",r.get("y"));q.add("z",r.get("z"));q.add("table",r.get("table"));q.addProperty("seed",Long.toString(seeds[i][pick[i]]));arr(result,"chests").add(q);}
   t.addProperty("loot_assisted",true);return;
  }
  t.addProperty("loot_unreachable",true);
 }
 private static BlockPos pos(JsonObject r){return new BlockPos(r.get("x").getAsInt(),r.get("y").getAsInt(),r.get("z").getAsInt());}

 /**
  * 足りない数の溶岩湖を置くチャンクを決める。構造物(とその周り1チャンク)・海・自然の溶岩の近くは避け、置くチャンクどうしは2チャンク以上離す。
  * 置く場所の形は、生成のとき地表で湖が作れるまで乱数を変えて試す(lavaLakes)
  */
 static void planLava(JsonObject result,EvaluationContext c,VanillaStructures.Hit hit,JsonObject prefs,long seed,JsonObject t){
  int need=Parameters.integer(prefs,"min_lava_lakes",0),within=Parameters.integer(prefs,"lava_within",GoalExtras.RANGE_DEFAULT);
  int natural=GoalExtras.naturalLavaLakes(c,hit.pos.x,hit.pos.z,within);t.addProperty("natural_lava_lakes",natural);
  int deficit=Math.max(0,need-natural);t.addProperty("lava_deficit",deficit);if(deficit==0)return;
  ChunkGenerator g=c.generator();ServerWorld w=c.world();
  // 構造物の部品があるチャンクと、その隣は避ける(村の区画には溶岩湖ができない。ピラミッドを壊さない)
  Set<Long> avoid=new HashSet<>();
  for(net.minecraft.structure.StructurePiece piece:hit.start.getChildren()){net.minecraft.util.math.BlockBox b=piece.getBoundingBox();
   for(int a=(b.minX>>4)-1;a<=(b.maxX>>4)+1;a++)for(int z=(b.minZ>>4)-1;z<=(b.maxZ>>4)+1;z++)avoid.add(ChunkPos.toLong(a,z));}
  // 地表から見える自然の溶岩の近くも避ける(つながって1つに数えられないように)
  for(BlockPos p:dev.acedia.mcsrpractice.seed.verify.GenerationEvidence.sources(seed,"lava_pool"))
   if(w.getTopY(net.minecraft.world.Heightmap.Type.WORLD_SURFACE,p.getX(),p.getZ())<=p.getY()+1)
    for(int a=-1;a<=1;a++)for(int b=-1;b<=1;b++)avoid.add(ChunkPos.toLong((p.getX()>>4)+a,(p.getZ()>>4)+b));
  List<int[]> cells=new ArrayList<>();
  for(int a=hit.pos.x-within;a<=hit.pos.x+within;a++)for(int b=hit.pos.z-within;b<=hit.pos.z+within;b++){
   if(avoid.contains(ChunkPos.toLong(a,b))||RavineSurvey.ocean(g,a,b))continue;
   int rough=roughness(w,g,a,b);if(rough<=8)cells.add(new int[]{a,b,rough<=3?0:rough<=5?1:2});
  }
  // 平らなチャンクから(同じ平らさの中は乱数の順)
  final long s0=seed;cells.sort(Comparator.comparingInt((int[] p)->p[2]).thenComparingLong(p->mix(s0^ChunkPos.toLong(p[0],p[1])^0x4C415641L)));
  // 地形で湖が作れないことがあるので、1つ多く置く(多いのは条件を満たす)
  int placed=0,want=deficit+1;
  for(int[] p:cells){
   if(placed>=want)break;boolean close=false;
   for(JsonElement e:arr(result,"lava_lakes")){JsonObject q=e.getAsJsonObject();if(Math.max(Math.abs(q.get("cx").getAsInt()-p[0]),Math.abs(q.get("cz").getAsInt()-p[1]))<2)close=true;}
   if(close)continue;
   JsonObject q=new JsonObject();q.addProperty("cx",p[0]);q.addProperty("cz",p[1]);q.addProperty("seed",Long.toString(mix(s0^ChunkPos.toLong(p[0],p[1])^0x4C414B45L)));arr(result,"lava_lakes").add(q);placed++;
  }
  t.addProperty("lava_added",placed);
 }

 /** 湖の広さ(チャンクの周り4ブロックまで)の地面の高さの差(自然のワールドで測る)。水がある・海面に近いときは 999 */
 private static int roughness(ServerWorld w,ChunkGenerator g,int cx,int cz){
  int lo=999,hi=-1;
  for(int x=cx*16-4;x<=cx*16+19;x+=3)for(int z=cz*16-4;z<=cz*16+19;z+=3){
   int h=w.getTopY(net.minecraft.world.Heightmap.Type.MOTION_BLOCKING_NO_LEAVES,x,z);
   if(!w.getFluidState(new BlockPos(x,h-1,z)).isEmpty())return 999;
   lo=Math.min(lo,h);hi=Math.max(hi,h);
  }
  return lo>g.getSeaLevel()+1?hi-lo:999;
 }

 /** 生成の装飾の前(ChunkGenerator.generateFeatures の最初): 決めたチャンクに、地表の溶岩湖を1つ置く */
 public static void lavaLakes(ChunkGenerator g,net.minecraft.world.ChunkRegion region,net.minecraft.world.gen.StructureAccessor accessor){
  JsonObject plan=binding(g);if(plan==null||!plan.has("lava_lakes"))return;
  int x=region.getCenterChunkX(),z=region.getCenterChunkZ();
  for(JsonElement e:plan.getAsJsonArray("lava_lakes")){JsonObject q=e.getAsJsonObject();
   if(q.get("cx").getAsInt()!=x||q.get("cz").getAsInt()!=z)continue;
   long base=Long.parseLong(q.get("seed").getAsString());
   for(int i=0;i<64;i++){Random r=new Random(mix(base+i));
    int px=x*16+r.nextInt(16),pz=z*16+r.nextInt(16);
    // 地表から見える湖にするため、湖の広さ(16×16)に、湖の場所より3ブロックを超えて高い地面が無い所だけ試す。地面のすぐ上から下りて作る
    // (バニラの溶岩湖も、地表より高い所で選ばれたときは地表まで下りて作られる)
    int h=region.getTopY(net.minecraft.world.Heightmap.Type.WORLD_SURFACE_WG,px,pz),lo=h,hi=h;
    for(int a=-8;a<=7;a+=3)for(int b=-8;b<=7;b+=3){int v=region.getTopY(net.minecraft.world.Heightmap.Type.WORLD_SURFACE_WG,px+a,pz+b);lo=Math.min(lo,v);hi=Math.max(hi,v);}
    if(hi-h>3||h<=g.getSeaLevel())continue;
    if(net.minecraft.world.gen.feature.Feature.LAKE.generate(region,accessor,g,r,new BlockPos(px,h+1,pz),
      new net.minecraft.world.gen.feature.SingleStateFeatureConfig(net.minecraft.block.Blocks.LAVA.getDefaultState())))break;
   }
  }
 }

 /** 生成の装飾の後(ChunkGenerator.generateFeatures の最後): 決めたチェストの中身の種を差し替える */
 public static void chests(ChunkGenerator g,net.minecraft.world.ChunkRegion region){
  JsonObject plan=binding(g);if(plan==null||!plan.has("chests"))return;
  int x=region.getCenterChunkX(),z=region.getCenterChunkZ();
  for(JsonElement e:plan.getAsJsonArray("chests")){JsonObject q=e.getAsJsonObject();BlockPos p=pos(q);
   if(p.getX()>>4!=x||p.getZ()>>4!=z)continue;
   net.minecraft.block.entity.BlockEntity be=region.getBlockEntity(p);
   if(!(be instanceof net.minecraft.block.entity.LootableContainerBlockEntity))continue;
   String table=be.toTag(new net.minecraft.nbt.CompoundTag()).getString("LootTable");
   if(table.equals(q.get("table").getAsString()))
    ((net.minecraft.block.entity.LootableContainerBlockEntity)be).setLootTable(new net.minecraft.util.Identifier(table),Long.parseLong(q.get("seed").getAsString()));
  }
 }
 private GenerationAssist(){}
}
