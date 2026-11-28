package dev.acedia.mcsrpractice.seed.filter;

import com.google.gson.*;

import dev.acedia.mcsrpractice.seed.*;

import java.util.*;

/** OWへの入り方のいずれかを満たす。 */
public final class OverworldEntryCondition implements SeedCondition {
    public String type() {
        return "ow_entry";
    }

    public SeedDimension dimension() {
        return SeedDimension.OVERWORLD;
    }

    public String description() {
        return "村・宝・沈没船・ピラミッドの距離";
    }

    public void validate(JsonObject r) {
        Parameters.validateCommon(r);
        Parameters.choices(r, "kinds", "village", "buried_treasure", "shipwreck", "desert_pyramid");
        Parameters.choices(r, "kind", "village", "buried_treasure", "shipwreck", "desert_pyramid");
    }

    public Decision evaluate(JsonObject r, EvaluationContext c, int phase, JsonObject m) {
        if (!c.knownOrigin(r, "spawn", phase)) return Decision.DEFER;
        for (String kind :
                Parameters.strings(
                        r,
                        r.has("kinds") ? "kinds" : "kind",
                        "village",
                        "buried_treasure",
                        "shipwreck",
                        "desert_pyramid")) {
            List<VanillaStructures.Hit> h = VanillaStructures.find(c, r, kind, phase, 5);
            if (!h.isEmpty()) {
                m.addProperty("entry_kind", kind);
                m.add("nearest", h.get(0).json());
                return phase == 1 ? Decision.DEFER : Decision.PASS;
            }
        }
        return Decision.FAIL;
    }
}
