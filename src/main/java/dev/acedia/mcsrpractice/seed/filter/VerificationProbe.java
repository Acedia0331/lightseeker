package dev.acedia.mcsrpractice.seed.filter;
import com.google.gson.*;
import dev.acedia.mcsrpractice.seed.*;
import dev.acedia.mcsrpractice.seed.verify.*;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.gen.chunk.ChunkGenerator;
import java.util.*;
import java.util.concurrent.*;

/** 段階Bの観測だけ。合否を変えず、実際に試した構造物を後からキー別に調べる。 */
public final class VerificationProbe {
    private static volatile Session active;
    private static final class Entry {
        String kind;dev.acedia.mcsrpractice.seed.SeedDimension dimension;JsonObject prefs;EvaluationContext ctx;VanillaStructures.Hit hit;WorldInspector.Snapshot snapshot;boolean result;
    }
    private static final class Session {
        final Set<String> generated=ConcurrentHashMap.newKeySet();
        final List<Entry> entries=new ArrayList<>();
        final JsonArray conditions=new JsonArray();
        final Map<String,Long> time=new LinkedHashMap<>();
        final Map<String,Integer> chunks=new LinkedHashMap<>();
        String key="world_create";int before;long start;boolean diagnostic;
    }
    public static void start(){if(active!=null)throw new IllegalStateException("観測が実行中");active=new Session();}
    public static void key(String key){Session s=active;if(s==null)return;end();s.key=s.diagnostic?"independent/"+key:key;s.start=System.nanoTime();s.before=s.generated.size();}
    public static void end(){Session s=active;if(s==null||s.start==0)return;s.time.merge(s.key,System.nanoTime()-s.start,Long::sum);s.chunks.merge(s.key,s.generated.size()-s.before,Integer::sum);s.start=0;}
    public static void generated(ChunkGenerator generator,Chunk chunk){Session s=active;if(s!=null)s.generated.add(System.identityHashCode(generator)+":"+chunk.getPos().toLong());}
    public static void condition(String type,Decision decision){Session s=active;if(s!=null){JsonObject j=new JsonObject();j.addProperty("type",type);j.addProperty("decision",decision.name());s.conditions.add(j);}}
    public static void capture(String kind,JsonObject p,EvaluationContext c,VanillaStructures.Hit h,WorldInspector.Snapshot snapshot,boolean result){
        Session s=active;if(s==null)return;Entry e=new Entry();e.kind=kind;e.dimension=c.dimension;e.prefs=p;e.ctx=c;e.hit=h;e.snapshot=snapshot;e.result=result;s.entries.add(e);
    }
    public static JsonObject finish(){
        Session s=active;if(s==null)throw new IllegalStateException("観測未開始");end();s.diagnostic=true;JsonObject out=new JsonObject();JsonArray rows=new JsonArray();
        for(Entry e:s.entries){
            dev.acedia.mcsrpractice.seed.SeedDimension oldDimension=e.ctx.dimension;e.ctx.dimension=e.dimension;
            JsonObject row=new JsonObject();row.addProperty("structure",e.kind);row.add("location",e.hit.json());row.addProperty("result",e.result);
            JsonObject all=new JsonObject();String first=null;
            if(!e.snapshot.present)first="present";
            else if(!WorldInspector.placed(e.hit))first="placed";
            for(Map.Entry<String,JsonElement> pref:e.prefs.entrySet()){
                String k=pref.getKey();if(k.endsWith("_within")||k.equals("max_gold")||k.equals("min_probability")||k.equals("min_obsidian"))continue;
                List<String> sub=new ArrayList<>();if(pref.getValue().isJsonObject()&&Arrays.asList("housing","stable","bridge").contains(k))
                    for(Map.Entry<String,JsonElement> part:pref.getValue().getAsJsonObject().entrySet())sub.add(part.getKey());else sub.add("");
                for(String field:sub){
                    JsonObject only=new JsonObject();String key=field.isEmpty()?k:k+"."+field;
                    if(field.isEmpty())only.add(k,pref.getValue());else{JsonObject child=new JsonObject();child.add(field,pref.getValue().getAsJsonObject().get(field));only.add(k,child);}
                    for(String r:Arrays.asList("ravine_within","lava_within"))if(e.prefs.has(r))only.add(r,e.prefs.get(r));
                    if(k.equals("obsidian"))for(String r:Arrays.asList("max_gold","min_probability","min_obsidian"))if(e.prefs.has(r))only.add(r,e.prefs.get(r));
                    key("diagnostic:"+key);long t=System.nanoTime();int before=s.generated.size();JsonObject m=new JsonObject();boolean ok=true;
                    String type=GoalsCondition.detailType(e.kind);JsonObject legacy=GoalsCondition.legacyRule(e.kind,only);
                    if(type!=null&&(!e.kind.equals("ruined_portal")||Parameters.bool(only,"completable",false)))ok=((DetailCondition)ConditionRegistry.get(type)).check(legacy,e.ctx,e.hit,e.snapshot,m);
                    if(Parameters.bool(only,"obsidian",false))ok&=((DetailCondition)ConditionRegistry.get("bastion_obsidian")).check(GoalsCondition.obsidianRule(only),e.ctx,e.hit,e.snapshot,m);
                    ok&=ChestItems.meet(only,e.snapshot,e.kind.equals("village"),m);
                    ok&=GoalExtras.check(e.kind,only,e.ctx,e.hit,e.snapshot,m);
                    JsonObject v=new JsonObject();v.addProperty("pass",ok);v.addProperty("ns",System.nanoTime()-t);v.addProperty("new_carved_chunks",s.generated.size()-before);all.add(key,v);
                    if(first==null&&!ok)first=key;
                    end();
                }
            }
            row.addProperty("first_failed_key",first);row.add("all_keys",all);row.addProperty("dimension",e.dimension.id);rows.add(row);e.ctx.dimension=oldDimension;
        }
        out.add("conditions",s.conditions);out.add("candidates",rows);out.add("timing_ns",SeedFiles.JSON.toJsonTree(s.time));out.add("new_carved_chunks",SeedFiles.JSON.toJsonTree(s.chunks));out.addProperty("total_carved_chunks",s.generated.size());active=null;return out;
    }
    private VerificationProbe(){}
}
