package dev.acedia.mcsrpractice.seed.filter;

import dev.acedia.mcsrpractice.Lang;import com.google.gson.*;
import java.util.*;
/** Labels share the condition rows' wording and values; never invent a cause. */
public final class FailureReason {
 public static boolean fail(JsonObject m,String key){m.addProperty("failed_key",key);return false;}
 public static void add(JsonObject m,String label){if(label==null)return;JsonArray a=m.has("rejections")?m.getAsJsonArray("rejections"):new JsonArray();a.add(new JsonPrimitive(label));m.add("rejections",a);}
 public static String structure(String kind){switch(kind){case "buried_treasure":return Lang.t("埋もれた宝");case "shipwreck":return Lang.t("沈没船");case "village":return Lang.t("村");case "desert_pyramid":return Lang.t("ピラミッド");case "ruined_portal":return Lang.t("廃ポータル");case "bastion":return Lang.t("廃要塞");case "fortress":return Lang.t("ネザー要塞");default:return null;}}
 public static String distance(String kind,JsonObject goal){String name=structure(kind);if(name==null)return null;int def=kind.equals("bastion")||kind.equals("fortress")?16:5;
  if("euclid_blocks".equals(Parameters.text(goal,"metric",""))){
   double max=Parameters.number(goal,"within_blocks",Parameters.integer(goal,"within_chunks",def)*16.0);
   return Lang.t("%s %sブロック以内",name,amount(max));}
  return Lang.t("%s %sチャンク以内",name,Parameters.integer(goal,"within_chunks",def));}
 /** 距離の上限を、指定した単位のまま出す(512.0 は 512) */
 private static String amount(double v){return v==Math.rint(v)&&Math.abs(v)<1e15?Long.toString((long)v):Double.toString(v);}
 public static String label(String key,JsonObject prefs){
  if(key==null)return null;
  // 埋もれた宝でいつも確かめる条件(こだわりには無い)
  if(key.equals("clear_area"))return Lang.t("近くに廃坑・海底遺跡・スポナー部屋・沈没船・廃ポータルがない");
  if(key.equals("tree"))return Lang.t("近くに木がある");
  if(key.equals("chest_open"))return Lang.t("チェストを開けられる");
  JsonObject p=prefs;String k=key;if(key.contains(".")){String[] bits=key.split("\\.");if(!prefs.has(bits[0]))return null;p=prefs.getAsJsonObject(bits[0]);k=bits[1];}
  if(!p.has(k))return null;String name;
  switch(k){
   case "min_obsidian_guaranteed":name=Lang.t("交易の最低保証 黒曜石");break;
   case "min_ravines":name=Lang.t("近くの海溝の数");break;case "min_lava_lakes":name=Lang.t("近くの溶岩湖の数");break;
   case "min_iron_total":name=Lang.t("手に入る鉄の数");break;case "min_food":name=Lang.t("手に入る食料");break;case "min_hay":name=Lang.t("俵の数");break;
   case "tree":return Lang.t("近くに木がある");case "looting_sword":return Lang.t("ドロップ増加の剣");case "double_triple":return Lang.t("ダブルトリプル");case "completable":return Lang.t("すぐに完成可能");
   case "min_triple":name=Lang.t("トリプルの数");break;case "min_good_gaps":name=Lang.t("good gap の数");break;
   case "bottom_left":case "bottom_right":return (k.equals("bottom_left")?Lang.t("ボトムレフト"):Lang.t("ボトムライト"))+" "+(p.get(k).getAsString().equals("good")?Lang.t("グッド"):Lang.t("バッド"));
   case "left":case "middle":case "right":{String v=p.get(k).getAsString();return (k.equals("left")?Lang.t("レフト"):k.equals("middle")?Lang.t("ミドル"):Lang.t("ライト"))+" "+(v.equals("triple")?Lang.t("トリプル"):v.equals("double")?Lang.t("ダブル"):v.equals("single")?Lang.t("シングル"):Lang.t("なし"));}
   default:name=null;for(String[] it:dev.acedia.mcsrpractice.seed.BarterRandom.ITEMS)if(it[0].equals(k))name=Lang.t("交易の最低保証 %s",Lang.t(it[2]));if(name==null)return null;
  }
  int n=p.get(k).getAsInt();boolean exact=k.equals("min_triple")&&n==3||k.equals("min_good_gaps")&&n==2;return Lang.t(exact?"%s %s個":"%s %s個以上",name,n);
 }
 /** 構造物のあるバイオーム。満たせない条件の行と同じ文言で出す */
 public static String biomeNames(JsonObject p){
  List<String> names=new ArrayList<>();for(String name:Parameters.strings(p,"biomes")){
   switch(name){case "nether_wastes":names.add(Lang.t("荒地"));break;case "soul_sand_valley":names.add(Lang.t("ソウルサンドの谷"));break;case "crimson_forest":names.add(Lang.t("真紅の森"));break;case "warped_forest":names.add(Lang.t("歪んだ森"));break;case "basalt_deltas":names.add(Lang.t("玄武岩デルタ"));break;default:return null;}
  }return Lang.t("バイオーム %s",String.join(" / ",names));
 }
 /** 沈没船の型に、鉄・食料のチェストがない。満たせない条件の行と同じ文言で出す */
 public static String shipwreckChests(JsonObject p,String template){
  return label(Parameters.integer(p,"min_iron_total",0)>0&&!VanillaStructures.shipwreckHasIronChest(template)?"min_iron_total":"min_food",p);
 }
 public static String typeNames(JsonObject p,String kind){
  String field=p.has("kinds")?"kinds":"kind";if(!p.has(field))return null;List<String> names=new ArrayList<>();
  for(String v:Parameters.strings(p,field)){switch(v){case "housing":names.add(Lang.t("ハウジング"));break;case "stable":names.add(Lang.t("ステーブル"));break;case "bridge":names.add(Lang.t("ブリッジ"));break;case "treasure":names.add(Lang.t("トレジャー"));break;case "plains":names.add(Lang.t("平原"));break;case "desert":names.add(Lang.t("砂漠"));break;case "savanna":names.add(Lang.t("サバンナ"));break;case "taiga":names.add(Lang.t("タイガ"));break;case "snowy":names.add(Lang.t("雪原"));break;default:return null;}}
  return Lang.t(kind.equals("village")?"村の種類 %s":"型 %s",String.join(" / ",names));
 }
 public static String condition(String type,JsonObject rule,JsonObject measured){
  if(type.equals("divine_fossil"))return "divine travel";
  if(type.equals("nether_biome_at")){
   List<String> names=new ArrayList<>();for(String name:Parameters.strings(rule,rule.has("biomes")?"biomes":"biome")){
    switch(name.replace("minecraft:","")){case "nether_wastes":names.add(Lang.t("荒地"));break;case "soul_sand_valley":names.add(Lang.t("ソウルサンドの谷"));break;case "crimson_forest":names.add(Lang.t("真紅の森"));break;case "warped_forest":names.add(Lang.t("歪んだ森"));break;case "basalt_deltas":names.add(Lang.t("玄武岩デルタ"));break;default:return null;}
   }return Lang.t("バイオーム %s",String.join(" / ",names));
  }
  if(type.equals("end_dragon")){
   if(rule.has("side")&&measured.has("side")&&!rule.get("side").equals(measured.get("side")))return Lang.t("ドラゴンの向き %s",Lang.t(rule.get("side").getAsString().equals("front")?"フロント":"バック"));
   if(rule.has("zero_heights")){List<String> names=new ArrayList<>();for(JsonElement e:rule.getAsJsonArray("zero_heights")){int h=e.getAsInt();names.add((h<=76?"s":h<=82?"c":h<=91?"m":"t")+h);}return Lang.t("zero cycle の塔の高さ %s",String.join(" / ",names));}
  }
  if(type.equals("end_spawn_buried")&&rule.has("tops")){List<String> names=new ArrayList<>();for(JsonElement e:rule.getAsJsonArray("tops")){int n=e.getAsInt();names.add(n==51?Lang.t("なし"):n==50?Lang.t("オーバーハング"):"o"+n);}return Lang.t("スポーンの地形 %s",String.join(" / ",names));}
  return null;
 }
 private FailureReason(){}
}
