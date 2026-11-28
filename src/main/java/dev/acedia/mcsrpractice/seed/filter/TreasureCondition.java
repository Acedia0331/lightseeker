package dev.acedia.mcsrpractice.seed.filter;

import dev.acedia.mcsrpractice.seed.SeedDimension;

/** buried_treasure 条件の登録単位。 */
public final class TreasureCondition extends StructureCondition {
    public TreasureCondition() {
        super("buried_treasure", "buried_treasure", SeedDimension.OVERWORLD);
    }
}
