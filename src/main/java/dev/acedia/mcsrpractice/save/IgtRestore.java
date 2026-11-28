package dev.acedia.mcsrpractice.save;

import dev.acedia.mcsrpractice.Lang;
import dev.acedia.mcsrpractice.McsrPracticeClient;
import dev.acedia.mcsrpractice.config.PracticeConfig;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.LiteralText;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * クイックロードで SpeedRunIGT のタイマー(IGT・RTA)もセーブした時の値に戻す。
 *
 * <pre>
 * SpeedRunIGT は版ごとに中身が違うので、全部リフレクションで触り、
 * 読めないときは何もしない。
 *
 * やり方: セーブした時の IGT・RTA を覚えておき、ロードした時に「今の値 - セーブした値」をタイマーの除外時間に足す。
 *   IGT = ticks*50 + ... - rebaseIGTime - excludedIGT + endIGTTime  → excludedIGT を増やせば減る
 *   RTA = now - startTime - excludedRTA                            → excludedRTA を増やせば減る
 *   excludedIGT が無い版は tryExcludeIGT(long, String)、excludedRTA が無い版は startTime を後ろへずらす
 * 同じタイマー(ワールド)のときだけ戻す。セーブ時に始まっていなかった・完了した後は戻さない。
 * 呼ぶのはクライアントのスレッドだけ(タイマーはクライアントが進めている)。
 * </pre>
 */
public final class IgtRestore {
    private static final String CLASS = "com.redlimerl.speedrunigt.timer.InGameTimer";

    private static boolean looked;
    private static Class<?> timerClass;
    private static boolean warned;

    private static WeakReference<Object> savedTimer = new WeakReference<>(null);
    private static long savedIgt;
    private static long savedRta;

    private IgtRestore() {
    }

    /** セーブが成功したとき(クライアントのスレッド) */
    public static void onSaved() { onSaved(PracticeConfig.qsRestoreIgt); }

    public static void onSaved(boolean enabled) {
        savedTimer = new WeakReference<>(null);
        if (!enabled) {
            return;
        }
        try {
            Object t = timer();
            if (t == null || !started(t) || completed(t)) {
                return;
            }
            savedIgt = igt(t);
            savedRta = rta(t);
            savedTimer = new WeakReference<>(t);
        } catch (Throwable e) {
            fail(e);
        }
    }

    /** ロードが成功したとき(クライアントのスレッド) */
    public static void onLoaded(MinecraftClient mc) { onLoaded(mc, PracticeConfig.qsRestoreIgt); }

    public static void onLoaded(MinecraftClient mc, boolean enabled) {
        if (!enabled) {
            return;
        }
        try {
            Object t = timer();
            if (t == null) {
                return;
            }
            if (savedTimer.get() != t || !started(t) || completed(t)) {
                if (mc.player != null) {
                    mc.player.sendMessage(new LiteralText(Lang.t("§7IGT は戻せませんでした(セーブ時にタイマーが動いていない・別のタイマー)")), false);
                }
                return;
            }
            long dIgt = igt(t) - savedIgt;
            long dRta = rta(t) - savedRta;
            addIgt(t, dIgt);
            addRta(t, dRta);
            McsrPracticeClient.LOGGER.info(String.format("[lightseeker] SpeedRunIGT timer rewound: IGT -%dms, RTA -%dms", dIgt, dRta));
        } catch (Throwable e) {
            fail(e);
        }
    }

    // ------------------------------------------------------------ リフレクション

    private static Object timer() throws ReflectiveOperationException {
        if (!looked) {
            looked = true;
            try {
                timerClass = Class.forName(CLASS);
            } catch (ClassNotFoundException e) {
                timerClass = null; // SpeedRunIGT が入っていない
            }
        }
        if (timerClass == null) {
            return null;
        }
        return timerClass.getMethod("getInstance").invoke(null);
    }

    private static boolean started(Object t) {
        try {
            return (Boolean) timerClass.getMethod("isStarted").invoke(t);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return true;
        }
    }

    private static boolean completed(Object t) {
        try {
            return (Boolean) timerClass.getMethod("isCompleted").invoke(t);
        } catch (ReflectiveOperationException | RuntimeException e) {
            Field f = field("isCompleted");
            if (f != null) {
                try {
                    return f.getBoolean(t);
                } catch (IllegalAccessException ignored) {
                    return false;
                }
            }
            return false;
        }
    }

    private static long igt(Object t) throws ReflectiveOperationException {
        try {
            return ((Number) timerClass.getMethod("getInGameTime", boolean.class).invoke(t, false)).longValue();
        } catch (NoSuchMethodException e) {
            return ((Number) timerClass.getMethod("getInGameTime").invoke(t)).longValue();
        }
    }

    private static long rta(Object t) throws ReflectiveOperationException {
        return ((Number) timerClass.getMethod("getRealTimeAttack").invoke(t)).longValue();
    }

    private static void addIgt(Object t, long ms) throws ReflectiveOperationException {
        Field f = field("excludedIGT");
        if (f != null) {
            f.setLong(t, f.getLong(t) + ms);
            return;
        }
        Method m = timerClass.getMethod("tryExcludeIGT", long.class, String.class);
        m.invoke(t, ms, "mcsrpractice quickload");
    }

    private static void addRta(Object t, long ms) throws ReflectiveOperationException {
        Field f = field("excludedRTA");
        if (f != null) {
            f.setLong(t, f.getLong(t) + ms);
            return;
        }
        Field start = field("startTime");
        if (start != null) {
            start.setLong(t, start.getLong(t) + ms);
            return;
        }
        long now = ((Number) timerClass.getMethod("getStartTime").invoke(t)).longValue();
        timerClass.getMethod("setStartTime", long.class).invoke(t, now + ms);
    }

    private static Field field(String name) {
        for (Class<?> c = timerClass; c != null; c = c.getSuperclass()) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException ignored) {
                // 親クラスを見る
            } catch (RuntimeException e) {
                return null;
            }
        }
        return null;
    }

    private static void fail(Throwable e) {
        McsrPracticeClient.LOGGER.warn("[lightseeker] SpeedRunIGT timer could not be read/changed", e);
        if (!warned) {
            warned = true;
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc.player != null) {
                mc.player.sendMessage(new LiteralText(Lang.t("§7この版の SpeedRunIGT のタイマーは戻せません(ログを見てください)")), false);
            }
        }
    }
}
