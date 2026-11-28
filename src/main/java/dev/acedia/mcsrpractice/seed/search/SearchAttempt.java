package dev.acedia.mcsrpractice.seed.search;

import dev.acedia.mcsrpractice.Lang;import com.google.gson.*;
import dev.acedia.mcsrpractice.seed.*;
import java.util.*;
import java.util.function.LongSupplier;

/** One play request; clocks and rejection counts never survive a restart. */
public final class SearchAttempt {
 public static final long LIMIT=300_000_000_000L;
 private final LongSupplier clock;
 private final Map<String,Long> elapsed=new HashMap<>();
 private final Map<String,Map<String,Long>> counts=new HashMap<>();
 private long last;private String running;
 public SearchAttempt(){this(System::nanoTime);}
 public SearchAttempt(LongSupplier clock){this.clock=clock;last=clock.getAsLong();}
 private static String key(SeedDimension d){return d==null?"single":d.id;}
 public synchronized boolean tick(SeedDimension d,boolean active){
  long now=clock.getAsLong();if(running!=null)elapsed.merge(running,Math.max(0,now-last),Long::sum);
  last=now;running=active?key(d):null;return active&&elapsed.getOrDefault(key(d),0L)>=LIMIT;
 }
 public synchronized void record(SeedDimension d,JsonObject metrics){
  Map<String,Long> out=counts.computeIfAbsent(key(d),k->new TreeMap<>());
  if(metrics.has("_attempt_rejections")){for(JsonElement label:metrics.getAsJsonArray("_attempt_rejections"))out.merge(label.getAsString(),1L,Long::sum);}else collect(metrics,out);
 }
 private static void collect(JsonElement e,Map<String,Long> out){
  if(e.isJsonArray()){for(JsonElement v:e.getAsJsonArray())collect(v,out);return;}
  if(!e.isJsonObject())return;JsonObject j=e.getAsJsonObject();
  if(j.has("rejections")){for(JsonElement v:j.getAsJsonArray("rejections"))out.merge(v.getAsString(),1L,Long::sum);return;}
  for(Map.Entry<String,JsonElement> v:j.entrySet())if(!v.getKey().contains(".not"))collect(v.getValue(),out);
 }
 public synchronized String message(SeedDimension d){
  String text=Lang.t(d==null?"§c条件に適合するシードが見つかりませんでした。":d==SeedDimension.OVERWORLD?"§c条件に適合するオーバーワールドのシードが見つかりませんでした。"
   :d==SeedDimension.NETHER?"§c条件に適合するネザーのシードが見つかりませんでした。":"§c条件に適合するエンドのシードが見つかりませんでした。");String cause=null;long max=0;
  for(Map.Entry<String,Long> e:counts.getOrDefault(key(d),Collections.emptyMap()).entrySet())if(e.getValue()>max){cause=e.getKey();max=e.getValue();}
  return cause==null?text:text+Lang.t("(推定原因:%s)",cause);
 }
}
