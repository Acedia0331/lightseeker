package dev.acedia.mcsrpractice.seed;

import com.google.gson.*;
import java.util.*;

/** Mode-owned generation assistance and one-time selection of UI multi-choice values. */
public final class SeedPlayOptions {
    private SeedPlayOptions() { }
    private static String type(JsonObject o) { return o.has("type") ? o.get("type").getAsString() : ""; }
    private static JsonObject object(JsonObject o, String key) {
        if (!o.has(key)) o.add(key, new JsonObject());
        return o.getAsJsonObject(key);
    }
    private static void clearAssist(JsonElement e) {
        if (e == null) return;
        if (e.isJsonArray()) for (JsonElement v : e.getAsJsonArray()) clearAssist(v);
        if (e.isJsonObject()) {
            JsonObject o = e.getAsJsonObject();
            for (String k : dev.acedia.mcsrpractice.seed.assist.GenerationAssist.ASSIST_KEYS) o.remove(k);
            for (Map.Entry<String,JsonElement> v : o.entrySet()) clearAssist(v.getValue());
        }
    }
    private static void enableAssist(JsonElement e) {
        if (e == null) return;
        if (e.isJsonArray()) { for (JsonElement v : e.getAsJsonArray()) enableAssist(v); return; }
        if (!e.isJsonObject()) return;
        JsonObject o = e.getAsJsonObject(); String t = type(o);
        if (t.equals("goals_overworld") || t.equals("goals_nether")) {
            for (JsonElement ge : o.getAsJsonArray("goals")) {
                JsonObject g = ge.getAsJsonObject();
                for (JsonElement kind : g.getAsJsonArray("structures")) {
                    String k = kind.getAsString();
                    if (k.equals("buried_treasure") || k.equals("shipwreck")) object(object(g,"prefs"),k).addProperty("ravine_assist",true);
                    if (k.equals("bastion")) object(object(g,"prefs"),k).addProperty("fix_ramparts",true);
                    // チェストの中身・溶岩湖・埋もれた宝の周りの構造物も、条件に合わせて変える
                    if (Arrays.asList("village","buried_treasure","shipwreck","desert_pyramid","ruined_portal").contains(k))
                        object(object(g,"prefs"),k).addProperty("loot_assist",true);
                    if (k.equals("village") || k.equals("desert_pyramid")) object(object(g,"prefs"),k).addProperty("lava_assist",true);
                    if (k.equals("buried_treasure")) object(object(g,"prefs"),k).addProperty("clear_assist",true);
                }
            }
        } else if (t.equals("buried_treasure_detail") || t.equals("shipwreck_detail")) o.addProperty("ravine_assist",true);
        else if (t.equals("bastion_detail")) o.addProperty("fix_ramparts",true);
        for (Map.Entry<String,JsonElement> v : o.entrySet())
            if (v.getValue().isJsonObject() || v.getValue().isJsonArray()) enableAssist(v.getValue());
    }
    /** Called on UI normalization and on a copy at play start; no inactive structure is enabled. */
    public static void applyMode(JsonObject json) {
        clearAssist(json);
        if (json.has("mode") && json.get("mode").getAsString().equals("split")) enableAssist(json);
    }
    private static boolean multi(JsonObject o, String key, Random random) {
        if (!o.has(key) || !o.get(key).isJsonArray() || o.getAsJsonArray(key).size() <= 1) return false;
        if (random != null) {
            JsonArray a = o.getAsJsonArray(key), one = new JsonArray();
            one.add(a.get(random.nextInt(a.size()))); o.add(key,one);
        }
        return true;
    }
    /** Only value-selection arrays are choices; logical all/any and item lists are not choices. */
    private static boolean choices(JsonElement e, Random random) {
        if (e == null || !e.isJsonObject()) return false;
        JsonObject o = e.getAsJsonObject(); String t = type(o); boolean found = false;
        if (o.has("all")) for (JsonElement child : o.getAsJsonArray("all")) found |= choices(child,random);
        if (t.equals("goals_overworld") || t.equals("goals_nether")) {
            for (JsonElement ge : o.getAsJsonArray("goals")) {
                JsonObject g = ge.getAsJsonObject();
                if (!g.has("prefs")) continue;
                JsonObject prefs = g.getAsJsonObject("prefs");
                for (String kind : Arrays.asList("village","bastion"))
                    if (prefs.has(kind)) found |= multi(prefs.getAsJsonObject(kind),"kinds",random);
                // 構造物のバイオーム: 複数選んだら 1 つをランダムで
                for (String kind : Arrays.asList("bastion","fortress"))
                    if (prefs.has(kind)) found |= multi(prefs.getAsJsonObject(kind),"biomes",random);
            }
        }
        if (t.equals("village_detail") || t.equals("bastion_detail")) found |= multi(o,"kinds",random);
        if (t.equals("nether_biome_at")) found |= multi(o,"biomes",random);
        if (t.equals("end_spawn_buried")) found |= multi(o,"tops",random);
        if (t.equals("end_dragon")) found |= multi(o,"zero_heights",random);
        return found;
    }
    public static boolean hasChoices(FilterSet source) {
        if (source == null) return false;
        if (OverworldStructureChoice.count(source) > 1) return true;
        for (SeedDimension d : SeedDimension.values()) if (choices(source.json.get(d.id),null)) return true;
        return false;
    }
    public static FilterSet prepare(FilterSet source, Random random) {
        JsonObject json = SeedFiles.copy(source.json); applyMode(json);
        FilterSet mode = json.equals(source.json) ? source : new FilterSet(source.id,json);
        FilterSet selected = OverworldStructureChoice.choose(mode,random);
        json = SeedFiles.copy(selected.json);
        boolean changed = false;
        for (SeedDimension d : SeedDimension.values()) changed |= choices(json.get(d.id),random);
        return changed ? new FilterSet(source.id,json) : selected;
    }
}
