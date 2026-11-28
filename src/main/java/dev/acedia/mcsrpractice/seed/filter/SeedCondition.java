package dev.acedia.mcsrpractice.seed.filter;

import com.google.gson.JsonObject;

import dev.acedia.mcsrpractice.seed.*;

/** 条件ごとの入口。phase 1=乱数、2=バイオーム、3=実ワールド。 */
public interface SeedCondition {
    String type();

    SeedDimension dimension();

    String description();

    Decision evaluate(JsonObject rule, EvaluationContext context, int phase, JsonObject measured);

    default void validate(JsonObject rule) {
        Parameters.validateCommon(rule);
    }
}
