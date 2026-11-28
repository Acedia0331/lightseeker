package dev.acedia.mcsrpractice.seed.filter;
/** 比較CLIだけが元の全走査を選べる。通常は実測済みの高速経路。保存条件には含めない。 */
public final class VerificationTuning {
    private static final ThreadLocal<Boolean> REFERENCE=new ThreadLocal<>();
    private static volatile boolean referenceAll;
    public static boolean enabled(){return !referenceAll&&!Boolean.TRUE.equals(REFERENCE.get());}
    private VerificationTuning(){}
}
