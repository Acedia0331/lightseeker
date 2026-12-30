package dev.acedia.mcsrpractice.seed.verify;

import java.util.concurrent.Executor;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.ForkJoinWorkerThread;

/**
 * シードの確認で作る裏のワールドが使う、専用の生成スレッド。同時に作るワールド全部で分け合う。
 *
 * <p>バニラの共有のスレッド(Util、最大 7 本)は、描画のチャンクなどにも使うので借りない。本数は「CPUスレッド数」に合わせる。
 * 本数が変わったら、次のワールドから新しい組を使い、前の組は使っているワールドがなくなったら終わらせる。
 */
final class GenerationThreads {
    private static GenerationThreads current;

    final Executor executor;
    private final ForkJoinPool pool;
    private int users;

    private GenerationThreads(int threads) {
        pool = new ForkJoinPool(threads, p -> {
            ForkJoinWorkerThread t = new ForkJoinWorkerThread(p) {};
            t.setName("mcsr-seed-generation-" + t.getPoolIndex());
            t.setDaemon(true);
            t.setPriority(Thread.MIN_PRIORITY);
            return t;
        }, null, true);
        executor = pool;
    }

    static synchronized GenerationThreads acquire(int threads) {
        if (current == null || current.pool.getParallelism() != threads) current = new GenerationThreads(threads);
        current.users++;
        return current;
    }

    void release() {
        synchronized (GenerationThreads.class) {
            if (--users > 0) return;
            if (current == this) current = null;
            pool.shutdown();
        }
    }
}
