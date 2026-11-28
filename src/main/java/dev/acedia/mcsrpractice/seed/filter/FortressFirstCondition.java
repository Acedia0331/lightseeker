package dev.acedia.mcsrpractice.seed.filter;

import com.google.gson.*;

import dev.acedia.mcsrpractice.seed.*;
import dev.acedia.mcsrpractice.seed.SeedFiles;

import java.util.*;

/** 同じ起点で、要塞と廃要塞の最短距離を比較する。 */
public final class FortressFirstCondition implements SeedCondition {
    public String type() {
        return "fortress_first";
    }

    public SeedDimension dimension() {
        return SeedDimension.NETHER;
    }

    public String description() {
        return "廃要塞よりネザー要塞が近い";
    }

    public Decision evaluate(JsonObject r, EvaluationContext c, int phase, JsonObject m) {
        if (phase == 1) return Decision.DEFER;
        if (!c.knownOrigin(r, "entry", phase)) return Decision.DEFER;
        JsonObject query = SeedFiles.copy(r);
        if (!query.has("from")) query.addProperty("from", "entry");
        query.remove("min_chunks");
        query.remove("min_blocks");
        List<VanillaStructures.Hit> f = VanillaStructures.find(c, query, "fortress", phase, 32),
                b = VanillaStructures.find(c, query, "bastion", phase, 32);
        if (f.isEmpty()) return Decision.FAIL;
        m.add("fortress", f.get(0).json());
        if (b.isEmpty()) {
            m.addProperty("bastion_outside_search", true);
            return Parameters.bool(r, "allow_no_bastion", false) ? Decision.PASS : Decision.FAIL;
        }
        m.add("bastion", b.get(0).json());
        double delta = b.get(0).distance - f.get(0).distance;
        m.addProperty("margin", delta);
        double margin =
                Parameters.integer(r, "margin_chunks", 0)
                        * ("euclid_blocks".equals(Parameters.text(r, "metric", "")) ? 16 : 1);
        return delta > 0 && delta >= margin ? Decision.PASS : Decision.FAIL;
    }
}
