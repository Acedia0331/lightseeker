package dev.acedia.mcsrpractice.seed.filter;

import com.google.gson.*;

import dev.acedia.mcsrpractice.seed.*;

import net.minecraft.util.math.BlockPos;
import net.minecraft.util.registry.Registry;

/** 段階3で、仮定した入口からの初回ポータル到着先を調べる。 */
public final class NetherBiomeCondition implements SeedCondition {
    public String type() {
        return "nether_biome_at";
    }

    public SeedDimension dimension() {
        return SeedDimension.NETHER;
    }

    public String description() {
        return "entryのバイオーム";
    }

    public Decision evaluate(JsonObject r, EvaluationContext c, int phase, JsonObject m) {
        BlockPos p;
        if (r.has("from") && r.get("from").isJsonObject()) {
            // Explicit coordinate rules remain coordinate constraints, not entry proxies.
            if (phase == 1) return Decision.DEFER;
            p = c.origin(r, "entry");
        } else {
            if (phase < 3 || c.server == null) return Decision.DEFER;
            dev.acedia.mcsrpractice.seed.verify.NetherArrival.Result arrival =
                    dev.acedia.mcsrpractice.seed.verify.NetherArrival.evaluate(c);
            m.add("portal_arrival", arrival.measured);
            if (arrival.pos == null) return Decision.DEFER;
            BlockPos reference = c.origin(r, "entry");
            m.addProperty("reference_x", reference.getX());
            m.addProperty("reference_y", reference.getY());
            m.addProperty("reference_z", reference.getZ());
            m.addProperty("reference_biome", Registry.BIOME.getId(c.biome(reference)).toString());
            p = new BlockPos(arrival.pos);
        }
        String id = Registry.BIOME.getId(c.biome(p)).toString();
        m.addProperty("biome", id);
        m.addProperty("x", p.getX());
        m.addProperty("z", p.getZ());
        m.addProperty("approximate_spawn", false);
        for (String wanted : Parameters.strings(r, r.has("biomes") ? "biomes" : "biome"))
            if (id.equals(wanted.contains(":") ? wanted : "minecraft:" + wanted))
                return Decision.PASS;
        return Decision.FAIL;
    }
}
