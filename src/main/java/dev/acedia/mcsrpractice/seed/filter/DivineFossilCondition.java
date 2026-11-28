package dev.acedia.mcsrpractice.seed.filter;

import com.google.gson.*;

import dev.acedia.mcsrpractice.seed.*;

import net.minecraft.util.math.*;

import java.util.*;

/** (0,0)チャンクのネザー化石。地形の空洞判定は実生成まで保留する。 */
public final class DivineFossilCondition implements SeedCondition {
    public String type() {
        return "divine_fossil";
    }

    public SeedDimension dimension() {
        return SeedDimension.NETHER;
    }

    public String description() {
        return "ネザーの(0,0)チャンクに化石";
    }

    public Decision evaluate(JsonObject r, EvaluationContext c, int phase, JsonObject m) {
        JsonObject q = new JsonObject();
        q.addProperty("from", "origin");
        q.addProperty("within_chunks", 0);
        List<VanillaStructures.Hit> h = VanillaStructures.find(c, q, "divine_fossil", phase, 0);
        if (h.isEmpty()) return Decision.FAIL;
        if (phase < 3 || c.world() == null) return Decision.DEFER;
        net.minecraft.nbt.CompoundTag tag = h.get(0).start.getChildren().get(0).getTag();
        BlockPos p = new BlockPos(tag.getInt("TPX"), tag.getInt("TPY"), tag.getInt("TPZ"));
        m.addProperty("local_x", Math.floorMod(p.getX(), 16));
        return Math.floorMod(p.getX(), 16) >= Parameters.integer(r, "min_x", 0)
                        && Math.floorMod(p.getX(), 16) <= Parameters.integer(r, "max_x", 15)
                ? Decision.PASS
                : Decision.FAIL;
    }
}
