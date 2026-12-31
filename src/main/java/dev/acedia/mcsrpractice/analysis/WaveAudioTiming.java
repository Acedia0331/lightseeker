package dev.acedia.mcsrpractice.analysis;

/** Real-time intervals used by GameSpeed's client float timer and rounded server millisecond timer. */
final class WaveAudioTiming {
    private WaveAudioTiming() {}

    static long clientTickNanos(float factor) {
        return Math.round((double) (50.0F / factor) * 1_000_000.0D);
    }

    static long serverTickNanos(float factor) {
        return Math.round(50.0F / factor) * 1_000_000L;
    }

    static long inputCenter(long windowStart, long clientTick, long period) {
        long remaining = windowStart - clientTick;
        long steps = remaining <= 0 ? 0 : 1 + (remaining - 1) / period;
        return clientTick + steps * period - period / 2;
    }

    /** 狙う瞬間がとっくに過ぎたタイミングか。サーバーは tick ごとに出し直すので、動いている間はこうならない */
    static boolean expired(long windowNanos, long now, long period) {
        return windowNanos != 0L && now - windowNanos > period * 2 + 500_000_000L;
    }

    static boolean withinInputWindow(int offsetMs, long period) {
        double halfMs = period / 2_000_000.0D;
        return offsetMs > -halfMs && offsetMs <= halfMs;
    }
}
