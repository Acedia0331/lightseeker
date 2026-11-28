package dev.acedia.mcsrpractice.record;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 1回の試行(= 1つのワールドに入ってから出るまで)の記録。
 *
 * <pre>
 * 保存先: .minecraft/mcsrpractice/runs/&lt;id&gt;/
 *   run.properties  id, seed, level, runner, imported, startMs, endMs, ticks, split.&lt;key&gt;=tick
 *   track.csv       tick,dim,x,y,z,yaw,pitch,flags   (毎tick。dim: 0=オーバーワールド 1=ネザー 2=エンド)
 *   events.csv      tick,ms,type,key,value,extra
 * tick はポーズ中を除いたクライアントの tick 数(IGT に近い)。
 * </pre>
 */
public final class Run {
    public static final int F_GROUND = 1;
    public static final int F_SPRINT = 2;
    public static final int F_SNEAK = 4;
    public static final int F_RIDING = 8;

    /** 1tick 分の記録 */
    public static final class Sample {
        public final int tick;
        public final byte dim;
        public final double x;
        public final double y;
        public final double z;
        public final float yaw;
        public final float pitch;
        public final byte flags;

        public Sample(int tick, int dim, double x, double y, double z, float yaw, float pitch, int flags) {
            this.tick = tick;
            this.dim = (byte) dim;
            this.x = x;
            this.y = y;
            this.z = z;
            this.yaw = yaw;
            this.pitch = pitch;
            this.flags = (byte) flags;
        }
    }

    public static final class Event {
        public final int tick;
        public final long ms;
        public final String type;
        public final String key;
        public final String value;
        public final String extra;

        public Event(int tick, long ms, String type, String key, String value, String extra) {
            this.tick = tick;
            this.ms = ms;
            this.type = type;
            this.key = key;
            this.value = value;
            this.extra = extra;
        }

        public double num() {
            try {
                return Double.parseDouble(value);
            } catch (NumberFormatException e) {
                return 0.0D;
            }
        }
    }

    public String id;
    public long seed;
    public String level = "";
    /** 走った人(書き出しのときに使う) */
    public String runner = "";
    /** 他の人の記録を読み込んだもの(練習の記録には出さない) */
    public boolean imported;
    /** 新しいワールドで始めたか(練習の記録の「通しのみ」。古い記録は null) */
    public Boolean fresh;
    /** 遊んだワールドのフォルダ(入り直したら同じ記録の続きにするため)と、最後に記録したときのワールドの時間 */
    public String world = "";
    public long worldTime = -1;
    public long startMs;
    public long endMs;
    public int ticks;
    /** スプリットのキー → tick (記録順) */
    public final Map<String, Integer> splits = new LinkedHashMap<>();
    /** 読み込んだとき、または記録中のみ */
    public List<Sample> track = new ArrayList<>();
    public List<Event> events = new ArrayList<>();

    /** 一番遅いスプリット(定義順で最後) */
    public String lastSplit() {
        String best = null;
        for (String k : splits.keySet()) {
            if (best == null || Splits.order(k) > Splits.order(best)) {
                best = k;
            }
        }
        return best;
    }

    /** 時刻順に並べたスプリット(先頭に start=0) */
    public List<Map.Entry<String, Integer>> orderedSplits() {
        List<Map.Entry<String, Integer>> out = new ArrayList<>();
        out.add(new java.util.AbstractMap.SimpleEntry<>("start", 0));
        List<Map.Entry<String, Integer>> rest = new ArrayList<>(splits.entrySet());
        rest.sort((a, b) -> Integer.compare(a.getValue(), b.getValue()));
        out.addAll(rest);
        return out;
    }

    /** ある tick の位置(二分探索)。なければ null */
    public Sample sampleAt(int tick) {
        List<Sample> t = track;
        if (t.isEmpty()) {
            return null;
        }
        int lo = 0;
        int hi = t.size() - 1;
        while (lo < hi) {
            int mid = (lo + hi + 1) >>> 1;
            if (t.get(mid).tick <= tick) {
                lo = mid;
            } else {
                hi = mid - 1;
            }
        }
        return t.get(lo);
    }

    public static String time(int ticks) {
        int cs = ticks * 5; // 1tick = 5 センチ秒
        int m = cs / 6000;
        int s = (cs / 100) % 60;
        int c = cs % 100;
        return String.format(java.util.Locale.ROOT, "%d:%02d.%02d", m, s, c);
    }
}
