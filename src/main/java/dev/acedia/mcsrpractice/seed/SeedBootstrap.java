package dev.acedia.mcsrpractice.seed;

import java.util.HashMap;
import java.util.Map;

/** ゲームを起動せずにバニラの登録表を使うための準備と、検証起動の引数の読み方(テストとシードの検証で使う)。 */
public final class SeedBootstrap {
    public static void bootstrap() {
        net.minecraft.SharedConstants.getGameVersion();
        net.minecraft.Bootstrap.initialize();
    }

    /** --key value の並びを読む。resume・split・details は値なし */
    public static Map<String, String> args(String[] a) {
        Map<String, String> m = new HashMap<>();
        for (int i = 0; i < a.length; i++) {
            if (!a[i].startsWith("--")) throw new IllegalArgumentException("引数: " + a[i]);
            String key = a[i].substring(2);
            if ((key.equals("resume") || key.equals("split") || key.equals("details")))
                m.put(key, "true");
            else {
                if (i + 1 >= a.length) throw new IllegalArgumentException("値がありません: " + key);
                m.put(key, a[++i]);
            }
        }
        return m;
    }

    private SeedBootstrap() {}
}
