package dev.acedia.mcsrpractice.seed.filter;

import dev.acedia.mcsrpractice.Lang;
import com.google.gson.*;

import dev.acedia.mcsrpractice.seed.*;
import dev.acedia.mcsrpractice.seed.verify.GenerationEvidence;

import net.minecraft.util.math.*;
import net.minecraft.world.Heightmap;

import java.util.*;

/** 湖/海底渓谷の出どころを生成フックで確かめ、源の連結成分を数える。 */
public final class LavaSourceNearCondition implements SeedCondition {
    public String type() {
        return "lava_source_near";
    }

    public SeedDimension dimension() {
        return SeedDimension.OVERWORLD;
    }

    public String description() {
        return "近くの溶岩湖・海底渓谷の溶岩の源";
    }

    public void validate(JsonObject r) {
        Parameters.validateCommon(r);
        Parameters.choices(r, "kind", "lava_pool", "underwater_ravine");
        Parameters.choices(r, "kinds", "lava_pool", "underwater_ravine");
        if (Parameters.radius(r, 4) > 16) throw new IllegalArgumentException(Lang.t("溶岩湖を探す範囲は16チャンク以内にしてください。"));
    }

    public Decision evaluate(JsonObject r, EvaluationContext c, int phase, JsonObject m) {
        if (phase < 3 || c.world() == null) return Decision.DEFER;
        BlockPos origin = c.origin(r, "spawn");
        int radius = Parameters.radius(r, 4), ox = origin.getX() >> 4, oz = origin.getZ() >> 4;
        GenerationEvidence.enable(c.seed());
        for (int cx = ox - radius; cx <= ox + radius; cx++)
            for (int cz = oz - radius; cz <= oz + radius; cz++)
                if (Parameters.inRange(Parameters.distance(origin, cx, cz, r), r, 4))
                    c.world().getChunk(cx, cz);
        boolean complete = true;
        for (int cx = ox - radius; cx <= ox + radius; cx++)
            for (int cz = oz - radius; cz <= oz + radius; cz++)
                if (Parameters.inRange(Parameters.distance(origin, cx, cz, r), r, 4))
                    complete &= GenerationEvidence.covered(c.seed(), cx, cz);
        int best = 0;
        BlockPos match = null;
        String matchedKind = "";
        for (String kind : Parameters.strings(r, r.has("kinds") ? "kinds" : "kind", "lava_pool")) {
            Set<BlockPos> sources = GenerationEvidence.sources(c.seed(), kind);
            sources.removeIf(
                    p ->
                            !Parameters.inRange(
                                            Parameters.distance(
                                                    origin, p.getX() >> 4, p.getZ() >> 4, r),
                                            r,
                                            4)
                                    || c.world().getFluidState(p).getFluid()
                                            != net.minecraft.fluid.Fluids.LAVA
                                    || !c.world().getFluidState(p).isStill());
            while (!sources.isEmpty()) {
                BlockPos start = sources.iterator().next();
                sources.remove(start);
                ArrayDeque<BlockPos> queue = new ArrayDeque<>();
                queue.add(start);
                int count = 0;
                boolean visible = false;
                while (!queue.isEmpty()) {
                    BlockPos p = queue.remove();
                    count++;
                    if (kind.equals("lava_pool"))
                        visible |=
                                c.world().getTopY(Heightmap.Type.WORLD_SURFACE, p.getX(), p.getZ())
                                        <= p.getY() + 1;
                    else
                        visible |=
                                c.world().getTopY(Heightmap.Type.OCEAN_FLOOR, p.getX(), p.getZ())
                                        <= 11;
                    for (Direction d : Direction.values()) {
                        BlockPos n = p.offset(d);
                        if (sources.remove(n)) queue.add(n);
                    }
                }
                if ((visible || !Parameters.bool(r, "exposed_only", true)) && count > best) {
                    best = count;
                    match = start;
                    matchedKind = kind;
                }
            }
        }
        m.addProperty("largest_source_cluster", best);
        m.addProperty("kind", matchedKind);
        m.addProperty("generation_provenance", true);
        if (match != null) {
            m.addProperty("x", match.getX());
            m.addProperty("y", match.getY());
            m.addProperty("z", match.getZ());
        }
        return best >= Parameters.integer(r, "min_lava_sources", 10)
                ? Decision.PASS
                : complete ? Decision.FAIL : Decision.DEFER;
    }
}
