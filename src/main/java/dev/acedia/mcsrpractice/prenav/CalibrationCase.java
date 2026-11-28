package dev.acedia.mcsrpractice.prenav;

import java.util.ArrayList;
import java.util.List;

/**
 * prenav基準値の自動測定で、測定用のワールドに置く配置の1つ(と、画面の状態 mode)。
 *
 * <pre>
 * mode のビット: 1 = 近くのブロックに照準を合わせる(黒い枠を出す)、2 = F3+B
 * 名前は3つ持つ:
 *   label  … 1つで意味が通じる名前(画像・report.html・チャット)
 *   group  … 画面で行をまとめる見出し(「シルバーフィッシュのスポナー」など)
 *   item   … 見出しの下に出す短い名前(「＋手前にチェスト」など)
 * id は結果ファイルの中で使う(変えると前回との比較ができなくなるので変えない)。
 * </pre>
 */
public final class CalibrationCase {
    public static final String GROUP_SF = "シルバーフィッシュのスポナー";
    /** チェスト 1〜5個だけで、スポナーがないもの(比較用) */
    public static final String GROUP_NONE = "チェストのみ";
    public static final String GROUP_OTHER = "ほかのスポナー";
    /** 測る内容: シルバーフィッシュ / 全種類 */
    public static final int SUITE_SF = 0, SUITE_ALL = 1;
    /**
     * デバッグ用「見えない豚の数を変えて全部測る」: 測る内容の配置を全部、見えない豚をこの数ずつにして測る。
     * 豚はプレイヤーの後ろ(画面の外)に置く
     */
    public static final int[] PIG_COUNTS = {0, 30, 60, 90, 120, 150};
    /** 豚の数を変えた配置の id の後ろに付ける印(「silverfish_p30」) */
    private static final String PIG_MARK = "_p";

    public final String id;
    public final String label;
    public final String group;
    public final String item;
    public final String spawner;
    public final int mode;
    public final int chests;
    /** 見えている所に置くゾンビの数 */
    public final int zombies;
    /** 見えている所に置くスケルトン(弓を持つ)の数 */
    public final int skeletons;
    public final int hidden;
    public final boolean behind;

    public CalibrationCase(String id, String label, String group, String item, String spawner, int mode,
                           int chests, boolean behind, int zombies, int hidden) {
        this(id, label, group, item, spawner, mode, chests, behind, zombies, 0, hidden);
    }

    public CalibrationCase(String id, String label, String group, String item, String spawner, int mode,
                           int chests, boolean behind, int zombies, int skeletons, int hidden) {
        this.skeletons = skeletons;
        this.id = id;
        this.label = label;
        this.group = group;
        this.item = item;
        this.spawner = spawner;
        this.mode = mode;
        this.chests = chests;
        this.behind = behind;
        this.zombies = zombies;
        this.hidden = hidden;
    }

    public boolean hover() {
        return (mode & 1) != 0;
    }

    public boolean hitbox() {
        return (mode & 2) != 0;
    }

    /** 測る配置の一覧(true = 全種類) */
    public static List<CalibrationCase> suite(boolean extended) {
        return suite(extended ? SUITE_ALL : SUITE_SF, false);
    }

    /**
     * 測る配置の一覧。画面にはこの順で出る(シルバーフィッシュ → ほかのスポナー → 比較用)。
     *
     * @param pigSweep デバッグ用: 配置を全部、見えない豚 0/30/60/90/120/150体 で測る。
     *                 画面では配置ごとに見出しをまとめ、その下に豚の数を並べる(豚の数でどう変わるかを見るため)。
     */
    public static List<CalibrationCase> suite(int kind, boolean pigSweep) {
        List<CalibrationCase> base = suite(kind);
        if (!pigSweep) {
            return base;
        }
        List<CalibrationCase> out = new ArrayList<>();
        for (CalibrationCase c : base) {
            if (c.hidden > 0) {
                continue;
            }
            for (int n : PIG_COUNTS) {
                out.add(new CalibrationCase(c.id + PIG_MARK + n, c.label + (n == 0 ? "(豚なし)" : "＋見えない豚" + n + "体"),
                        c.label, n == 0 ? "豚なし" : "見えない豚" + n + "体", c.spawner, c.mode, c.chests, c.behind, c.zombies, c.skeletons, n));
            }
        }
        return out;
    }

    /** 豚の数を変えた配置の、もとの配置の id(変えていなければそのまま) */
    public static String baseId(String id) {
        int i = id.lastIndexOf(PIG_MARK);
        return i > 0 && id.substring(i + PIG_MARK.length()).matches("\\d+") ? id.substring(0, i) : id;
    }

    /** 豚の数を変えたときの見出し(もとの配置の名前)から、もとの配置の id。見つからなければ null */
    public static String baseIdOfGroup(String group) {
        for (CalibrationCase c : suite(SUITE_ALL)) {
            if (c.label.equals(group)) {
                return c.id;
            }
        }
        return null;
    }

    private static List<CalibrationCase> suite(int kind) {
        List<CalibrationCase> out = new ArrayList<>();
        boolean extended = kind == SUITE_ALL;
        add(out, "silverfish", "シルバーフィッシュだけ", GROUP_SF, "スポナーだけ", "silverfish", 0, false, 0, 0);
        add(out, "sf_front", "シルバーフィッシュ＋手前にチェスト", GROUP_SF, "＋手前にチェスト", "silverfish", 1, false, 0, 0);
        add(out, "sf_behind", "シルバーフィッシュ＋奥にチェスト", GROUP_SF, "＋奥にチェスト", "silverfish", 1, true, 0, 0);
        for (int n = 1; n <= 5; n++) {
            add(out, "sf_zombie" + n, "シルバーフィッシュ＋ゾンビ" + n + "体", GROUP_SF, "＋ゾンビ" + n + "体", "silverfish", 0, false, n, 0);
        }
        // スケルトン(弓を持つ)1〜3体
        for (int n = 1; n <= 3; n++) {
            add(out, "sf_skeleton" + n, "シルバーフィッシュ＋スケルトン" + n + "体", GROUP_SF, "＋スケルトン" + n + "体", "silverfish", 0, false, 0, n, 0);
        }
        if (extended) {
            String[] types = {"zombie", "skeleton", "spider", "cave_spider", "blaze", "magma_cube"};
            String[] names = {"ゾンビ", "スケルトン", "クモ", "洞窟グモ", "ブレイズ", "マグマキューブ"};
            for (int i = 0; i < types.length; i++) {
                add(out, types[i], names[i] + "のスポナー", GROUP_OTHER, names[i], types[i], 0, false, 0, 0);
            }
        }
        for (int n = 1; n <= 5; n++) {
            add(out, "chests" + n, "チェスト" + n + "個", GROUP_NONE, "チェスト" + n + "個", "", n, false, 0, 0);
        }
        return out;
    }

    /** 名前を引くための全部の配置(結果の表示・report で使う) */
    public static List<CalibrationCase> all() {
        List<CalibrationCase> out = suite(SUITE_ALL);
        out.addAll(suite(SUITE_ALL, true));
        return out;
    }

    private static void add(List<CalibrationCase> out, String id, String label, String group, String item, String type,
                            int chests, boolean behind, int zombies, int hidden) {
        add(out, id, label, group, item, type, chests, behind, zombies, 0, hidden);
    }

    private static void add(List<CalibrationCase> out, String id, String label, String group, String item, String type,
                            int chests, boolean behind, int zombies, int skeletons, int hidden) {
        for (int mode = 0; mode < 4; mode++) {
            out.add(new CalibrationCase(id, label, group, item, type, mode, chests, behind, zombies, skeletons, hidden));
        }
    }

    /** 結果ファイルの中の名前(変えない) */
    public static String modeName(int m) {
        return new String[]{"pure", "hover", "hitbox", "hover＋hitbox"}[m];
    }

    /** 画面に出す名前: 円グラフを読むときの画面の状態 */
    public static String modeLabel(int m) {
        return new String[]{"何もしない", "ブロックに照準", "F3+B", "照準とF3+B"}[m];
    }
}
