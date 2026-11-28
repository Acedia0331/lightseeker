package dev.acedia.mcsrpractice.seed.world;

import dev.acedia.mcsrpractice.Lang;
import com.google.gson.*;

import dev.acedia.mcsrpractice.seed.*;
import dev.acedia.mcsrpractice.seed.search.*;

import java.io.*;
import java.nio.file.*;
import java.util.*;

/**
 * まだ遊んでいない・予約されていないシードから選ぶ。予約(ワールドを作った)と、実際に入ったこと(遊んだ)を別々に記録する。
 * 遊んだシードは条件ごとの記録(used)のほかに、次元ごとに条件をまたいで覚える(played_all)。
 * 条件を変えても、一度遊んだオーバーワールド(ネザー・エンド)のシードはもう選ばない
 */
public final class SeedProvider {
    public static final class Reservation {
        public final String token;
        public final SeedValues seeds;
        public final FilterSet filter;
        private final Map<String, Long> selected;
        private final JsonObject assistPlan;

        Reservation(String t, SeedValues s, FilterSet f, Map<String, Long> selected, JsonObject assist) {
            assistPlan = assist;
            token = t;
            seeds = s;
            filter = f;
            this.selected = selected;
        }

        public JsonObject json() {
            JsonObject j = new JsonObject();
            j.addProperty("token", token);
            j.addProperty("filter_id", filter.id);
            j.addProperty("filter_name", filter.name);
            j.addProperty("filter_hash", filter.fingerprint);
            j.add("filter", filter.json);
            j.add("seeds", seeds.json());
            if (assistPlan != null) j.add("generation_assist", assistPlan);
            return j;
        }
    }

    private final SeedPicker picker;
    private final Path file;
    private JsonObject state;
    private final Random random = new Random();

    public SeedProvider(SeedPicker p, Path f) throws IOException {
        picker = p;
        file = f;
        state = Files.exists(f) ? SeedFiles.read(f) : new JsonObject();
        if (!state.has("used")) state.add("used", new JsonObject());
        if (!state.has("reserved")) state.add("reserved", new JsonObject());
        if (!state.has("played_all")) {
            // までの条件ごとの記録から作る(1つのシードの条件なら3つの次元とも遊んだことにする)
            JsonObject all = new JsonObject();
            for (SeedDimension d : SeedDimension.values()) all.add(d.id, new JsonArray());
            for (Map.Entry<String, JsonElement> e : state.getAsJsonObject("used").entrySet())
                for (JsonElement v : e.getValue().getAsJsonArray()) addPlayed(all, e.getKey(), v.getAsLong());
            state.add("played_all", all);
        }
    }

    /** 条件の記録のキー(指紋:single / 指紋:次元)と、遊んだシードを、次元ごとの記録に足す */
    private static void addPlayed(JsonObject all, String key, long seed) {
        String dim = key.substring(key.lastIndexOf(':') + 1);
        for (SeedDimension d : SeedDimension.values())
            if (dim.equals("single") || dim.equals(d.id)) {
                if (!all.has(d.id)) all.add(d.id, new JsonArray());
                JsonArray a = all.getAsJsonArray(d.id);
                boolean has = false;
                for (JsonElement x : a) has |= x.getAsLong() == seed;
                if (!has) a.add(seed);
            }
    }

    /** 条件をまたいで、この次元で遊んだシード(1つのシードの条件はオーバーワールドで見る) */
    private Set<Long> playedAll(SeedDimension d) {
        Set<Long> s = new HashSet<>();
        JsonObject all = state.getAsJsonObject("played_all");
        String id = (d == null ? SeedDimension.OVERWORLD : d).id;
        if (all.has(id)) for (JsonElement e : all.getAsJsonArray(id)) s.add(e.getAsLong());
        return s;
    }

    /** 確認済みのシードだけから選ぶ。全部遊んだら最初から(CLI・テスト用の元の動き) */
    public synchronized Reservation reserve(FilterSet filter) throws IOException {
        return reserve(filter, false, true);
    }

    /**
     * まだ遊んでいない・予約されていないシードを1つ選んで予約する。
     *
     * @param unverified ワールドを作らないと確かめられない条件のシード(ready=false)も選ぶ。
     *                   確認済みのものがあればそちらを先に使う。合わなかったものは作った後の確認でプールから消える
     * @param repeat     全部遊んだときに、遊んだ記録を消して最初から選び直す
     */
    public synchronized Reservation reserve(FilterSet filter, boolean unverified, boolean repeat)
            throws IOException {
        JsonObject before = SeedFiles.copy(state);
        try {
            Map<String, Long> chosen = new LinkedHashMap<>();
            Map<SeedDimension, Long> values = new EnumMap<>(SeedDimension.class);
            String token = UUID.randomUUID().toString();
            if (filter.mode.equals("single")) {
                long seed = choose(filter, null, chosen, unverified, repeat);
                for (SeedDimension d : SeedDimension.values()) values.put(d, seed);
            } else
                for (SeedDimension d : SeedDimension.values())
                    values.put(d, choose(filter, d, chosen, unverified, repeat));
            JsonObject selected = new JsonObject();
            for (Map.Entry<String, Long> e : chosen.entrySet())
                selected.addProperty(e.getKey(), Long.toString(e.getValue()));
            JsonObject assistPlan = dev.acedia.mcsrpractice.seed.assist.GenerationAssist.reserved(picker, filter,
                    new SeedValues(values.get(SeedDimension.OVERWORLD), values.get(SeedDimension.NETHER), values.get(SeedDimension.END)));
            state.getAsJsonObject("reserved").add(token, selected);
            SeedFiles.atomic(file, state);
            return new Reservation(
                    token,
                    new SeedValues(
                            values.get(SeedDimension.OVERWORLD),
                            values.get(SeedDimension.NETHER),
                            values.get(SeedDimension.END)),
                    filter,
                    chosen,
                    assistPlan);
        } catch (IOException | RuntimeException e) {
            state = before;
            throw e;
        }
    }

    /** まだ遊んでいない・予約されていないシードの数 {確認済み, ワールドを作って確かめるもの} */
    public synchronized int[] available(FilterSet f, SeedDimension d) throws IOException {
        String key = key(f, d);
        Set<Long> used = used(key), busy = busy(key);
        used.addAll(playedAll(d));
        int[] n = new int[2];
        for (JsonObject row : picker.pool(f, d).list()) {
            long seed = row.get("seed").getAsLong();
            if (used.contains(seed) || busy.contains(seed)) continue;
            n[row.get("ready").getAsBoolean() ? 0 : 1]++;
        }
        return n;
    }

    private static String key(FilterSet f, SeedDimension d) {
        return f.fingerprint + ":" + (d == null ? "single" : d.id);
    }

    private Set<Long> used(String key) {
        Set<Long> used = new HashSet<>();
        JsonObject usedJson = state.getAsJsonObject("used");
        if (usedJson.has(key))
            for (JsonElement e : usedJson.getAsJsonArray(key)) used.add(e.getAsLong());
        return used;
    }

    private Set<Long> busy(String key) {
        Set<Long> busy = new HashSet<>();
        for (Map.Entry<String, JsonElement> e : state.getAsJsonObject("reserved").entrySet()) {
            JsonObject r = e.getValue().getAsJsonObject();
            if (r.has(key)) busy.add(r.get(key).getAsLong());
        }
        return busy;
    }

    private long choose(
            FilterSet f, SeedDimension d, Map<String, Long> chosen, boolean unverified, boolean repeat)
            throws IOException {
        String key = key(f, d);
        Set<Long> used = used(key), busy = busy(key);
        used.addAll(playedAll(d)); // ほかの条件で遊んだシードも選ばない
        List<Long> ready = new ArrayList<>(), later = new ArrayList<>(), eligible = new ArrayList<>();
        boolean unplayedExists = false;
        for (JsonObject row : picker.pool(f, d).list()) {
            long seed = row.get("seed").getAsLong();
            boolean isReady = row.get("ready").getAsBoolean();
            if (!isReady && !unverified) continue;
            unplayedExists |= !used.contains(seed);
            if (busy.contains(seed)) continue;
            eligible.add(seed);
            if (used.contains(seed)) continue;
            (isReady ? ready : later).add(seed);
        }
        if (repeat && ready.isEmpty() && later.isEmpty() && !eligible.isEmpty() && !unplayedExists) {
            state.getAsJsonObject("used").add(key, new JsonArray());
            ready.addAll(eligible);
        }
        List<Long> from = !ready.isEmpty() ? ready : later;
        if (from.isEmpty())
            throw new IllegalStateException(
                    Lang.t("遊べるシードがありません")
                            + (d == null ? "" : "(" + d.id + ")")
                            + (unverified ? "" : Lang.t("(確かめ済みのものがまだありません)")));
        long seed = from.get(random.nextInt(from.size()));
        chosen.put(key, seed);
        return seed;
    }

    public synchronized void cancel(String token) throws IOException {
        state.getAsJsonObject("reserved").remove(token);
        SeedFiles.atomic(file, state);
    }

    public synchronized void played(String token) throws IOException {
        JsonElement element = state.getAsJsonObject("reserved").remove(token);
        if (element == null) return;
        JsonObject used = state.getAsJsonObject("used");
        for (Map.Entry<String, JsonElement> e : element.getAsJsonObject().entrySet()) {
            if (!used.has(e.getKey())) used.add(e.getKey(), new JsonArray());
            used.getAsJsonArray(e.getKey()).add(e.getValue());
            addPlayed(state.getAsJsonObject("played_all"), e.getKey(), e.getValue().getAsLong());
        }
        SeedFiles.atomic(file, state);
    }
}
