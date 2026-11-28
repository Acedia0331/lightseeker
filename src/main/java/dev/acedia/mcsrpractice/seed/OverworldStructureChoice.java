package dev.acedia.mcsrpractice.seed;

import com.google.gson.*;
import java.util.*;

/** Fix one enabled overworld structure for an entire play/search attempt. */
public final class OverworldStructureChoice {
    private static final Set<String> TYPES = new HashSet<>(Arrays.asList(
            "village", "buried_treasure", "shipwreck", "desert_pyramid", "ruined_portal"));
    private OverworldStructureChoice() { }

    /** Advanced any/not trees and repeated or multi-structure goals retain their explicit semantics. */
    private static JsonObject rule(JsonObject json) {
        if (!json.has("overworld")) return null;
        JsonObject root = json.getAsJsonObject("overworld");
        JsonObject found = null;
        if (root.has("type")) {
            if ("goals_overworld".equals(root.get("type").getAsString())) found = root;
        } else if (root.has("all")) {
            for (JsonElement e : root.getAsJsonArray("all")) {
                JsonObject child = e.getAsJsonObject();
                if (!child.has("type")) return null;
                if ("goals_overworld".equals(child.get("type").getAsString())) {
                    if (found != null) return null;
                    found = child;
                }
            }
        }
        if (found == null) return null;
        Set<String> seen = new HashSet<>();
        for (JsonElement e : found.getAsJsonArray("goals")) {
            JsonArray kinds = e.getAsJsonObject().getAsJsonArray("structures");
            if (kinds.size() != 1) return null;
            String kind = kinds.get(0).getAsString();
            if (!TYPES.contains(kind) || !seen.add(kind)) return null;
        }
        return found;
    }

    public static int count(FilterSet source) {
        if (source == null) return 0;
        JsonObject goals = rule(source.json);
        return goals == null ? 0 : goals.getAsJsonArray("goals").size();
    }

    public static FilterSet choose(FilterSet source, Random random) {
        int count = count(source);
        if (count <= 1) return source;
        int selected = random.nextInt(count);
        JsonObject copy = SeedFiles.copy(source.json);
        JsonObject rule = rule(copy);
        JsonElement goal = rule.getAsJsonArray("goals").get(selected);
        JsonArray only = new JsonArray();
        only.add(goal);
        rule.add("goals", only);
        // A concrete filter isolates its pool, cursor, verifier and world record from other choices.
        return new FilterSet(source.id, copy);
    }
}
