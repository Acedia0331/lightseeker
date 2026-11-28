package dev.acedia.mcsrpractice.seed.verify;

import com.google.gson.JsonObject;

import dev.acedia.mcsrpractice.seed.*;
import dev.acedia.mcsrpractice.seed.filter.*;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.function.BooleanSupplier;

/**
 * 探す段階で、候補のシードを裏のワールドで確かめる。
 *
 * <p>探索(SearchEngine)は、構造物の位置・型・バイオームなど速く分かる条件で候補を見つけて、プールに「確かめ待ち」で入れる。
 * ここでは1つずつ、画面に出さないワールド(HeadlessWorld)をそのシードで作り、本物の生成器で必要な範囲だけ生成して、
 * チェストの中身・構造物の形・溶岩・化石・スポーンの位置まで含めて全部の条件を確かめる。
 * 合えばプールで「確かめ済み」に、合わなければプールから消す。遊ぶのは確かめ済みだけ(ワールドを作ってからの作り直しはしない)。
 *
 * <ul>
 *   <li>スレッドは1本。このスレッドが裏のワールドのサーバースレッドになる
 *   <li>ゲームのワールドに入っている間は止まる(gate)。1.16.1 の生成は一部の状態をワールドの間で共有しているので、
 *       遊んでいるワールドの生成と同時に動かさない。新しくワールドを作るときは、確かめている途中のものが終わるまで待つ(awaitIdle)
 *   <li>確かめたワールドは消す
 * </ul>
 */
public final class BackgroundVerifier {
    /** 動いてよいか(クライアントが「ワールドに入っていない」を入れる)。CLI では常に true */
    public static volatile BooleanSupplier gate = () -> true;

    private static final Object LOCK = new Object();
    /** 試験・CLI 用に別の保存先を使うとき(null = ゲームの保存先) */
    private static volatile SeedPicker picker;
    private static Thread thread;
    private static FilterSet filter;
    private static SeedDimension dimension;
    private static boolean busy;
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
            if (thread == null) {
                thread = new Thread(BackgroundVerifier::loop, "mcsr-seed-verify");
                thread.setDaemon(true);
                thread.setPriority(Thread.MIN_PRIORITY);
                thread.start();
            }
            LOCK.notifyAll();
        }
    }

    /** やめる(確かめている途中の1つは最後まで確かめる) */
    public static void stop() {
        synchronized (LOCK) {
            epoch++;
            filter = null;
            dimension = null;
            attempt = null;
        }
    }

    /** 確かめている途中の1つが終わるまで待つ(新しいワールドを作る前に) */
    public static void awaitIdle(long millis) {
        long until = System.currentTimeMillis() + millis;
        synchronized (LOCK) {
            while (busy) {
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
            j.addProperty("busy", busy);
            j.addProperty("checked", checked);
            j.addProperty("passed", passed);
            if (checked > 0) j.addProperty("seconds_each", totalNanos / 1e9 / checked);
            if (error != null) j.addProperty("error", error);
            return j;
        }
    }

    // ------------------------------------------------------------

    private static void loop() {
        // 前に起動したときに消しきれなかった裏のワールド
        try {
            deleteTree(picker().directory.resolve("verify-worlds"));
        } catch (RuntimeException ignored) {
        }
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
            Long next = null;
            if (f != null && gate.getAsBoolean()) {
                try {
                    next = nextUnverified(f, d);
                } catch (Exception e) {
                    setError(e);
                }
            }
            if (next == null) {
                synchronized (LOCK) {
                    try {
                        LOCK.wait(500);
                    } catch (InterruptedException e) {
                        return;
                    }
                }
                continue;
            }
            seed = next;
            synchronized (LOCK) {
                // 待っている間に止められた・ワールドに入ったなら、始めない
                if (filter != f || !gate.getAsBoolean()) continue;
                busy = true;
                requestEpoch = epoch;
                requestAttempt = attempt;
            }
            long t0 = System.nanoTime();
            boolean pass = false;
            try {
                VerificationCancel.begin(() -> epoch != requestEpoch);
                pass = verify(f, d, seed, requestAttempt);
            } catch (java.util.concurrent.CancellationException cancelled) {
                // Keep the pending candidate; cancellation is not a failed seed.
            } catch (Throwable t) {
                setError(t);
                // 確かめられなかったものは外す(同じシードで何度も止まらないように)
                try {
                    picker().pool(f, d).remove(seed);
                } catch (Exception ignored) {
                }
            } finally {
                VerificationCancel.end();
                if (epoch == requestEpoch) picker().statistics.verified(f, d, pass, System.nanoTime()-t0);
                synchronized (LOCK) {
                    busy = false;
                    if (filter == f && epoch == requestEpoch) {
                        checked++;
                        if (pass) passed++;
                        lastNanos = System.nanoTime() - t0;
                        totalNanos += lastNanos;
                    }
                    LOCK.notifyAll();
                }
            }
        }
    }

    /** プールの中で、まだ確かめていないシード(古いものから) */
    private static Long nextUnverified(FilterSet f, SeedDimension d) throws IOException {
        for (JsonObject row : picker().pool(f, d).list())
            if (!row.get("ready").getAsBoolean()) return row.get("seed").getAsLong();
        return null;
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
