package dev.acedia.mcsrpractice.seed.filter;

import dev.acedia.mcsrpractice.Lang;
import com.google.gson.*;

import dev.acedia.mcsrpractice.seed.*;
import dev.acedia.mcsrpractice.seed.world.SeedOnlyWorld;

import net.minecraft.world.gen.feature.EndSpikeFeature;

import java.util.*;

/** 柱の一覧はEndSpikeFeature.getSpikesを直接呼ぶ。番号はバニラの角度順0〜9。 */
public final class EndSpikesCondition implements SeedCondition {
    public String type() {
        return "end_spikes";
    }

    public SeedDimension dimension() {
        return SeedDimension.END;
    }

    public String description() {
        return "エンドの柱の高さ・檻";
    }

    public Decision evaluate(JsonObject r, EvaluationContext c, int phase, JsonObject m) {
        List<EndSpikeFeature.Spike> s = EndSpikeFeature.getSpikes(new SeedOnlyWorld(c.seed()));
        JsonArray a = new JsonArray();
        int cages = 0;
        for (EndSpikeFeature.Spike p : s) {
            JsonObject j = new JsonObject();
            j.addProperty("x", p.getCenterX());
            j.addProperty("z", p.getCenterZ());
            j.addProperty("height", p.getHeight());
            j.addProperty("guarded", p.isGuarded());
            a.add(j);
            if (p.isGuarded()) cages++;
        }
        m.add("spikes", a);
        m.addProperty("guarded_count", cages);
        if (cages > Parameters.integer(r, "max_guarded", 10)
                || cages < Parameters.integer(r, "min_guarded", 0)) return Decision.FAIL;
        if (r.has("spikes"))
            for (JsonElement e : r.getAsJsonArray("spikes")) {
                JsonObject j = e.getAsJsonObject();
                int i = Parameters.integer(j, "index", -1);
                if (i < 0 || i >= 10) throw new IllegalArgumentException(Lang.t("柱の番号は0〜9を指定してください。"));
                EndSpikeFeature.Spike p = s.get(i);
                if (p.getHeight() > Parameters.integer(j, "max_height", 255)
                        || p.getHeight() < Parameters.integer(j, "min_height", 0)
                        || (j.has("guarded") && p.isGuarded() != j.get("guarded").getAsBoolean()))
                    return Decision.FAIL;
            }
        int n = Parameters.integer(r, "near_spawn_count", 0);
        if (n > 0) {
            List<EndSpikeFeature.Spike> near = new ArrayList<>(s);
            near.sort(
                    Comparator.comparingDouble(
                            p -> Math.hypot(p.getCenterX() - 100, p.getCenterZ())));
            for (int i = 0; i < Math.min(n, 10); i++)
                if (near.get(i).getHeight() > Parameters.integer(r, "near_spawn_max_height", 255))
                    return Decision.FAIL;
        }
        return Decision.PASS;
    }
}
