package dev.acedia.mcsrpractice.seed.verify;

import com.google.gson.JsonObject;

import dev.acedia.mcsrpractice.seed.*;
import dev.acedia.mcsrpractice.seed.filter.*;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;

/**
 * 探す段階で、候補のシードを裏のワールドで確かめる。
 *
 * <p>探索(SearchEngine)は、構造物の位置・型・バイオームなど速く分かる条件で候補を見つけて、プールに「確かめ待ち」で入れる。
 * ここでは決めた数だけ同時に、画面に出さないワールド(HeadlessWorld)をそのシードで作り、本物の生成器で必要な範囲だけ生成して、
 * チェストの中身・構造物の形・溶岩・化石・スポーンの位置まで含めて全部の条件を確かめる。
 * 合えばプールで「確かめ済み」に、合わなければプールから消す。遊ぶのは確かめ済みだけ(ワールドを作ってからの作り直しはしない)。
 *
 * <ul>
 *   <li>同時に作るワールドの数(worlds)だけスレッドがあり、それぞれが裏のワールドのサーバースレッドになる。
 *       同時に作っても結果は変わらない(SharedGeneration)。地形などの生成は、専用のスレッド(GenerationThreads)で行う
 *   <li>ゲームのワールドに入っている間は止まる(gate)。ゲームを重くしないため。
 *       新しくワールドを作るときは、確かめている途中のものが終わるまで待つ(awaitIdle)
 *   <li>確かめたワールドは消す
 * </ul>
 */
public final class BackgroundVerifier {
    /** 動いてよいか(クライアントが「ワールドに入っていない」を入れる)。CLI では常に true */
    public static volatile BooleanSupplier gate = () -> true;

    private static final Object LOCK = new Object();
    /** 試験・CLI 用に別の保存先を使うとき(null = ゲームの保存先) */
    private static volatile SeedPicker picker;
    /** 同時に作るワールドの数と、生成に使うスレッドの数(設定) */
    public static volatile IntSupplier worlds = dev.acedia.mcsrpractice.config.PracticeConfig::seedWorlds;
    public static volatile IntSupplier threads = dev.acedia.mcsrpractice.config.PracticeConfig::seedThreads;
    /** 今あるスレッドの数。番号が worlds 以上のスレッドは休む */
    private static int started;
    private static FilterSet filter;
    private static SeedDimension dimension;
    /** 確かめている途中のシード(ほかのスレッドが同じものを取らないように) */
    private static final Set<Long> running = new HashSet<>();
    private static volatile long epoch;
    private static volatile dev.acedia.mcsrpractice.seed.search.SearchAttempt attempt;
    public static void attachAttempt(dev.acedia.mcsrpractice.seed.search.SearchAttempt a) { attempt = a; }
    // 進み具合(画面に出す)
    private static int checked, passed;
    private static long lastNanos, totalNanos;
    private static String error;

    private BackgroundVerifier() {}


    private static SeedPicker picker() {
        SeedPicker p = picker;
        return p != null ? p : SeedPicker.game();
    }

    /** この条件のプールの「確かめ待ち」を確かめていく(条件が変われば切り替える) */
    public static void want(FilterSet f, SeedDimension d) {
        synchronized (LOCK) {
            boolean same = filter != null && filter.fingerprint.equals(f.fingerprint) && dimension == d;
            if (!same) {
                epoch++;
                checked = 0;
                passed = 0;
                totalNanos = 0;
                error = null;
            }
            filter = f;
            dimension = d;
            for (int n = worlds.getAsInt(); started < n; started++) {
                int number = started;
                Thread thread = new Thread(() -> loop(number), "mcsr-seed-verify-" + number);
                thread.setDaemon(true);
                thread.setPriority(Thread.MIN_PRIORITY);
                thread.start();
            }
            if (!same) LOCK.notifyAll(); // 毎 tick 呼ばれるので、変わったときだけ起こす
        }
    }

    /** やめる(確かめている途中のものは、次の区切りでやめて「確かめ待ち」に戻る) */
    public static void stop() {
        synchronized (LOCK) {
            epoch++;
            filter = null;
            dimension = null;
            attempt = null;
        }
    }

    /** 確かめている途中のものが全部終わるまで待つ(新しいワールドを作る前に) */
    public static void awaitIdle(long millis) {
        long until = System.currentTimeMillis() + millis;
        synchronized (LOCK) {
            while (!running.isEmpty()) {
                long left = until - System.currentTimeMillis();
                if (left <= 0) return;
                try {
                    LOCK.wait(left);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return;
                }
            }
        }
    }


    /** {確かめた数, 合った数}、1つにかかった平均(秒)、止まった理由 */
    public static JsonObject progress() {
        synchronized (LOCK) {
            JsonObject j = new JsonObject();
            j.addProperty("active", filter != null);
            j.addProperty("busy", !running.isEmpty());
            j.addProperty("checked", checked);
            j.addProperty("passed", passed);
            if (checked > 0) j.addProperty("seconds_each", totalNanos / 1e9 / checked);
            if (error != null) j.addProperty("error", error);
            return j;
        }
    }

    // ------------------------------------------------------------

    private static boolean cleaned;

    /** 前に起動したときに消しきれなかった裏のワールドを、最初の1回だけ消す(ほかのスレッドは終わるまで待つ) */
    private static synchronized void clean() {
        if (cleaned) return;
        cleaned = true;
        try {
            deleteTree(picker().directory.resolve("verify-worlds"));
        } catch (RuntimeException ignored) {
        }
    }

    private static void loop(int number) {
        clean();
        while (true) {
            FilterSet f;
            SeedDimension d;
            long seed;
            long requestEpoch;
            dev.acedia.mcsrpractice.seed.search.SearchAttempt requestAttempt;
            synchronized (LOCK) {
                f = filter;
                d = dimension;
            }
            List<Long> waiting = Collections.emptyList();
            if (f != null && number < worlds.getAsInt() && gate.getAsBoolean()) {
                try {
                    waiting = unverified(f, d);
                } catch (Exception e) {
                    setError(e);
                }
            }
            if (waiting.isEmpty()) {
                synchronized (LOCK) {
                    try {
                        LOCK.wait(200); // 新しい候補が来ていないか見に行く間隔
                    } catch (InterruptedException e) {
                        return;
                    }
                }
                continue;
            }
            synchronized (LOCK) {
                // 待っている間に止められた・ワールドに入ったなら、始めない
                if (filter != f || dimension != d || !gate.getAsBoolean()) continue;
                Long next = null;
                for (Long s : waiting)
                    if (!running.contains(s)) {
                        next = s;
                        break;
                    }
                if (next == null) { // 残りは全部、ほかのスレッドが確かめている
                    try {
                        LOCK.wait(100);
                    } catch (InterruptedException e) {
                        return;
                    }
                    continue;
                }
                seed = next;
                running.add(seed);
                requestEpoch = epoch;
                requestAttempt = attempt;
            }
            long t0 = System.nanoTime();
            boolean pass = false, done = false;
            GenerationThreads generation = null;
            try {
                generation = GenerationThreads.acquire(threads.getAsInt());
                // 選んだ直後に、ほかのスレッドが確かめ終えていることがある
                if (!unverified(f, d).contains(seed)) throw new java.util.concurrent.CancellationException("already verified");
                VerificationEnvironment.use(generation.executor);
                VerificationCancel.begin(() -> epoch != requestEpoch);
                pass = verify(f, d, seed, requestAttempt);
                done = true;
            } catch (java.util.concurrent.CancellationException cancelled) {
                // Keep the pending candidate; cancellation is not a failed seed.
            } catch (Throwable t) {
                done = true;
                setError(t);
                // 確かめられなかったものは外す(同じシードで何度も止まらないように)
                try {
                    picker().pool(f, d).remove(seed);
                } catch (Exception ignored) {
                }
            } finally {
                VerificationCancel.end();
                VerificationEnvironment.use(null);
                if (generation != null) generation.release();
                long nanos = System.nanoTime() - t0;
                boolean count;
                int sharing;
                synchronized (LOCK) {
                    sharing = running.size();
                    running.remove(seed);
                    count = done && epoch == requestEpoch;
                    if (count && filter == f) {
                        checked++;
                        if (pass) passed++;
                        lastNanos = nanos;
                        totalNanos += nanos;
                    }
                    LOCK.notifyAll();
                }
                // ファイルに書くので、ほかのスレッドを待たせないように外で。見込み時間の計算に使うので、同時に確かめている分だけ割る
                if (count) picker().statistics.verified(f, d, pass, nanos / sharing);
            }
        }
    }

    /** プールの中で、まだ確かめていないシード(古いものから) */
    private static List<Long> unverified(FilterSet f, SeedDimension d) throws IOException {
        List<Long> r = new ArrayList<>();
        for (JsonObject row : picker().pool(f, d).list())
            if (!row.get("ready").getAsBoolean()) r.add(row.get("seed").getAsLong());
        return r;
    }

    /** 1つ確かめてプールに書く。合えば true */
    private static boolean verify(FilterSet f, SeedDimension d, long seed, dev.acedia.mcsrpractice.seed.search.SearchAttempt requestAttempt) throws Exception {
        VerificationCancel.check();
        SeedPicker picker = picker();
        SeedValues seeds = SeedValues.single(seed);
        Path dir = picker.directory.resolve("verify-worlds");
        String name = "v-" + Long.toUnsignedString(seed, 36) + "-" + Long.toHexString(System.nanoTime());
        JsonObject measured = new JsonObject();
        Decision r = null;
        JsonObject plan = dev.acedia.mcsrpractice.seed.assist.GenerationAssist.prepare(f, seeds, d);
        if (dev.acedia.mcsrpractice.seed.assist.GenerationAssist.needsNatural(plan)) {
            // Apply rampart choices and removals already, but add no ravines, lava lakes or chest seeds in this first world.
            try (HeadlessWorld natural = HeadlessWorld.open(dir, name, seeds, false, plan)) {
                r = SeedVerification.evaluate(natural, f, seeds, d, measured);
                if (r == Decision.PASS) plan.addProperty("natural_conditions_satisfied", true);
                else plan = dev.acedia.mcsrpractice.seed.assist.GenerationAssist.activate(plan, natural, seeds);
            } finally {
                GenerationEvidence.release(seed); deleteTree(dir.resolve(name));
            }
            if (r != Decision.PASS && dev.acedia.mcsrpractice.seed.assist.GenerationAssist.added(plan)) {
                r = null; measured = new JsonObject();
            }
        }
        if (r == null) {
            try {
                try (HeadlessWorld w = HeadlessWorld.open(dir, name, seeds, false, plan)) {
                    r = SeedVerification.evaluate(w, f, seeds, d, measured);
                }
            } finally {
                GenerationEvidence.release(seed);
                deleteTree(dir.resolve(name));
            }
        }
        if (plan != null) measured.add("generation_assist", plan);
        if (r == Decision.DEFER) {
            // 本物のワールドでも決めきれなかった(探す範囲の外など)。遊べるとは言えないので外す
            measured.addProperty("undecided", true);
            r = Decision.FAIL;
        }
        // 次元ごとに別のシード: そのシードの、その次元だけを確かめる(ほかの次元は別のシード)
        VerificationCancel.check();
        if (r == Decision.FAIL && requestAttempt != null) requestAttempt.record(d, measured);
        SeedVerification.updatePool(picker, f, seeds, d, r, measured);
        return r == Decision.PASS;
    }

    private static void setError(Throwable t) {
        synchronized (LOCK) {
            error = t.toString();
        }
        org.apache.logging.log4j.LogManager.getLogger("MCSR SeedPicker").warn("候補を確かめられませんでした", t);
    }

    private static void deleteTree(Path p) {
        if (!Files.exists(p)) return;
        try (java.util.stream.Stream<Path> s = Files.walk(p)) {
            List<Path> all = new ArrayList<>();
            s.forEach(all::add);
            Collections.reverse(all);
            for (Path x : all) Files.deleteIfExists(x);
        } catch (IOException ignored) {
            // 消せなかったものは次に起動したときにまとめて消す(SeedPicker)
        }
    }
}
