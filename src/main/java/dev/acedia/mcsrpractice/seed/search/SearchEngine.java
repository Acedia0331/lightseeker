package dev.acedia.mcsrpractice.seed.search;

import com.google.gson.*;

import dev.acedia.mcsrpractice.seed.*;
import dev.acedia.mcsrpractice.seed.filter.*;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

/** 描画を止めない探索。完了した連続区間だけをチェックポイントに残し、再開で飛ばさない。 */
public final class SearchEngine {
    public final FilterSet filter;
    public final SeedDimension dimension;
    private final SeedPool pool;
    private final Path checkpoint;
    private final int threads;
    private final long limit, randomSeed;
    private final List<Long> imported;
    private long next, frontier;
    private final TreeSet<Long> done = new TreeSet<>();
    private volatile boolean stopping;
    private volatile Throwable failure;
    private final AtomicLong examined = new AtomicLong(), found = new AtomicLong();
    private final List<Future<?>> futures = new ArrayList<>();
    private final ExecutorService executor;
    private final long started = System.nanoTime();
    private SeedStatistics statistics;
    private volatile SearchAttempt attempt;
    public void attachAttempt(SearchAttempt attempt) { this.attempt = attempt; }
    private long reportedN,reportedFound,completedN,completedFound,reportedAt=started;
    private final AtomicInteger remainingWorkers=new AtomicInteger();
    public synchronized void attachStatistics(SeedStatistics statistics) {
        if(!futures.isEmpty())throw new IllegalStateException("開始後の統計接続");this.statistics=statistics;
    }
    private synchronized void reportStatistics(boolean flush) {
        if(statistics==null)return;long now=System.nanoTime(),n=completedN,f=completedFound;
        statistics.searched(filter,dimension,n-reportedN,f-reportedFound,now-reportedAt,threads);
        reportedN=n;reportedFound=f;reportedAt=now;if(flush)statistics.flush();
    }

    public SearchEngine(
            FilterSet f,
            SeedDimension d,
            SeedPool p,
            Path state,
            int threads,
            long limit,
            long randomSeed,
            List<Long> imported,
            boolean resume)
            throws IOException {
        filter = f;
        dimension = d;
        pool = p;
        checkpoint = state;
        this.threads = Math.max(1, Math.min(threads, 64));
        this.limit = imported == null ? limit : Math.min(limit, imported.size());
        this.randomSeed = randomSeed;
        this.imported = imported;
        if (this.limit < 0) throw new IllegalArgumentException("探索件数は0以上");
        if (resume && Files.exists(state)) {
            JsonObject j = SeedFiles.read(state);
            if (!f.fingerprint.equals(j.get("filter_hash").getAsString())
                    || j.get("random_seed").getAsLong() != randomSeed
                    || !sourceHash().equals(j.get("source_hash").getAsString()))
                throw new IllegalArgumentException("条件・入力・乱数種がチェックポイントと違います");
            next = frontier = j.get("cursor").getAsLong();
        }
        executor =
                Executors.newFixedThreadPool(
                        this.threads,
                        r -> {
                            Thread t = new Thread(r, "mcsr-seed-search");
                            t.setDaemon(true);
                            t.setPriority(Thread.MIN_PRIORITY);
                            return t;
                        });
    }

    private String sourceFingerprint;

    private String sourceHash() {
        if (imported == null) return "random";
        if (sourceFingerprint != null) return sourceFingerprint;
        try {
            java.security.MessageDigest digest = java.security.MessageDigest.getInstance("SHA-256");
            java.nio.ByteBuffer buffer = java.nio.ByteBuffer.allocate(8);
            for (long seed : imported) {
                buffer.clear();
                buffer.putLong(seed);
                digest.update(buffer.array());
            }
            StringBuilder hash = new StringBuilder();
            for (byte b : digest.digest()) hash.append(String.format("%02x", b & 255));
            sourceFingerprint = hash.toString();
            return sourceFingerprint;
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    public synchronized void start() {
        if (!futures.isEmpty()) throw new IllegalStateException("探索は既に開始しています");
        remainingWorkers.set(threads);
        for (int i = 0; i < threads; i++) futures.add(executor.submit(this::worker));
        executor.shutdown();
    }

    private synchronized long claim() {
        return stopping || next >= limit ? -1 : next++;
    }

    private void worker() {
        try {
            long i;
            while ((i = claim()) >= 0) {
                long seed = imported == null ? seedAt(randomSeed, i) : imported.get((int) i);
                EvaluationContext context = new EvaluationContext(SeedValues.single(seed));
                JsonObject m = new JsonObject();
                Decision r = filter.evaluate(context, 1, dimension, m);
                if (r != Decision.FAIL) r = filter.evaluate(context, 2, dimension, m);
                if (r == Decision.FAIL && attempt != null) attempt.record(dimension, m);
                if (r != Decision.FAIL) {
                    // 候補は全部「確かめ待ち」で入れる。スポーンの正確な位置・チェストの中身などは、
                    // BackgroundVerifier が裏のワールドで確かめてから「確かめ済み」にする
                    pool.add(seed, m, false, false);
                    found.incrementAndGet();
                }
                examined.incrementAndGet();
                complete(i, r != Decision.FAIL);
            }
        } catch (Throwable t) {
            failure = t;
            stopping = true;
        } finally {
            try {
                save();
            } catch (IOException e) {
                failure = e;
                stopping = true;
            }
            if(remainingWorkers.decrementAndGet()==0)reportStatistics(true);
        }
    }

    private synchronized void complete(long i, boolean accepted) throws IOException {
        completedN++; if(accepted)completedFound++;
        done.add(i);
        while (done.remove(frontier)) frontier++;
        if (frontier % 256 == 0) { save(); reportStatistics(true); }
    }

    public synchronized void save() throws IOException {
        JsonObject j = new JsonObject();
        j.addProperty("schema", 1);
        j.addProperty("filter_hash", filter.fingerprint);
        j.addProperty("random_seed", Long.toString(randomSeed));
        j.addProperty("source_hash", sourceHash());
        j.addProperty("cursor", frontier);
        SeedFiles.atomic(checkpoint, j);
    }

    /** 64ビット全体を重複なく列挙する全単射。下位48ビット専用の最適化はまだ使わない。 */
    public static long seedAt(long root, long index) {
        long z = root + 0x9E3779B97F4A7C15L * (index + 1);
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    public void stop() {
        stopping = true;
    }

    public boolean isRunning() {
        return !executor.isTerminated() && !futures.isEmpty();
    }

    public void await() throws Exception {
        for (Future<?> f : futures) f.get();
        // 仕事が終わっても、スレッドの片付けが終わるまでは isRunning が true のまま。続けて次を始めるときのために待つ
        executor.awaitTermination(30, TimeUnit.SECONDS);
        if (failure != null) throw new IllegalStateException("探索中に失敗しました", failure);
    }

    public JsonObject progress() {
        JsonObject j = new JsonObject();
        j.addProperty("running", isRunning());
        j.addProperty("examined", examined.get());
        j.addProperty("found", found.get());
        j.addProperty(
                "per_second",
                examined.get() / Math.max(0.001, (System.nanoTime() - started) / 1e9));
        synchronized (this) {
            j.addProperty("resume_cursor", frontier);
        }
        if (failure != null) j.addProperty("error", failure.toString());
        return j;
    }

    public static List<Long> importSeeds(Path file) throws IOException {
        LinkedHashSet<Long> seeds = new LinkedHashSet<>();
        try (BufferedReader r =
                Files.newBufferedReader(file, java.nio.charset.StandardCharsets.UTF_8)) {
            String line;
            int n = 0;
            while ((line = r.readLine()) != null) {
                n++;
                line = line.trim();
                if (line.isEmpty() || line.startsWith("#")) continue;
                try {
                    seeds.add(Long.parseLong(line));
                } catch (NumberFormatException e) {
                    throw new IOException("シード一覧の" + n + "行目が64ビット整数ではありません", e);
                }
            }
        }
        return new ArrayList<>(seeds);
    }
}
