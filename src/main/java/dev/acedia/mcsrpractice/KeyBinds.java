package dev.acedia.mcsrpractice;

import net.minecraft.client.options.KeyBinding;
import org.lwjgl.glfw.GLFW;

/**
 * Fabric API を使わずにキー設定を追加する(GameOptionsMixin で keysAll に差し込む)。
 * カテゴリは既存の「その他」を使う。独自カテゴリはKeyBindingの並び替えマップへの登録が必要になるため避けている。
 */
public final class KeyBinds {
    private static final String CATEGORY = "key.categories.misc";

    /** 軌道予測の ON/OFF。初期値は割り当てなし */
    public static final KeyBinding TRAJECTORY_MODE =
            new KeyBinding("key.mcsrpractice.trajectory_mode", GLFW.GLFW_KEY_UNKNOWN, CATEGORY);

    /** 測量方法(通常 / ボート測量)の切り替え。初期値は割り当てなし */
    public static final KeyBinding MEASURE_MODE =
            new KeyBinding("key.mcsrpractice.measure_mode", GLFW.GLFW_KEY_UNKNOWN, CATEGORY);

    /** 設定画面を開く(初期値は割り当てなし) */
    public static final KeyBinding OPEN_SETTINGS =
            new KeyBinding("key.mcsrpractice.open_settings", GLFW.GLFW_KEY_UNKNOWN, CATEGORY);

    /** 練習の記録(Pacemaker)を開く。初期値は割り当てなし */
    public static final KeyBinding OPEN_REVIEW =
            new KeyBinding("key.mcsrpractice.open_review", GLFW.GLFW_KEY_UNKNOWN, CATEGORY);
    /** ルート表示の ON/OFF(⑧。 切り替えから ON/OFF に)。初期値は割り当てなし */
    public static final KeyBinding ROUTE_MODE =
            new KeyBinding("key.mcsrpractice.route_mode", GLFW.GLFW_KEY_UNKNOWN, CATEGORY);

    /** ⑦クイックセーブ / クイックロード(シングルプレイ専用)。初期値は割り当てなし */
    public static final KeyBinding QUICK_SAVE =
            new KeyBinding("key.mcsrpractice.quick_save", GLFW.GLFW_KEY_UNKNOWN, CATEGORY);
    public static final KeyBinding QUICK_LOAD =
            new KeyBinding("key.mcsrpractice.quick_load", GLFW.GLFW_KEY_UNKNOWN, CATEGORY);

    /** Pacemaker タブのミッションを開く。初期値は割り当てなし */
    public static final KeyBinding OPEN_MISSIONS =
            new KeyBinding("key.mcsrpractice.open_missions", GLFW.GLFW_KEY_UNKNOWN, CATEGORY);

    /** 次のシードで遊ぶ(探している間に押すと進み具合を出す。 「シード探索の進行状況」をまとめた)。初期は割り当てなし。 */
    public static final KeyBinding SEED_NEXT = new KeyBinding("key.mcsrpractice.seed_next", GLFW.GLFW_KEY_UNKNOWN, CATEGORY);


    /** スローモーションの ON/OFF(GameSpeed)。初期は割り当てなし */
    public static final KeyBinding SLOW_MOTION = new KeyBinding("key.mcsrpractice.slow_motion", GLFW.GLFW_KEY_UNKNOWN, CATEGORY);

    private KeyBinds() {
    }

    /** 設定画面のキー設定の並び(大項目ごと。設定画面の大項目と同じ順) */
    public static String[] groups() {
        return new String[]{"全体", "Arcsight", "Boat Ninja", "SaveQueue", "Pacemaker", "Tweakego", "SeedPicker"};
    }

    public static KeyBinding[] group(int i) {
        switch (i) {
            case 0: return new KeyBinding[]{OPEN_SETTINGS};
            case 1: return new KeyBinding[]{TRAJECTORY_MODE};
            case 2: return new KeyBinding[]{MEASURE_MODE};
            case 3: return new KeyBinding[]{QUICK_SAVE, QUICK_LOAD};
            case 4: return new KeyBinding[]{OPEN_MISSIONS, OPEN_REVIEW, ROUTE_MODE};
            case 5: return new KeyBinding[]{SLOW_MOTION};
            case 6: return new KeyBinding[]{SEED_NEXT};
            default: return new KeyBinding[0];
        }
    }

    public static KeyBinding[] all() {
        java.util.List<KeyBinding> list = new java.util.ArrayList<>();
        for (int i = 0; i < groups().length; i++) {
            java.util.Collections.addAll(list, group(i));
        }
        return list.toArray(new KeyBinding[0]);
    }
}
