package dev.acedia.mcsrpractice.seed.filter;

import com.google.gson.*;

import dev.acedia.mcsrpractice.seed.*;
import dev.acedia.mcsrpractice.seed.verify.*;

import java.util.*;

/** 中身の条件は段階1・2では配置だけを調べ、実ワールドで中身を確定する。 */
public abstract class DetailCondition implements SeedCondition {
    private final String type, kind;
    private final SeedDimension dim;

    protected DetailCondition(String t, String k, SeedDimension d) {
        type = t;
        kind = k;
        dim = d;
    }

    public String type() {
        return type;
    }

    public SeedDimension dimension() {
        return dim;
    }

    public String description() {
        return kind + "の部品・ブロック・チェストの中身";
    }

    public Decision evaluate(JsonObject r, EvaluationContext c, int phase, JsonObject m) {
        if (!c.knownOrigin(r, dim == SeedDimension.OVERWORLD ? "spawn" : "origin", phase))
            return Decision.DEFER;
        List<VanillaStructures.Hit> hits =
                VanillaStructures.find(c, r, kind, phase, dim == SeedDimension.OVERWORLD ? 5 : 16);
        if (hits.isEmpty()) return Decision.FAIL;
        if (phase < 3 || c.world() == null) return Decision.DEFER;
        for (VanillaStructures.Hit h : hits) {
            WorldInspector.Snapshot s = c.snapshot(h);
            if (!s.present || !WorldInspector.placed(h)) continue; // 置かれない廃ポータルは無いものとする
            JsonObject measurement = s.json();
            measurement.add("location", h.json());
            if (check(r, c, h, s, measurement)) {
                if (kind.equals("ruined_portal")) c.selectPortal(h, s);
                m.add("match", measurement);
                return Decision.PASS;
            }
        }
        return Decision.FAIL;
    }

    protected abstract boolean check(
            JsonObject r,
            EvaluationContext c,
            VanillaStructures.Hit hit,
            WorldInspector.Snapshot s,
            JsonObject m);
}
