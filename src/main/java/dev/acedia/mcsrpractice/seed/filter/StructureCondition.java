package dev.acedia.mcsrpractice.seed.filter;

import com.google.gson.*;

import dev.acedia.mcsrpractice.seed.*;

import java.util.*;

/** 構造物の開始チャンクによる距離判定。 */
public abstract class StructureCondition implements SeedCondition {
    private final String type, kind;
    private final SeedDimension dimension;

    protected StructureCondition(String t, String k, SeedDimension d) {
        type = t;
        kind = k;
        dimension = d;
    }

    public String type() {
        return type;
    }

    public SeedDimension dimension() {
        return dimension;
    }

    public String description() {
        return kind + "の開始チャンクまでの距離";
    }

    public Decision evaluate(JsonObject r, EvaluationContext c, int phase, JsonObject m) {
        if (!c.knownOrigin(r, dimension == SeedDimension.OVERWORLD ? "spawn" : "origin", phase))
            return Decision.DEFER;
        JsonObject query = SeedFiles.copy(r);
        query.remove("min_chunks");
        query.remove("min_blocks");
        List<VanillaStructures.Hit> hits =
                VanillaStructures.find(
                        c, query, kind, phase, dimension == SeedDimension.OVERWORLD ? 5 : 16);
        if (hits.isEmpty()) return Decision.FAIL;
        VanillaStructures.Hit h = hits.get(0);
        m.add("nearest", h.json());
        if (phase == 1) return Decision.DEFER;
        if (!Parameters.inRange(h.distance, r, dimension == SeedDimension.OVERWORLD ? 5 : 16))
            return Decision.FAIL;
        if (r.has("kinds") || r.has("kind")) {
            if (phase == 1) return Decision.DEFER;
            if (!Parameters.strings(r, r.has("kinds") ? "kinds" : "kind").contains(h.variant))
                return Decision.FAIL;
        }
        return Decision.PASS;
    }
}
