package dev.acedia.mcsrpractice.seed.filter;

import dev.acedia.mcsrpractice.Lang;
import com.google.gson.*;

import dev.acedia.mcsrpractice.seed.verify.WorldInspector;

/**
 * こだわり「チェストに入っているもの」。どの構造物でも同じ形で使う。
 *
 * <pre>
 * "chest_items": [
 *   {"item": "minecraft:obsidian", "min": 5},
 *   {"item": "minecraft:golden_sword", "min": 1, "enchantment": "minecraft:looting", "min_level": 1}
 * ]
 * </pre>
 *
 * 個数は、その構造物のチェスト全部の合計。エンチャントを決めたときは、そのエンチャント(レベル以上)が付いたものだけを数える。
 * 村は鍛冶屋(武器・道具・防具)のチェストだけを数える。
 */
public final class ChestItems {
    public static void validate(JsonObject prefs) {
        if (!prefs.has("chest_items")) return;
        JsonArray a = prefs.getAsJsonArray("chest_items");
        if (a.size() > 16) throw new IllegalArgumentException(Lang.t("チェストに入っているものは16個まで指定できます。"));
        for (JsonElement e : a) {
            JsonObject j = e.getAsJsonObject();
            for (java.util.Map.Entry<String, JsonElement> k0 : j.entrySet())
                if (!java.util.Arrays.asList("item", "min", "enchantment", "min_level").contains(k0.getKey()))
                    throw new IllegalArgumentException(Lang.t("チェスト内の条件に対応していない項目です: %s", k0.getKey()));
            if (!j.has("item")) throw new IllegalArgumentException(Lang.t("チェスト内の条件にはitemが必要です。"));
            if (Parameters.integer(j, "min", 1) < 1 || Parameters.integer(j, "min_level", 1) < 1)
                throw new IllegalArgumentException(Lang.t("チェスト内の個数とレベルは1以上を指定してください。"));
        }
    }

    public static boolean meet(
            JsonObject prefs, WorldInspector.Snapshot s, boolean smithOnly, JsonObject measured) {
        if (!prefs.has("chest_items")) return true;
        JsonArray counted = new JsonArray();
        boolean ok = true;
        for (JsonElement e : prefs.getAsJsonArray("chest_items")) {
            JsonObject j = e.getAsJsonObject();
            String item = id(j.get("item").getAsString());
            String enchantment = j.has("enchantment") ? id(j.get("enchantment").getAsString()) : null;
            int minLevel = Parameters.integer(j, "min_level", 1);
            int n = 0;
            for (WorldInspector.Stack st : s.stacks) {
                if (smithOnly && !st.smith) continue;
                if (!st.id.equals(item)) continue;
                if (enchantment != null && st.enchantments.getOrDefault(enchantment, 0) < minLevel)
                    continue;
                n += st.count;
            }
            JsonObject c = new JsonObject();
            c.addProperty("item", item);
            if (enchantment != null) c.addProperty("enchantment", enchantment);
            c.addProperty("count", n);
            counted.add(c);
            ok &= n >= Parameters.integer(j, "min", 1);
        }
        measured.add("chest_items", counted);
        return ok;
    }

    private static String id(String s) {
        return s.contains(":") ? s : "minecraft:" + s;
    }

    private ChestItems() {}
}
