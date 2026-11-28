package dev.acedia.mcsrpractice.seed.filter;

/** 未生成を不合格にすると not が誤合格するため、三値論理にする。 */
public enum Decision {
    PASS,
    FAIL,
    DEFER;

    public Decision not() {
        return this == DEFER ? DEFER : this == PASS ? FAIL : PASS;
    }
}
