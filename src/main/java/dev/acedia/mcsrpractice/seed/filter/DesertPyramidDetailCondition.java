package dev.acedia.mcsrpractice.seed.filter;

import com.google.gson.JsonObject;

import dev.acedia.mcsrpractice.seed.*;
import dev.acedia.mcsrpractice.seed.verify.WorldInspector;

/** desert_pyramidのチェスト全体の品物を数える。 */
public final class DesertPyramidDetailCondition extends DetailCondition {
    public DesertPyramidDetailCondition() {
        super("desert_pyramid_detail", "desert_pyramid", SeedDimension.OVERWORLD);
    }

    protected boolean check(
            JsonObject r,
            EvaluationContext c,
            VanillaStructures.Hit h,
            WorldInspector.Snapshot s,
            JsonObject m) {
        return WorldInspector.itemsMeet(r, s.items);
    }
}
