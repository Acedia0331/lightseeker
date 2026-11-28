package dev.acedia.mcsrpractice.mission;

import dev.acedia.mcsrpractice.Lang;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * ミッション(1つだけ)。開始・ゴール・条件を自分で組み立てる。
 *
 * <pre>
 * 1回の数え方:
 *   ふつう: 1ワールド1回。開始のできごとが来たら挑戦が始まり、ゴールに着いたら成功、ゴール前にワールドを出たら失敗。
 *     開始前にワールドを出ても数えない。
 *   開始「前回のゴール」: 同じワールドで何回でも。ゴール(または失敗)の後、最初の入力(キー・マウスのボタン。視点の移動は除く)で
 *     次の挑戦が始まる。そのワールドでまだゴールしていなければ、ワールドに入ってから最初の入力で始まる。
 * ネザーイン・ブラインド・エンドインは、同じワールドでは最初の1回だけ数える(進捗から取るできごとは、もともと1ワールド1回)。
 * タイムと制限時間は開始から測る(ポーズ中を除いた tick)。
 * 失敗: 制限時間(タグ。ON のとき秒数を決める) / 死んだ / リセットした(OFF ならその回は数えない)。
 * 達成: 成功率 / 平均タイム のうち ON にしたものを全部満たしたら達成。連続成功は成功率の 100%(N回中N回)で代わりにする。
 *       平均タイムは完走(ゴールまで行けた回)のタイムだけで取る
 * </pre>
 */
public final class Mission {
    /** できごと(開始・ゴールに選べるもの)。{キー, 表示名} */
    public static final String[][] EVENTS = {
            {"prev_goal", "前回のゴール"},
            {"start", "ワールド開始"},
            {"nether", "ネザーイン"},
            {"bastion", "廃要塞到着"},
            {"fortress", "ネザー要塞到着"},
            {"blaze_rod", "ブレイズロッド入手"},
            {"blind", "ブラインド"},
            {"stronghold", "エンド要塞到着"},
            {"end", "エンドイン"},
            {"kill", "エンドラ討伐"},
            {"credits", "クレジット"}};

    /** 開始だけに選べるもの・ゴールだけに選べるもの */
    public static boolean startOnly(String key) {
        return "prev_goal".equals(key) || "start".equals(key);
    }

    public static boolean goalOnly(String key) {
        return "kill".equals(key) || "credits".equals(key);
    }

    /** 同じワールドでは最初の1回だけ数えるできごと(ディメンションの移動) */
    static boolean oncePerWorld(String key) {
        return "nether".equals(key) || "blind".equals(key) || "end".equals(key);
    }

    static boolean known(String key) {
        for (String[] e : EVENTS) {
            if (e[0].equals(key)) {
                return true;
            }
        }
        return false;
    }

    /** 成功率の「直近」と、平均タイムの「完走」の回数の上限(平均タイムは ) */
    public static final int OF_N_MAX = 20, AVG_N_MAX = 20;

    public String name = "";
    public String start = "start";
    public String goal = "credits";
    /** 死んだら失敗 */
    public boolean noDeath = false;
    /** ゴール前にワールドを出たら(リセットしたら)失敗。OFF なら数えない */
    public boolean resetFails = true;
    /** 制限時間を使う(タグで ON/OFF)と、その秒数 */
    public boolean useLimit;
    public int limitSec = 1200;
    // ---- 達成の条件(ON にしたものを全部満たしたら達成)
    /** 成功率: 直近 ofN 回のうち ofNeed 回以上成功 */
    public boolean useOfN = true;
    public int ofN = 5;
    public int ofNeed = 3;
    /** 平均タイム: 直近 avgN 回の完走のタイムの平均が avgSec 以下。avgN 回たまるまでは満たさない */
    public boolean useAvg;
    public int avgN = 3;
    public int avgSec = 900;
    /** 画面に出して数える */
    public boolean active = true;
    /** 「目標を設定する」を押して決めた目標がある(押すまでは数えない) */
    public boolean defined;

    /** 数えるか(ON で、目標を設定してある) */
    public boolean counting() {
        return active && defined;
    }

    /** 中身(区間・成功条件・失敗条件)を写す。進み具合と ON/OFF は写さない */
    public void copyDefinition(Mission o) {
        name = o.name;
        start = o.start;
        goal = o.goal;
        noDeath = o.noDeath;
        resetFails = o.resetFails;
        useLimit = o.useLimit;
        limitSec = o.limitSec;
        useOfN = o.useOfN;
        ofN = o.ofN;
        ofNeed = o.ofNeed;
        useAvg = o.useAvg;
        avgN = o.avgN;
        avgSec = o.avgSec;
    }

    public boolean sameDefinition(Mission o) {
        return start.equals(o.start) && goal.equals(o.goal) && noDeath == o.noDeath && resetFails == o.resetFails
                && useLimit == o.useLimit && limitSec == o.limitSec && useOfN == o.useOfN && ofN == o.ofN && ofNeed == o.ofNeed
                && useAvg == o.useAvg && avgN == o.avgN && avgSec == o.avgSec;
    }

    // ---- 進み具合
    /** '1' = 成功 / '0' = 失敗。古い順、最大 200 */
    public String history = "";
    /** 成功した回のタイム(tick)。古い順、最大 200 */
    public final List<Integer> times = new ArrayList<>();
    /** 今続いている成功の数(失敗の音を鳴らすかどうかだけに使う) */
    public int streak;
    public boolean achieved;
    public long achievedAt;
    /** 数えたワールド(1ワールド1回)。最大 300 */
    public final Set<String> worlds = new LinkedHashSet<>();

    /** 開始が「前回のゴール」: 同じワールドで何回でも */
    public boolean afterGoal() {
        return "prev_goal".equals(start);
    }

    /** 「開始→ゴール」(制限時間があれば後ろに) */
    public String title() {
        String t = eventLabel(start) + "→" + eventLabel(goal);
        return useLimit ? t + " " + Lang.t("%s以内", time(limitSec * 20)) : t;
    }

    public String goalText() {
        StringBuilder sb = new StringBuilder();
        if (useOfN) {
            sb.append(Lang.t("%s回中%s回", ofN, ofNeed));
        }
        if (useAvg) {
            sb.append(sb.length() > 0 ? " + " : "").append(Lang.t("成功%s回の平均 %s以下", avgN, time(avgSec * 20)));
        }
        return sb.length() == 0 ? Lang.t("条件なし") : sb.toString();
    }

    /** 目標を1つの文章で(「目標を設定する」の説明) */
    public String describe() {
        StringBuilder sb = new StringBuilder();
        if (afterGoal()) {
            sb.append(Lang.t("前回の%sから次の%sまでを繰り返し練習します。", eventLabel(goal), eventLabel(goal)));
        } else {
            sb.append(Lang.t("%sから%sまでを練習します。", eventLabel(start), eventLabel(goal)));
        }
        List<String> ok = new ArrayList<>();
        if (useOfN) {
            ok.add(ofNeed >= ofN ? Lang.t("直近%s回すべて成功", ofN) : Lang.t("直近%s回のうち%s回以上成功", ofN, ofNeed));
        }
        if (useAvg) {
            ok.add(Lang.t("直近%s回の成功の平均タイムが%s以下", avgN, time(avgSec * 20)));
        }
        sb.append("\n\n");
        sb.append(ok.isEmpty() ? Lang.t("達成の条件をONにすると設定できます。") : Lang.t("%sで達成です。", String.join(Lang.t("、かつ"), ok)));
        List<String> ng = new ArrayList<>();
        if (useLimit) {
            int mm = limitSec / 60, ss = limitSec % 60;
            ng.add(Lang.t("開始から%s経過する", (mm > 0 ? Lang.t("%s分", mm) : "") + (ss > 0 || mm == 0 ? Lang.t("%s秒", ss) : "")));
        }
        if (noDeath) {
            ng.add(Lang.t("死亡する"));
        }
        if (resetFails) {
            ng.add(Lang.t("ゴールする前にワールドをリセットする"));
        }
        sb.append("\n").append(ng.isEmpty() ? Lang.t("失敗の条件はありません。") : Lang.t("%sと失敗です。", String.join(Lang.t("か、"), ng)));
        return sb.toString();
    }

    public int attempts() {
        return history.length();
    }

    /** 直近 ofN 回の成功数 */
    public int recentSuccesses() {
        int from = Math.max(0, history.length() - ofN);
        int n = 0;
        for (int i = from; i < history.length(); i++) {
            if (history.charAt(i) == '1') {
                n++;
            }
        }
        return n;
    }

    /** 直近 avgN 回の完走のタイムの平均(tick)。1回もなければ -1 */
    public int recentAverage() {
        if (times.isEmpty()) {
            return -1;
        }
        int from = Math.max(0, times.size() - avgN);
        long sum = 0;
        for (int i = from; i < times.size(); i++) {
            sum += times.get(i);
        }
        return (int) (sum / (times.size() - from));
    }

    public int averageCount() {
        return Math.min(avgN, times.size());
    }

    public boolean ofNMet() {
        return recentSuccesses() >= ofNeed;
    }

    public boolean avgMet() {
        return times.size() >= avgN && recentAverage() <= avgSec * 20;
    }

    /** ON の条件を全部満たしているか(1つも ON でなければ false) */
    public boolean goalMet() {
        if (!useOfN && !useAvg) {
            return false;
        }
        return (!useOfN || ofNMet()) && (!useAvg || avgMet());
    }

    /** 結果を1つ足す(ticks = 成功したときのタイム)。今回で初めて目標を満たしたら true */
    boolean record(boolean success, int ticks) {
        history = history + (success ? '1' : '0');
        if (history.length() > 200) {
            history = history.substring(history.length() - 200);
        }
        if (success) {
            times.add(ticks);
            while (times.size() > 200) {
                times.remove(0);
            }
        }
        streak = success ? streak + 1 : 0;
        if (!achieved && goalMet()) {
            achieved = true;
            achievedAt = System.currentTimeMillis();
            return true;
        }
        return false;
    }

    public void resetProgress() {
        history = "";
        times.clear();
        streak = 0;
        achieved = false;
        achievedAt = 0L;
        worlds.clear();
    }

    void rememberWorld(String key) {
        worlds.add(key);
        while (worlds.size() > 300) {
            worlds.remove(worlds.iterator().next());
        }
    }

    public static String eventLabel(String key) {
        for (String[] e : EVENTS) {
            if (e[0].equals(key)) {
                return Lang.t(e[1]);
            }
        }
        return key;
    }

    /** tick を m:ss に */
    public static String time(int ticks) {
        int s = Math.max(0, ticks) / 20;
        return String.format(Locale.ROOT, "%d:%02d", s / 60, s % 60);
    }
}
