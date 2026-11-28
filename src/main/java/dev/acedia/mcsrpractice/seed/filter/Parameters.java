package dev.acedia.mcsrpractice.seed.filter;

import dev.acedia.mcsrpractice.Lang;
import com.google.gson.*;

import net.minecraft.util.math.BlockPos;

import java.util.*;

/** 境界・負の座標・単位をすべての条件で共用する。 */
public final class Parameters {
    public static int integer(JsonObject j, String k, int def) {
        if (!j.has(k)) return def;
        try {
            java.math.BigDecimal n = new java.math.BigDecimal(j.get(k).getAsString());
            return n.intValueExact();
        } catch (Exception e) {
            throw new IllegalArgumentException(Lang.t("%sは整数を指定してください。", k), e);
        }
    }

    public static double number(JsonObject j, String k, double def) {
        double n = j.has(k) ? j.get(k).getAsDouble() : def;
        if (!Double.isFinite(n)) throw new IllegalArgumentException(Lang.t("%sには有限の数値を指定してください。", k));
        return n;
    }

    public static boolean bool(JsonObject j, String k, boolean def) {
        return j.has(k) ? j.get(k).getAsBoolean() : def;
    }

    public static String text(JsonObject j, String k, String def) {
        return j.has(k) ? j.get(k).getAsString() : def;
    }

    public static List<String> strings(JsonObject j, String k, String... def) {
        List<String> a = new ArrayList<>();
        if (!j.has(k)) {
            a.addAll(Arrays.asList(def));
            return a;
        }
        JsonElement v = j.get(k);
        if (v.isJsonArray()) for (JsonElement e : v.getAsJsonArray()) a.add(e.getAsString());
        else a.add(v.getAsString());
        if (a.isEmpty()) throw new IllegalArgumentException(Lang.t("%sには1つ以上指定してください。", k));
        return a;
    }

    public static void choices(JsonObject j, String k, String... allowed) {
        if (j.has(k))
            for (String s : strings(j, k))
                if (!Arrays.asList(allowed).contains(s))
                    throw new IllegalArgumentException(Lang.t("%sに対応していない値です: %s", k, s));
    }

    public static void validateCommon(JsonObject j) {
        for (String k :
                Arrays.asList(
                        "within_chunks",
                        "min_chunks",
                        "within_blocks",
                        "min_blocks",
                        "min_iron",
                        "min_tnt",
                        "min_beds",
                        "min_obsidian",
                        "max_gold",
                        "min_lava_sources",
                        "margin_chunks"))
            if (j.has(k) && integer(j, k, 0) < 0) throw new IllegalArgumentException(Lang.t("%s は0以上です", k));
        if (integer(j, "within_chunks", 16) > 128)
            throw new IllegalArgumentException(Lang.t("within_chunksは128以下を指定してください。"));
        if (number(j, "within_blocks", 0) > 2048 || number(j, "within_blocks", 0) < 0)
            throw new IllegalArgumentException(Lang.t("within_blocksは0〜2048を指定してください。"));
        for (Map.Entry<String, JsonElement> e : j.entrySet())
            if ((e.getKey().startsWith("min_") || e.getKey().startsWith("max_"))
                    && !e.getKey().equals("min_items")
                    && !e.getKey().equals("min_probability"))
                if (number(j, e.getKey(), 0) < 0)
                    throw new IllegalArgumentException(Lang.t("%s は0以上です", e.getKey()));
        choices(j, "metric", "chebyshev_chunks", "euclid_blocks");
        if (j.has("from")) {
            JsonElement f = j.get("from");
            if (f.isJsonObject()) {
                integer(f.getAsJsonObject(), "x", 0);
                integer(f.getAsJsonObject(), "z", 0);
            } else if (!Arrays.asList("origin", "spawn", "entry", "spawn_nether").contains(f.getAsString()))
                throw new IllegalArgumentException(Lang.t("fromに対応していない値です。"));
        }
        if (j.has("min_items"))
            for (Map.Entry<String, JsonElement> e : j.getAsJsonObject("min_items").entrySet())
                if (integer(j.getAsJsonObject("min_items"), e.getKey(), 0) < 0)
                    throw new IllegalArgumentException(Lang.t("min_itemsは0以上を指定してください。"));
    }

    public static double distance(BlockPos origin, int cx, int cz, JsonObject rule) {
        if ("euclid_blocks".equals(text(rule, "metric", "chebyshev_chunks")))
            return Math.hypot(
                    (double) cx * 16 + 8 - origin.getX(), (double) cz * 16 + 8 - origin.getZ());
        return Math.max(
                Math.abs((long) cx - Math.floorDiv(origin.getX(), 16)),
                Math.abs((long) cz - Math.floorDiv(origin.getZ(), 16)));
    }

    public static boolean inRange(double distance, JsonObject j, int def) {
        boolean blocks = "euclid_blocks".equals(text(j, "metric", "chebyshev_chunks"));
        double max =
                blocks
                        ? number(j, "within_blocks", integer(j, "within_chunks", def) * 16.0)
                        : integer(j, "within_chunks", def);
        double min =
                blocks
                        ? number(j, "min_blocks", integer(j, "min_chunks", 0) * 16.0)
                        : integer(j, "min_chunks", 0);
        return distance >= min && distance <= max;
    }

    public static int radius(JsonObject j, int def) {
        return "euclid_blocks".equals(text(j, "metric", "chebyshev_chunks"))
                ? (int)
                                Math.ceil(
                                        number(
                                                        j,
                                                        "within_blocks",
                                                        integer(j, "within_chunks", def) * 16.0)
                                                / 16)
                        + 1
                : integer(j, "within_chunks", def);
    }

    private Parameters() {}
}
