package dev.acedia.mcsrpractice.seed.filter;

import com.google.gson.*;

import dev.acedia.mcsrpractice.seed.*;

import net.minecraft.util.math.BlockPos;
import net.minecraft.util.registry.Registry;

/** 指定位置のバイオーム。スポーンは段階2で近似、段階3で実測する。 */
public final class SpawnBiomeCondition implements SeedCondition {
    public String type() {
        return "spawn_biome";
    }

    public SeedDimension dimension() {
        return SeedDimension.OVERWORLD;
    }

    public String description() {
        return "spawnのバイオーム";
    }

    public Decision evaluate(JsonObject r, EvaluationContext c, int phase, JsonObject m) {
        if (phase == 1) return Decision.DEFER;
        BlockPos p = c.origin(r, "spawn");
        String id = Registry.BIOME.getId(c.biome(p)).toString();
        m.addProperty("biome", id);
        m.addProperty("x", p.getX());
        m.addProperty("z", p.getZ());
        m.addProperty("approximate_spawn", c.server == null);
        for (String wanted : Parameters.strings(r, r.has("biomes") ? "biomes" : "biome"))
            if (id.equals(wanted.contains(":") ? wanted : "minecraft:" + wanted))
                return Decision.PASS;
        return Decision.FAIL;
    }
}
