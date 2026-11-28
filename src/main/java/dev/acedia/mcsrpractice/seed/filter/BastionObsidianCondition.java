package dev.acedia.mcsrpractice.seed.filter;

import dev.acedia.mcsrpractice.Lang;
import com.google.gson.*;

import dev.acedia.mcsrpractice.seed.*;
import dev.acedia.mcsrpractice.seed.verify.*;

/** チェストの確定黒曜石と交易確率。金塊の端数は全チェストを合算してから切り捨てる。 */
public final class BastionObsidianCondition extends DetailCondition {
    public BastionObsidianCondition() {
        super("bastion_obsidian", "bastion", SeedDimension.NETHER);
    }

    protected boolean check(
            JsonObject r,
            EvaluationContext c,
            VanillaStructures.Hit h,
            WorldInspector.Snapshot s,
            JsonObject m) {
        int gold =
                s.item("minecraft:gold_ingot")
                        + s.item("minecraft:gold_nugget") / 9
                        + (s.goldBlocks + s.item("minecraft:gold_block")) * 9;
        gold = Math.min(gold, Parameters.integer(r, "max_gold", gold));
        int need = Parameters.integer(r, "min_obsidian", 20) - s.item("minecraft:obsidian");
        double p = BarterProbability.atLeast(BarterProbability.distribution(c.server), gold, need);
        m.addProperty("barter_gold", gold);
        m.addProperty("probability", p);
        return p >= Parameters.number(r, "min_probability", 0.8);
    }

    public void validate(JsonObject r) {
        Parameters.validateCommon(r);
        double p = Parameters.number(r, "min_probability", 0.8);
        if (p < 0 || p > 1) throw new IllegalArgumentException(Lang.t("min_probabilityは0〜1を指定してください。"));
    }
}
