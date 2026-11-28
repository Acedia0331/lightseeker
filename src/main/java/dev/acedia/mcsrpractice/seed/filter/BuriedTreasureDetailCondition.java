package dev.acedia.mcsrpractice.seed.filter;

import com.google.gson.JsonObject;

import dev.acedia.mcsrpractice.seed.*;
import dev.acedia.mcsrpractice.seed.verify.WorldInspector;

/** buried_treasureのチェスト全体の品物を数える。 */
public final class BuriedTreasureDetailCondition extends DetailCondition {
    public BuriedTreasureDetailCondition() {
        super("buried_treasure_detail", "buried_treasure", SeedDimension.OVERWORLD);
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
