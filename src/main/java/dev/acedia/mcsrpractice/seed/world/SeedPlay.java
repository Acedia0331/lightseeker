package dev.acedia.mcsrpractice.seed.world;

import dev.acedia.mcsrpractice.Lang;
import dev.acedia.mcsrpractice.seed.verify.BackgroundVerifier;
import com.google.gson.JsonObject;

import dev.acedia.mcsrpractice.config.PracticeConfig;
import dev.acedia.mcsrpractice.seed.*;
import dev.acedia.mcsrpractice.seed.search.SearchEngine;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.SaveLevelScreen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.resource.DataPackSettings;
import net.minecraft.server.MinecraftServer;
import net.minecraft.text.TranslatableText;
import net.minecraft.util.FileNameUtil;
import net.minecraft.util.WorldSavePath;
import net.minecraft.util.registry.RegistryTracker;
import net.minecraft.world.Difficulty;
import net.minecraft.world.GameMode;
import net.minecraft.world.GameRules;
import net.minecraft.world.gen.GeneratorOptions;
import net.minecraft.world.level.LevelInfo;
import net.minecraft.world.level.storage.LevelStorage;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * 「探して遊ぶ」。今の条件に合うシードを見つけて、そのシードでワールドを作って入る。
 *
 * <pre>
 * 流れ(tick ごとに1歩ずつ進める):
 *   探す   … まだ遊んでいないシードがためてあればそれを使う。無ければ今の条件で探し始め、見つかるまで待つ
 *            (次元ごとに別のシードの条件は、足りない次元から順に探す)
 *   作る   … シードを予約して、そのシードで新しいワールドを作る(サバイバル・難易度は設定・コマンドなし)
 *   確かめる … ワールドを作った直後に、本物の地形で条件をもう一度確かめる(SeedVerification)。
 *            チェストの中身・廃要塞の形・溶岩などは、ここで初めて分かる
 *   入る   … 合っていればそのまま遊ぶ。合わなかったら、そのワールドを出て消し、次のシードで「探す」に戻る
 *   出る   … この流れで入ったワールドを出てタイトル画面に戻ったら、「シードを探す」のカードを開く
 *   先に探す … この流れで入ったワールドで遊んでいる間、次に遊ぶ条件(SeedPlayOptions.prepare 済み)のシードを、
 *            ワールドを作らずに分かる条件だけで 1 スレッド・低い優先度で探しておく。確かめ待ちが
 *            backlogPause 個たまったら休む。裏のワールドでの確かめ(BackgroundVerifier)は、今まで通りワールドの外だけ
 * 合わなかったワールドは、この流れで作ったもの(フォルダ名を覚えている・記録が FAIL)だけを消す。
 * </pre>
 */
public final class SeedPlay {
    public enum Step { IDLE, SEARCHING, JOINING }

    private static Step step = Step.IDLE;
    private static FilterSet filter;
    /** 作ったが条件に合わなかったワールドの数 */
    private static int misses;
    private static dev.acedia.mcsrpractice.seed.search.SearchAttempt attempt;
    private static boolean timeout;
    /** 止まったときの理由など(画面に出す) */
    private static String note;
    /** この流れで始めた探索か(やめるときに止める) */
    private static boolean ownSearch;
    private static String worldDir;
    /** ワールドを作っている間の予約。作れなかったときに返す(作れたらサーバーの後始末が返す) */
    private static String reservationToken;
    private static int joinTicks;
    /** 消すワールドのフォルダ名と、消そうとした回数 */
    private static final List<String> doomed = new ArrayList<>();
    /** 消せなかった回数(ワールドごと)。100 回を超えたらあきらめて知らせる */
    private static final Map<String, Integer> deleteTries = new HashMap<>();
    /** この流れで入ったワールドで遊んでいる(出てタイトル画面に戻ったら、カードを開く) */
    private static boolean backToCard;

    private SeedPlay() {}

    public static boolean active() {
        return step != Step.IDLE;
    }

    public static Step step() {
        return step;
    }

    /** 今探している次元(カスタムのとき。バニラ・探していないときは null)。 */
    private static volatile SeedDimension searchingDimension;

    public static SeedDimension searchingDimension() {
        return step == Step.SEARCHING ? searchingDimension : null;
    }


    public static int misses() {
        return misses;
    }

    public static boolean timedOut() { return timeout; }

    public static String note() {
        return note;
    }

    /** 探している間に、ほかのワールドを作り始めたか(サーバーのスレッドから書く) */
    private static volatile boolean otherWorld;

    /** ワールドを作り始めた(サーバーのスレッド)。探している途中なら、次の tick でやめる */
    public static void worldCreating() {
        otherWorld = true;
    }

    /** 画面のボタン。ワールドの外からだけ */
    public static void start(MinecraftClient mc) {
        if (active()) return;
        cancelReservation();
        if (mc.world != null || mc.getServer() != null)
            throw new IllegalStateException(Lang.t("ワールドを出てから押してください。"));
        try {
            FilterSet base = SeedPicker.game().current();
            // 遊んでいる間に先に探していた条件があれば、それを使う(ランダムで選ぶ所も同じにして、ためた候補を使えるように)
            filter = nextFilter != null && base.json.toString().equals(nextBase) ? nextFilter
                    : SeedPlayOptions.prepare(base, java.util.concurrent.ThreadLocalRandom.current());
            nextFilter = null;
            nextBase = null;
            if (prefetchEngine != null && prefetchEngine.isRunning()) prefetchEngine.stop(); // 止まったら、設定のスレッド数で続きから探す
            SeedPicker.game().estimates.cancel();
        } catch (Exception e) {
            note = Lang.t("条件を読み込めませんでした: %s", e.getMessage());
            return;
        }
        misses = 0;
        backToCard = false;
        attempt = new dev.acedia.mcsrpractice.seed.search.SearchAttempt();
        timeout = false;
        note = null;
        ownSearch = false;
        otherWorld = false;
        step = Step.SEARCHING;
    }

    /** キー「次のシードで遊ぶ」。ワールドにいればそこを出てから */
    public static void next(MinecraftClient mc) {
        if (active()) return;
        if (mc.world != null) leave(mc);
        start(mc);
        openCard(mc);
    }

    public static void cancel() {
        if (ownSearch) SeedPicker.game().stopSearch();
        BackgroundVerifier.stop();
        cancelReservation();
        ownSearch = false;
        step = Step.IDLE;
    }

    /** ワールドを作っている途中でやめた・作れなかったときに、選んだシードを返す */
    private static void cancelReservation() {
        String token = reservationToken;
        reservationToken = null;
        if (token == null) return;
        try {
            SeedPicker.game().provider.cancel(token);
        } catch (Exception e) {
            org.apache.logging.log4j.LogManager.getLogger("MCSR SeedPicker").warn("予約の解放に失敗", e);
        }
    }

    // ---- もう一度プレイする(練習の記録)

    private static long replaySeed;
    private static JsonObject replayRecord;
    private static boolean replayPending;
    private static int replayWait;

    /**
     * 記録したランと同じシードの新しいワールドを作る。record = そのワールドのシードの記録(SeedPicker の次元ごとのシード・交易の並びなど。
     * バニラなら null)。ワールドにいればそこを出てから作る
     */
    public static void replay(MinecraftClient mc, long seed, JsonObject record) {
        replay(mc, seed, record, null);
    }

    private static String replayName;

    /** 区間練習の区切り(フォルダ名に入れる) */

    private static String replayKey;

    /**
     * 区間の練習: 同じシードの新しいワールドに、記録したランの区切りの時点(RunSections)を戻して始める。
     * name = ワールドの名前に入れる区切りの名前
     */
    /**
     * 作るワールドの名前の日時。日本語は「11/28 14:30」、英語は「Nov 28 14:30」(月日の順が国で違うので月を英語で)
     */
    public static String when() {
        LocalDateTime now = LocalDateTime.now();
        return Lang.japanese() ? now.format(DateTimeFormatter.ofPattern("M/d H:mm"))
                : now.format(DateTimeFormatter.ofPattern("MMM d H:mm", java.util.Locale.ENGLISH));
    }

    /** 作るワールドのフォルダ名の日時。英数字だけで、並べると日付順 */
    public static String stamp() {
        return LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmm"));
    }

    public static void practiceSection(MinecraftClient mc, long seed, JsonObject record, String runId, String key, String name) {
        if (active()) return;
        if (!dev.acedia.mcsrpractice.record.RunSections.prepare(runId, key)) {
            fail(Lang.t("区間の記録を読み込めませんでした"));
            return;
        }
        replay(mc, seed, record, name);
        replayKey = key;
    }

    private static void replay(MinecraftClient mc, long seed, JsonObject record, String sectionName) {
        if (active()) return;
        if (sectionName == null) dev.acedia.mcsrpractice.record.RunSections.cancel();
        replayName = sectionName;
        replayKey = null;
        replaySeed = seed;
        replayRecord = record == null ? null : new com.google.gson.JsonParser().parse(record.toString()).getAsJsonObject();
        replayPending = true;
        replayWait = 0;
        if (mc.world != null) leave(mc);
    }

    private static void replayTick(MinecraftClient mc) {
        if (!replayPending || mc.world != null || mc.getServer() != null || mc.currentScreen instanceof SaveLevelScreen) return;
        if (++replayWait < 2) return;
        replayPending = false;
        try {
            Path saves = mc.getLevelStorage().getSavesDirectory();
            String dir = FileNameUtil.getNextUniqueName(saves,
                    replayName != null ? "lightseeker-segment-" + (replayKey != null ? replayKey : "run") + "-" + stamp() : "lightseeker-replay-" + stamp(), "");
            if (replayName != null) dev.acedia.mcsrpractice.record.RunSections.target(dir);
            SeedValues seeds = SeedValues.single(replaySeed);
            if (replayRecord != null) {
                JsonObject j = replayRecord;
                seeds = SeedValues.read(j.getAsJsonObject("seeds"));
                // 前に遊んだシードなので、探した分の予約は持たない(入ったときの処理は、開き直したワールドと同じにする)
                j.remove("token");
                j.addProperty("played", true);
                Files.createDirectories(saves.resolve(dir));
                SeedFiles.atomic(saves.resolve(dir).resolve(WorldSeeds.FILE), j);
            }
            String name = replayName != null ? Lang.t("区間練習 %s %s", replayName, when()) : Lang.t("もう一度プレイ %s", when());
            LevelInfo info = new LevelInfo(name, GameMode.SURVIVAL, false, difficulty(), false,
                    new GameRules(), DataPackSettings.SAFE_MODE);
            GeneratorOptions options = SeedCreation.options(GeneratorOptions.getDefaultOptions(), seeds);
            mc.method_29607(dir, info, RegistryTracker.create(), options);
        } catch (Exception e) {
            dev.acedia.mcsrpractice.record.RunSections.cancel();
            fail(Lang.t("ワールドを作れませんでした: %s", e.getMessage()));
        }
    }

    /** MinecraftClient.tick の最後から */
    public static void tick(MinecraftClient mc) {
        deleteDoomed(mc);
        replayTick(mc);
        // 保存して終わる → セーブ中の画面 → タイトル画面、の順に出るので、タイトル画面になってから開く
        if (backToCard && mc.world == null && mc.getServer() == null && mc.currentScreen instanceof TitleScreen) {
            backToCard = false;
            openCard(mc);
        }
        if (step == Step.SEARCHING) searching(mc);
        else if (step == Step.JOINING) joining(mc);
        prefetch(mc);
    }

    // ------------------------------------------------------------ 遊んでいる間に先に探す

    /** 次に遊ぶ条件(選ぶ所を決めたもの)と、その元にした今の条件の中身 */
    private static FilterSet nextFilter;
    private static String nextBase;
    /** 先に探している探索。null = 探していない */
    private static SearchEngine prefetchEngine;
    /** 先に探すのが失敗した(このワールドの間はもう試さない) */
    private static boolean prefetchFailed;
    private static int prefetchTicks;
    /** ゲームを重くしないよう、1 スレッドだけで探す(探索のスレッドは優先度が低い) */
    private static final int PREFETCH_THREADS = 1;

    private static void prefetch(MinecraftClient mc) {
        boolean playing = step == Step.IDLE && backToCard && mc.world != null && mc.getServer() != null;
        SeedPicker p = SeedPicker.game();
        if (!playing) {
            if (prefetchEngine != null && step == Step.IDLE) {
                if (prefetchEngine.isRunning()) prefetchEngine.stop();
                prefetchEngine = null;
            }
            prefetchFailed = false;
            return;
        }
        if (prefetchFailed || ++prefetchTicks < 20) return; // 1 秒ごと
        prefetchTicks = 0;
        try {
            FilterSet base = p.current();
            String key = base.json.toString();
            if (nextFilter == null || !key.equals(nextBase)) {
                if (prefetchEngine != null && prefetchEngine.isRunning()) prefetchEngine.stop();
                nextFilter = SeedPlayOptions.prepare(base, java.util.concurrent.ThreadLocalRandom.current());
                nextBase = key;
            }
            SeedDimension[] d = prefetchNeed(p, nextFilter);
            if (p.searching()) {
                SearchEngine s = p.search();
                if (s == prefetchEngine && (d == null || s.dimension != d[0])) s.stop(); // たまった・次の次元へ
                return; // ほかの探索の途中ならそのまま
            }
            prefetchEngine = null;
            if (d == null) return;
            try {
                prefetchEngine = p.startSearch(nextFilter, d[0], PREFETCH_THREADS, Long.MAX_VALUE,
                        SeedPicker.ensureRandomSeed(), null, true);
            } catch (IllegalArgumentException resumeMismatch) {
                prefetchEngine = p.startSearch(nextFilter, d[0], PREFETCH_THREADS, Long.MAX_VALUE,
                        SeedPicker.ensureRandomSeed(), null, false);
            }
        } catch (Exception e) {
            prefetchFailed = true;
            org.apache.logging.log4j.LogManager.getLogger("MCSR SeedPicker").warn("遊んでいる間の探索に失敗", e);
        }
    }

    /** 先に探す次元。遊べる(確かめ済みの)シードが無く、確かめ待ちもたまっていない次元。どれも足りていれば null */
    private static SeedDimension[] prefetchNeed(SeedPicker p, FilterSet f) throws java.io.IOException {
        if (!"split".equals(f.mode)) return short_(p.provider.available(f, null)) ? new SeedDimension[] {null} : null;
        for (SeedDimension d : SeedDimension.values())
            if (short_(p.provider.available(f, d))) return new SeedDimension[] {d};
        return null;
    }

    private static boolean short_(int[] n) {
        return n[0] == 0 && n[1] < backlogPause();
    }

    // ------------------------------------------------------------ 探す

    /** 確かめ待ちがこれだけたまったら探すのを休み、これより減ったら探しなおす(確かめる方に CPU を回す) */
    private static int backlogPause() {
        return Math.max(8, PracticeConfig.seedWorlds() * 2); // 同時に確かめる数の 2 回分
    }

    private static int backlogResume() {
        return backlogPause() / 2;
    }

    /**
     * 探す → 候補を裏のワールドで確かめる(BackgroundVerifier)→ 確かめ済みが揃ったらワールドを作る。
     * 作ったワールドは確かめ済みなので、作ってから確かめて作り直すことはしない
     */
    private static void searching(MinecraftClient mc) {
        if (mc.world != null || mc.getServer() != null) {
            cancel();
            note = Lang.t("ほかのワールドに入ったので、探すのをやめました");
            return;
        }
        if (otherWorld) {
            cancel();
            note = Lang.t("ほかのワールドを作り始めたので、探すのをやめました");
            return;
        }
        SeedPicker p = SeedPicker.game();
        try {
            SeedDimension[] need = need(p);
            if (need == null) {
                if (ownSearch) p.stopSearch();
                ownSearch = false;
                BackgroundVerifier.stop();
                BackgroundVerifier.awaitIdle(60_000L);
                create(mc, p.provider.reserve(filter, false, false));
                return;
            }
            SeedDimension d = need[0];
            searchingDimension = d;
            boolean paused = mc.isPaused();
            if (attempt.tick(d, !paused && BackgroundVerifier.gate.getAsBoolean())) {
                // Recheck ready immediately before stopping; a completed seed wins the deadline race.
                if (p.provider.available(filter, d)[0] > 0) return;
                String why = attempt.message(d);
                p.stopSearch(); BackgroundVerifier.stop(); p.estimates.cancel(); ownSearch = false; step = Step.IDLE;
                timeout = true; note = why; return;
            }
            if (paused) { p.stopSearch(); BackgroundVerifier.stop(); return; }
            BackgroundVerifier.want(filter, d);
            BackgroundVerifier.attachAttempt(attempt);
            int backlog = p.provider.available(filter, d)[1];
            SearchEngine s = p.search();
            if (p.searching()) {
                if (s == prefetchEngine) return; // 遊んでいる間に先に探していたものが止まるのを待つ(止まったら設定のスレッド数で続きから)
                // 同じ条件・同じ次元を探していればそのまま待つ。違うもの(ためておく探索など)なら止めてから始める
                if (!(s.filter.fingerprint.equals(filter.fingerprint) && s.dimension == d)) p.stopSearch();
                else { s.attachAttempt(attempt); if (backlog >= backlogPause()) p.stopSearch(); }
                return;
            }
            if (backlog >= backlogResume()) return; // 確かめ待ちが減るまで待つ
            if (ownSearch && s != null && s.progress().has("error")) {
                fail(Lang.t("探している途中で止まりました: %s", s.progress().get("error").getAsString()));
                return;
            }
            try {
                p.startSearch(filter, d, PracticeConfig.seedPickerThreads, Long.MAX_VALUE,
                        dev.acedia.mcsrpractice.seed.SeedPicker.ensureRandomSeed(), null, true);
            } catch (IllegalArgumentException resumeMismatch) {
                // 前回の続き(search-*.json)が今の設定と合わないときは、最初から探す
                p.startSearch(filter, d, PracticeConfig.seedPickerThreads, Long.MAX_VALUE,
                        dev.acedia.mcsrpractice.seed.SeedPicker.ensureRandomSeed(), null, false);
            }
            p.search().attachAttempt(attempt);
            ownSearch = true;
        } catch (Exception e) {
            fail(e.getMessage());
        }
    }

    /**
     * まだ遊べる(確かめ済みの)シードが足りない次元。そろっていれば null。
     * 1つのシードの条件は {null}(次元を分けずに探す)、次元ごとの条件は足りない次元を1つ。
     */
    private static SeedDimension[] need(SeedPicker p) throws java.io.IOException {
        if (!"split".equals(filter.mode)) return has(p.provider.available(filter, null)) ? null : new SeedDimension[] {null};
        for (SeedDimension d : SeedDimension.values())
            if (!has(p.provider.available(filter, d))) return new SeedDimension[] {d};
        return null;
    }

    private static boolean has(int[] n) {
        return n[0] > 0;
    }

    // ------------------------------------------------------------ 作る

    private static void create(MinecraftClient mc, SeedProvider.Reservation r) {
        reservationToken = r.token;
        try {
            Path saves = mc.getLevelStorage().getSavesDirectory();
            String dir = FileNameUtil.getNextUniqueName(saves, "lightseeker-seed-" + stamp(), "");
            WorldSeeds.write(saves.resolve(dir), r, true); // 確かめ済みのシードだけを使う
            String name = Lang.t("シード練習 %s", when());
            LevelInfo info = new LevelInfo(name, GameMode.SURVIVAL, false, difficulty(), false,
                    new GameRules(), DataPackSettings.SAFE_MODE);
            GeneratorOptions options = SeedCreation.options(GeneratorOptions.getDefaultOptions(), r.seeds);
            worldDir = dir;
            joinTicks = 0;
            step = Step.JOINING;
            mc.method_29607(dir, info, RegistryTracker.create(), options);
        } catch (Exception e) {
            cancelReservation();
            fail(Lang.t("ワールドを作れませんでした: %s", e.getMessage()));
        }
    }

    public static Difficulty difficulty() {
        Difficulty[] all = {Difficulty.PEACEFUL, Difficulty.EASY, Difficulty.NORMAL, Difficulty.HARD};
        return all[Math.max(0, Math.min(3, PracticeConfig.seedPlayDifficulty))];
    }

    /** 作ったのに入れなかった(エラー画面など)とき */
    private static void joining(MinecraftClient mc) {
        if (mc.getServer() != null || mc.world != null) {
            joinTicks = 0;
            return;
        }
        if (++joinTicks > 200) fail(Lang.t("ワールドに入れませんでした"));
    }

    // ------------------------------------------------------------ 入る

    /**
     * ワールドに入った最初の tick(SeedClientLifecycle から)。
     * 合わなかったワールドを出たら true(遊んだことにしない)
     */
    static boolean onJoin(MinecraftClient mc, MinecraftServer server, JsonObject record) {
        boolean mine = step == Step.JOINING && worldDir != null && worldDir.equals(dirName(server));
        if (!mine) return false;
        // ここから先はサーバーが予約を持っている(遊んだら消え、作れなかったら shutdown で返す)
        reservationToken = null;
        String v = record.has("verification") ? record.get("verification").getAsString() : "";
        if ("FAIL".equals(v)) {
            misses++;
            doomed.add(worldDir);
            deleteTries.remove(worldDir);
            worldDir = null;
            leave(mc);
            step = Step.SEARCHING;
            openCard(mc);
            return true;
        }
        step = Step.IDLE;
        worldDir = null;
        backToCard = true;
        if ("ERROR".equals(v))
            note = Lang.t("条件を確かめられませんでした(%s)", record.has("verification_error") ? record.get("verification_error").getAsString() : Lang.t("理由不明"));
        return false;
    }

    private static String dirName(MinecraftServer server) {
        Path p = server.getSavePath(WorldSavePath.ROOT).toAbsolutePath().normalize();
        return p.getFileName() == null ? "" : p.getFileName().toString();
    }

    /** ゲームメニューの「タイトルへ戻る」と同じ順で出る */
    private static void leave(MinecraftClient mc) {
        boolean single = mc.isInSingleplayer();
        mc.world.disconnect();
        if (single) mc.disconnect(new SaveLevelScreen(new TranslatableText("menu.savingLevel")));
        else mc.disconnect();
    }

    private static void openCard(MinecraftClient mc) {
        mc.openScreen(dev.acedia.mcsrpractice.gui.ui.PracticeUi.openCard(new TitleScreen(), "seedplay"));
    }

    /** 合わなかったワールドを消す。サーバーが止まって、ロックが外れてから。この流れで作って FAIL になったものだけ */
    private static void deleteDoomed(MinecraftClient mc) {
        if (doomed.isEmpty() || mc.getServer() != null) return;
        LevelStorage storage = mc.getLevelStorage();
        for (Iterator<String> it = doomed.iterator(); it.hasNext(); ) {
            String dir = it.next();
            try {
                // この流れで作ったフォルダ(saves の直下の lightseeker-seed-…)だけを消す
                Path saves = storage.getSavesDirectory().toAbsolutePath().normalize();
                Path save = saves.resolve(dir).normalize();
                if (!dir.startsWith("lightseeker-seed-") || !save.startsWith(saves) || save.equals(saves)
                        || !saves.equals(save.getParent()) || Files.isSymbolicLink(save)) {
                    it.remove();
                    deleteTries.remove(dir);
                    continue;
                }
                Path record = save.resolve(WorldSeeds.FILE);
                if (!Files.exists(record)
                        || !"FAIL".equals(SeedFiles.read(record).get("verification").getAsString())) {
                    it.remove();
                    deleteTries.remove(dir);
                    continue;
                }
                try (LevelStorage.Session s = storage.createSession(dir)) {
                    s.deleteSessionLock();
                }
                it.remove();
                deleteTries.remove(dir);
            } catch (Exception e) {
                if (deleteTries.merge(dir, 1, Integer::sum) > 100) {
                    it.remove();
                    deleteTries.remove(dir);
                    note = Lang.t("条件に合わなかったワールド「%s」を消せませんでした。いらなければ手で消してください", dir);
                }
            }
        }
    }

    private static void fail(String why) {
        cancel();
        note = why;
    }
}
