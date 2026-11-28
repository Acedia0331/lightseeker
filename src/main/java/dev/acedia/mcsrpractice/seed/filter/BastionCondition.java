package dev.acedia.mcsrpractice.seed.filter;

import dev.acedia.mcsrpractice.seed.SeedDimension;

/** bastion 条件の登録単位。 */
public final class BastionCondition extends StructureCondition {
    public BastionCondition() {
        super("bastion", "bastion", SeedDimension.NETHER);
    }

    @Override
    public void validate(com.google.gson.JsonObject r) {
        Parameters.validateCommon(r);
        Parameters.choices(r, "kind", "housing", "stable", "treasure", "bridge");
        Parameters.choices(r, "kinds", "housing", "stable", "treasure", "bridge");
    }
}
