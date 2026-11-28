package dev.acedia.mcsrpractice.seed.filter;

import com.google.gson.*;

import dev.acedia.mcsrpractice.seed.*;
import dev.acedia.mcsrpractice.seed.verify.WorldInspector;

/** 村の型と鍛冶職のチェストの鉄・ベッド。 */
public final class VillageDetailCondition extends DetailCondition {
    public VillageDetailCondition() {
        super("village_detail", "village", SeedDimension.OVERWORLD);
    }

    protected boolean check(
            JsonObject r,
            EvaluationContext c,
            VanillaStructures.Hit h,
            WorldInspector.Snapshot s,
            JsonObject m) {
        String b = net.minecraft.util.registry.Registry.BIOME.getId(h.biome).getPath();
        String kind =
                b.contains("snow")
                        ? "snowy"
                        : b.contains("desert")
                                ? "desert"
                                : b.contains("savanna")
                                        ? "savanna"
                                        : b.contains("taiga") ? "taiga" : "plains";
        m.addProperty("village_kind", kind);
        return (!r.has("kinds") && !r.has("kind")
                        || Parameters.strings(r, r.has("kinds") ? "kinds" : "kind").contains(kind))
                && s.beds >= Parameters.integer(r, "min_beds", 0)
                && WorldInspector.itemsMeet(r, s.smithItems);
    }

    public void validate(JsonObject r) {
        Parameters.validateCommon(r);
        Parameters.choices(r, "kind", "plains", "desert", "savanna", "taiga", "snowy");
        Parameters.choices(r, "kinds", "plains", "desert", "savanna", "taiga", "snowy");
    }
}
