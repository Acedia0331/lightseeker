package dev.acedia.mcsrpractice;

import net.minecraft.client.MinecraftClient;

/**
 * 開発用の道具(見本の書き出し・シードの検証 CLI)の呼び口。
 * 道具そのものは公開版に入れないので、起動オプションで指定されたときだけ名前で探して呼ぶ。見つからなければ何もしない。
 */
public final class DevHooks {
    private DevHooks() {}

    private static final boolean PREVIEW_DUMP = Boolean.getBoolean("mcsr.preview.dump");
    private static java.lang.reflect.Method previewTick;
    private static boolean previewMissing;

    /** 毎 tick(クライアント)。-Dmcsr.preview.dump=true のときだけ見本を書き出す */
    public static void clientTick(MinecraftClient mc) {
        if (!PREVIEW_DUMP || previewMissing) return;
        try {
            if (previewTick == null) {
                previewTick = Class.forName("dev.acedia.mcsrpractice.gui.ui.PreviewDump").getMethod("tick", MinecraftClient.class);
            }
            previewTick.invoke(null, mc);
        } catch (ClassNotFoundException | NoSuchMethodException e) {
            previewMissing = true;
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e.getCause() != null ? e.getCause() : e);
        }
    }

    private static Boolean logs;

    /**
     * 開発用の記録(投射物・ボート測量・アイの確率・ドラゴンの波・条件に合わなかったシード・訳のない文)を書くか。
     * 開発用の道具が入っているとき(開発用の起動)か、-Dmcsrpractice.devlogs=true のときだけ。公開版では書かない
     */
    public static boolean logs() {
        Boolean v = logs;
        if (v == null) {
            boolean on = Boolean.getBoolean("mcsrpractice.devlogs");
            if (!on) {
                try {
                    Class.forName("dev.acedia.mcsrpractice.seed.verify.SeedVerifyMain", false, DevHooks.class.getClassLoader());
                    on = true;
                } catch (ClassNotFoundException | LinkageError e) {
                    on = false;
                }
            }
            logs = v = on;
        }
        return v;
    }

    /** シードの検証 CLI(-Dmcsrpractice.seed.command=verify)。呼べたら true */
    public static boolean seedVerify(String[] args) throws Exception {
        Class<?> c;
        try {
            c = Class.forName("dev.acedia.mcsrpractice.seed.verify.SeedVerifyMain");
        } catch (ClassNotFoundException e) {
            return false;
        }
        try {
            c.getMethod("main", String[].class).invoke(null, (Object) args);
        } catch (java.lang.reflect.InvocationTargetException e) {
            Throwable t = e.getCause();
            if (t instanceof Exception) throw (Exception) t;
            throw new RuntimeException(t);
        }
        return true;
    }
}
