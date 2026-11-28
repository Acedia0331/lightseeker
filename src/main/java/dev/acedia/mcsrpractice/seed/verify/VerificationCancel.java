package dev.acedia.mcsrpractice.seed.verify;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;
public final class VerificationCancel {
 private static final ThreadLocal<BooleanSupplier> ACTIVE=new ThreadLocal<>();
 static void begin(BooleanSupplier cancelled){ACTIVE.set(cancelled);}
 static void end(){ACTIVE.remove();}
 public static void check(){BooleanSupplier c=ACTIVE.get();if(c!=null&&c.getAsBoolean())throw new CancellationException("verification stopped");}
 private VerificationCancel(){}
}
