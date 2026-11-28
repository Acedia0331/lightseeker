package dev.acedia.mcsrpractice.seed;

import dev.acedia.mcsrpractice.Lang;
import com.google.gson.*;

import dev.acedia.mcsrpractice.seed.filter.*;
import dev.acedia.mcsrpractice.seed.search.*;
import dev.acedia.mcsrpractice.seed.world.*;

import java.io.*;
import java.nio.file.*;
import java.util.*;

/**
 * シード機能の入口(画面・CLI・テスト共通)。MinecraftClient の初期化を必要としない。
 *
 * <pre>
 * 組み替えた考え方:
 *   今の条件  … filters/current.json。画面で直接いじる1つの条件。「探して遊ぶ」はこれを使う
 *   保存した条件 … filters/&lt;id&gt;.json(最初から入っている4つもここ)。読み込むと今の条件に写す
 *   ためたシード … pools/&lt;条件の中身の hash 先頭16桁&gt;[.&lt;次元&gt;].jsonl
 *                 条件の名前やファイルではなく中身で決まるので、同じ中身なら今の条件でも保存した条件でも共通
 *   探索の続き  … search-&lt;hash 先頭16桁&gt;[.&lt;次元&gt;].json
 * 0.13 のプール(ファイル名に条件の id が入っていたもの)は、最初の起動で消す(store-version)。
 * </pre>
 */
public final class SeedPicker {
    public static final String CURRENT = "current";
    private static volatile SeedPicker game;
    public final Path directory;
    public final SeedProvider provider;
    public final SeedStatistics statistics;
    public final SeedEstimateService estimates;
    private final Map<String, SeedPool> pools = new HashMap<>();
    private volatile SearchEngine search;

    public SeedPicker(Path directory) throws IOException {
        this.directory = directory.toAbsolutePath().normalize();
        Files.createDirectories(this.directory.resolve("filters"));
        Files.createDirectories(this.directory.resolve("pools"));
        provider = new SeedProvider(this, this.directory.resolve("play-state.json"));
        statistics = new SeedStatistics(this.directory);
        estimates = new SeedEstimateService(this);
    }

    public static SeedPicker game() {
        try {
            if (game == null)
                synchronized (SeedPicker.class) {
                    if (game == null) {
                        SeedPicker p =
                                new SeedPicker(
                                        net.fabricmc.loader.api.FabricLoader.getInstance()
                                                .getConfigDir()
                                                .resolve("mcsrpractice/seedpicker"));
                        game = p;
                    }
                }
            return game;
        } catch (IOException e) {
            throw new IllegalStateException(Lang.t("シードの保存先を開けません: %s", e.getMessage()), e);
        }
    }

    // ------------------------------------------------------------ 条件

    /** 保存した条件の id(今の条件は入れない) */
    public List<String> listFilters() throws IOException {
        List<String> ids = new ArrayList<>();
        try (DirectoryStream<Path> stream =
                Files.newDirectoryStream(directory.resolve("filters"), "*.json")) {
            for (Path p : stream) {
                String id = p.getFileName().toString().replaceFirst("\\.json$", "");
                if (!id.equals(CURRENT)) ids.add(id);
            }
        }
        Collections.sort(ids);
        return ids;
    }

    public FilterSet load(String id) throws IOException {
        return new FilterSet(
                id,
                SeedFiles.read(directory.resolve("filters").resolve(SeedFiles.id(id) + ".json")));
    }

    public synchronized void saveFilter(String id, JsonObject json) throws IOException {
        FilterSet f = new FilterSet(id, json);
        SeedFiles.atomic(directory.resolve("filters").resolve(f.id + ".json"), f.json);
    }


    /** 今の条件(無ければ「条件なし」で作る) */
    public synchronized FilterSet current() throws IOException {
        Path p = directory.resolve("filters").resolve(CURRENT + ".json");
        if (!Files.exists(p)) {
            JsonObject j = new JsonObject();
            j.addProperty("mode", "single");
            saveFilter(CURRENT, j);
        }
        return load(CURRENT);
    }

    public void saveCurrent(JsonObject json) throws IOException {
        JsonObject j = SeedFiles.copy(json);
        j.remove("name");
        saveFilter(CURRENT, j);
    }

    // ------------------------------------------------------------ ためたシード

    private static String key(FilterSet f, SeedDimension d) {
        return f.fingerprint.substring(0, 16) + (d == null ? "" : "." + d.id);
    }

    public synchronized SeedPool pool(FilterSet f, SeedDimension d) throws IOException {
        if (f.mode.equals("split") && d == null)
            throw new IllegalArgumentException(Lang.t("次元ごとに別のシードを使う場合は、次元を指定してください。"));
        String filename = key(f, d) + ".jsonl";
        SeedPool p = pools.get(filename);
        if (p == null) {
            p = new SeedPool(directory.resolve("pools").resolve(filename), f.fingerprint);
            pools.put(filename, p);
        }
        return p;
    }

    // ------------------------------------------------------------ 探索

    /** CLI 用(保存した条件の id で探す) */
    public synchronized SearchEngine startSearch(
            String id, SeedDimension d, int threads, long limit, long randomSeed, Path source, boolean resume)
            throws IOException {
        return startSearch(load(id), d, threads, limit, randomSeed, source, resume);
    }

    public synchronized SearchEngine startSearch(
            FilterSet f, SeedDimension d, int threads, long limit, long randomSeed, Path source, boolean resume)
            throws IOException {
        if (search != null && search.isRunning())
            throw new IllegalStateException(Lang.t("別のシードを探索中です。終わってからもう一度試してください。"));
        if (f.mode.equals("split") && d == null)
            throw new IllegalArgumentException(Lang.t("次元ごとに別のシードを使う場合は、次元を選んでください。"));
        if (f.mode.equals("single") && d != null)
            throw new IllegalArgumentException(Lang.t("1つのシードを使う場合は、次元を選べません。"));
        estimates.cancel();
        if (source == null) randomSeed = searchRoot(f, d, randomSeed);
        search =
                new SearchEngine(
                        f,
                        d,
                        pool(f, d),
                        directory.resolve("search-" + key(f, d) + ".json"),
                        threads,
                        limit,
                        randomSeed,
                        source == null ? null : SearchEngine.importSeeds(source),
                        resume);
        search.attachStatistics(statistics);
        search.start();
        return search;
    }

    /**
     * 探すシードの並びの元。設定の乱数種と、条件の中身・次元から作るので、条件ごとに違う並びを調べる
     * (は条件が変わっても同じ並びを最初から調べたので、オーバーワールドの条件が同じだと同じシードがまた見つかった)
     */
    /** 設定の乱数種が 0(初期値)なら、PC ごとの乱数にして保存する。 まではどの PC でも 0 で、同じ並びを調べていた */
    public static long ensureRandomSeed() {
        if (dev.acedia.mcsrpractice.config.PracticeConfig.seedPickerRandomSeed == 0L) {
            long r = 0L;
            while (r == 0L) r = new java.security.SecureRandom().nextLong();
            dev.acedia.mcsrpractice.config.PracticeConfig.seedPickerRandomSeed = r;
            dev.acedia.mcsrpractice.config.PracticeConfig.save();
        }
        return dev.acedia.mcsrpractice.config.PracticeConfig.seedPickerRandomSeed;
    }

    public static long searchRoot(FilterSet f, SeedDimension d, long randomSeed) {
        long h = 1125899906842597L;
        String s = f.fingerprint + (d == null ? "" : ":" + d.id);
        for (int i = 0; i < s.length(); i++) h = 31 * h + s.charAt(i);
        return dev.acedia.mcsrpractice.seed.search.SearchEngine.seedAt(randomSeed, h);
    }


    /** 動いている(または最後に動いた)探索。無ければ null */
    public synchronized SearchEngine search() {
        return search;
    }

    public boolean searching() {
        return search != null && search.isRunning();
    }

    public synchronized void stopSearch() {
        if (search != null) search.stop();
    }

    public synchronized JsonObject progress() {
        return search == null ? new JsonObject() : search.progress();
    }
}
