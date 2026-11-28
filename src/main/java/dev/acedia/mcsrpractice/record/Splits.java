package dev.acedia.mcsrpractice.record;

import dev.acedia.mcsrpractice.Lang;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * 区切り(スプリット)の定義。進捗(advancement)・ディメンション移動・廃要塞の範囲から取る。
 * 各スプリットは1試行につき最初の1回だけ記録する。
 */
public final class Splits {
    public static final class Def {
        public final String key;
        public final String label;
        /** これが取れたら記録する進捗の id(なければ null) */
        public final String advancement;

        Def(String key, String label, String advancement) {
            this.key = key;
            this.label = label;
            this.advancement = advancement;
        }
    }

    public static final List<Def> ALL = Collections.unmodifiableList(Arrays.asList(
            new Def("nether", "ネザー", "minecraft:story/enter_the_nether"),
            new Def("bastion", "廃要塞", "minecraft:nether/find_bastion"),
            new Def("bastion_leave", "廃要塞脱出", null),
            new Def("fortress", "フォートレス", "minecraft:nether/find_fortress"),
            new Def("blaze_rod", "ブレイズロッド", "minecraft:nether/obtain_blaze_rod"),
            new Def("blind", "ブラインド", null),
            new Def("stronghold", "要塞", "minecraft:story/follow_ender_eye"),
            new Def("end", "エンド", "minecraft:story/enter_the_end"),
            new Def("finish", "完走", "minecraft:end/kill_dragon"),
            new Def("credits", "クレジット", null)));

    private Splits() {
    }

    public static Def byKey(String key) {
        for (Def d : ALL) {
            if (d.key.equals(key)) {
                return d;
            }
        }
        return null;
    }

    public static Def byAdvancement(String id) {
        for (Def d : ALL) {
            if (id.equals(d.advancement)) {
                return d;
            }
        }
        return null;
    }

    public static String label(String key) {
        if ("start".equals(key)) {
            return Lang.t("スタート");
        }
        Def d = byKey(key);
        return d != null ? Lang.t(d.label) : key;
    }

    /** 表示の並び順(定義順)。未定義は最後 */
    public static int order(String key) {
        if ("start".equals(key)) {
            return -1;
        }
        for (int i = 0; i < ALL.size(); i++) {
            if (ALL.get(i).key.equals(key)) {
                return i;
            }
        }
        return ALL.size();
    }
}
