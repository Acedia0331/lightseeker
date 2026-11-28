package dev.acedia.mcsrpractice.seed.filter;

import dev.acedia.mcsrpractice.seed.SeedDimension;

/** ruined_portal 条件の登録単位。 */
public final class PortalCondition extends StructureCondition {
    public PortalCondition() {
        super("ruined_portal", "ruined_portal", SeedDimension.OVERWORLD);
    }
}
