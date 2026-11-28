package dev.acedia.mcsrpractice.seed.filter;

import dev.acedia.mcsrpractice.seed.SeedDimension;

/** fortress 条件の登録単位。 */
public final class FortressCondition extends StructureCondition {
    public FortressCondition() {
        super("fortress", "fortress", SeedDimension.NETHER);
    }
}
