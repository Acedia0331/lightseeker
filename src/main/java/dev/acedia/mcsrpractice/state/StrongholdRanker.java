package dev.acedia.mcsrpractice.state;

import java.util.HashSet;
import java.util.Set;

/**
 * Ninjabrain Bot の「1投目の1位候補」を近似する。
 *
 * <pre>
 * - 候補点: 各チャンクの (16x+8, 16z+8)  (Ninjabrain の 1.19 未満の設定)
 * - 尤度: 角度誤差の正規分布 (σ = ボート測量の標準偏差、Ninjabrain の既定 0.0007°)
 * - 事前分布: 原点からの距離がリングの範囲(中心 32*(4+6i) チャンク ±40、要塞の位置ずらし ±7)に入るか。
 *   リング内は距離が一様 → 面積あたりの密度は 1/r、リングごとの要塞数で重み付け
 * </pre>
 * 本物の Ninjabrain は事前分布がもっと細かいので、確率はあくまで目安。
 */
public final class StrongholdRanker {
    private static final int[] RING_COUNT = {3, 6, 10, 15, 21, 28, 36, 9};
    private static final double RING_HALF = 40.0D + 7.0D + 0.5D;
    public static final int CHUNK_OFFSET = 8;

    private StrongholdRanker() {
    }

    /** Minecraft の yaw (南 = 0、西 = 90) で、(x,z) から (tx,tz) を向く角度 */
    public static double yawTo(double x, double z, double tx, double tz) {
        return -Math.toDegrees(Math.atan2(tx - x, tz - z));
    }

    /** -180..180 に丸めた角度差 */
    public static double wrap(double d) {
        d %= 360.0D;
        if (d < -180.0D) {
            d += 360.0D;
        }
        if (d > 180.0D) {
            d -= 360.0D;
        }
        return d;
    }

    static double prior(int cx, int cz) {
        double px = cx * 16 + CHUNK_OFFSET;
        double pz = cz * 16 + CHUNK_OFFSET;
        double r = Math.sqrt(px * px + pz * pz) / 16.0D;
        double w = 0.0D;
        for (int i = 0; i < RING_COUNT.length; i++) {
            double c = 32.0D * (4 + 6 * i);
            if (Math.abs(r - c) <= RING_HALF) {
                w += RING_COUNT[i];
            }
        }
        return r > 0 ? w / r : 0.0D;
    }

    /** 投げた位置から見た方向 yaw の近くにあるチャンク(±1チャンクの帯) */
    public static long[] candidates(double x, double z, double yaw, double maxDist) {
        double dx = -Math.sin(Math.toRadians(yaw));
        double dz = Math.cos(Math.toRadians(yaw));
        Set<Long> set = new HashSet<>();
        for (double t = 0; t <= maxDist; t += 8.0D) {
            int cx = (int) Math.floor((x + dx * t) / 16.0D);
            int cz = (int) Math.floor((z + dz * t) / 16.0D);
            for (int i = -1; i <= 1; i++) {
                for (int j = -1; j <= 1; j++) {
                    set.add(pack(cx + i, cz + j));
                }
            }
        }
        long[] out = new long[set.size()];
        int k = 0;
        for (Long l : set) {
            out[k++] = l;
        }
        return out;
    }

    public static long pack(int cx, int cz) {
        return ((long) cx << 32) | (cz & 0xFFFFFFFFL);
    }

    public static int unpackX(long p) {
        return (int) (p >> 32);
    }

    public static int unpackZ(long p) {
        return (int) p;
    }

    /** 1位のチャンクと、その事後確率 */
    public static final class Top {
        public final long chunk;
        public final double probability;
        public final double distance;

        Top(long chunk, double probability, double distance) {
            this.chunk = chunk;
            this.probability = probability;
            this.distance = distance;
        }
    }

    public static Top top(long[] cands, double x, double z, double yaw, double sigma) {
        double best = -1.0D;
        long bestC = 0L;
        double sum = 0.0D;
        double inv = 1.0D / (2.0D * sigma * sigma);
        for (long c : cands) {
            int cx = unpackX(c);
            int cz = unpackZ(c);
            double w = prior(cx, cz);
            if (w <= 0) {
                continue;
            }
            double px = cx * 16 + CHUNK_OFFSET;
            double pz = cz * 16 + CHUNK_OFFSET;
            double e = wrap(yaw - yawTo(x, z, px, pz));
            double p = w * Math.exp(-e * e * inv);
            sum += p;
            if (p > best) {
                best = p;
                bestC = c;
            }
        }
        if (best <= 0) {
            return null;
        }
        double px = unpackX(bestC) * 16 + CHUNK_OFFSET - x;
        double pz = unpackZ(bestC) * 16 + CHUNK_OFFSET - z;
        return new Top(bestC, best / sum, Math.sqrt(px * px + pz * pz));
    }

    /**
     * 測った角度 = 本当の角度 + bias + u (u は幅 width の一様分布) のとき、1位が正しい割合
     */
    public static double hitRate(long[] cands, double x, double z, double trueYaw, double bias, double width,
                                 double sigma, long trueChunk, int samples) {
        int hit = 0;
        for (int i = 0; i < samples; i++) {
            double u = width * ((i + 0.5D) / samples - 0.5D);
            Top t = top(cands, x, z, trueYaw + bias + u, sigma);
            if (t != null && t.chunk == trueChunk) {
                hit++;
            }
        }
        return hit / (double) samples;
    }

    // ---------------------------------------------------------------- 要塞の特定率
    // Ninjabrain Bot と同じ考え方(角度の誤差を正規分布、要塞のできやすさを事前分布)で、lightseeker 用に書いたもの。
    // 出す値 = 測った角度が本当の角度ちょうどだったとき(正しく測ったとき)の、本当の要塞のチャンクの事後確率。
    // Ninjabrain Bot が一覧の1行目に出す % と同じ意味(〜184 は「誤差が乗ったとき1位が当たる割合」で、低めに出ていた)。

    /** リング i の要塞が最初に置かれる距離の幅(中心 ±40 チャンク。ChunkGenerator の (random - 0.5) × 32 × 2.5) */
    private static final double RING_SPREAD = 40.0D;
    /** バイオームに合わせて動かす範囲(locateBiome の半径 112 ブロック = ±7 チャンクの正方形) */
    private static final int SNAP = 7;

    /**
     * 要塞のできやすさ。最初に置かれる場所はリングの中で距離が一様(面積あたり 1/r)。
     * そこからバイオームに合わせて ±7 チャンクの正方形のどこかへ動くので、その正方形で平均する
     * (リングの端に近いチャンクほど、できにくくなる)
     */
    static double snappedPrior(int cx, int cz) {
        double sum = 0.0D;
        for (int i = -SNAP; i <= SNAP; i++) {
            for (int j = -SNAP; j <= SNAP; j++) {
                double px = (cx + i) + 0.5D;
                double pz = (cz + j) + 0.5D;
                double r = Math.sqrt(px * px + pz * pz);
                for (int k = 0; k < RING_COUNT.length; k++) {
                    if (Math.abs(r - 32.0D * (4 + 6 * k)) <= RING_SPREAD) {
                        sum += RING_COUNT[k] / r;
                    }
                }
            }
        }
        return sum / ((2 * SNAP + 1) * (2 * SNAP + 1));
    }

    /**
     * (x,z) から一番近い要塞までの距離の上限(ブロック)。
     * リング i の要塞は RING_COUNT[i] 個が等しい角度で並び、半径は中心 32*(4+6i) チャンク ±RING_HALF。
     * どの向きにいても、角度の差が π/個数 以内の要塞が1つはあるので、そのリングの一番近い要塞は
     * sqrt(R² + r² − 2Rr·cos(π/個数)) より近い(r はリングの内側と外側のうち遠くなる方)。全リングで一番小さい値
     */
    static double nearestBound(double x, double z) {
        double rr = Math.sqrt(x * x + z * z);
        double bound = Double.MAX_VALUE;
        for (int i = 0; i < RING_COUNT.length; i++) {
            double c = 32.0D * (4 + 6 * i);
            double cos = Math.cos(Math.PI / RING_COUNT[i]);
            double worst = 0.0D;
            for (double r : new double[]{(c - RING_HALF) * 16.0D, (c + RING_HALF) * 16.0D}) {
                worst = Math.max(worst, Math.sqrt(Math.max(0.0D, rr * rr + r * r - 2.0D * rr * r * cos)));
            }
            bound = Math.min(bound, worst);
        }
        return bound + 128.0D; // バイオームに合わせて動かす分(半径 112)とチャンクの丸め
    }

    /** 線の左右に何チャンクまで候補にするか(σ が大きいと広く) */
    private static int band(double sigma) {
        return Math.min(8, 1 + (int) Math.ceil(3000.0D * Math.tan(Math.toRadians(4.0D * sigma)) / 16.0D));
    }

    /** 投げた位置から見た方向 yaw の近くにあるチャンク(左右 band チャンクの帯) */
    public static long[] candidates(double x, double z, double yaw, double maxDist, int band) {
        double dx = -Math.sin(Math.toRadians(yaw));
        double dz = Math.cos(Math.toRadians(yaw));
        Set<Long> set = new HashSet<>();
        for (double t = 0; t <= maxDist; t += 8.0D) {
            int cx = (int) Math.floor((x + dx * t) / 16.0D);
            int cz = (int) Math.floor((z + dz * t) / 16.0D);
            for (int i = -band; i <= band; i++) {
                for (int j = -band; j <= band; j++) {
                    set.add(pack(cx + i, cz + j));
                }
            }
        }
        long[] out = new long[set.size()];
        int k = 0;
        for (Long l : set) {
            out[k++] = l;
        }
        return out;
    }

    /** 候補ごとの log(事前分布) と、(ox,oz) から見た角度。事前分布が 0 の候補は除く */
    private static final class Prepared {
        final long[] chunk;
        final double[] logPrior;
        final double[] angle;
        final int trueIndex;

        Prepared(long[] cands, double ox, double oz, long trueChunk) {
            double far = nearestBound(ox, oz);
            int n = 0;
            long[] c = new long[cands.length];
            double[] lp = new double[cands.length];
            double[] a = new double[cands.length];
            int ti = -1;
            for (long cand : cands) {
                double w = snappedPrior(unpackX(cand), unpackZ(cand));
                if (w <= 0) {
                    continue;
                }
                // アイは投げた場所から一番近い要塞を向くので、一番近い要塞になりえないほど遠い候補は外す
                double dx = unpackX(cand) * 16 + CHUNK_OFFSET - ox;
                double dz = unpackZ(cand) * 16 + CHUNK_OFFSET - oz;
                if (cand != trueChunk && dx * dx + dz * dz > far * far) {
                    continue;
                }
                c[n] = cand;
                lp[n] = Math.log(w);
                a[n] = yawTo(ox, oz, unpackX(cand) * 16 + CHUNK_OFFSET, unpackZ(cand) * 16 + CHUNK_OFFSET);
                if (cand == trueChunk) {
                    ti = n;
                }
                n++;
            }
            chunk = java.util.Arrays.copyOf(c, n);
            logPrior = java.util.Arrays.copyOf(lp, n);
            angle = java.util.Arrays.copyOf(a, n);
            trueIndex = ti;
        }
    }

    /**
     * 1本の線: (ox,oz) で測る。測った角度は trueYaw(投げた後に動いたなら、投げた位置から要塞への角度)。
     * そのときの trueChunk の事後確率
     */
    public static double certainty1(double ox, double oz, double trueYaw, double sigma, long trueChunk) {
        Prepared p = new Prepared(candidates(ox, oz, trueYaw, 6000.0D, band(sigma)), ox, oz, trueChunk);
        if (p.trueIndex < 0) {
            return 0.0D;
        }
        double inv = 1.0D / (2.0D * sigma * sigma);
        double[] score = new double[p.chunk.length];
        for (int i = 0; i < score.length; i++) {
            double e = wrap(trueYaw - p.angle[i]);
            score[i] = p.logPrior[i] - e * e * inv;
        }
        return share(score, p.trueIndex);
    }

    /**
     * 2本の線: 1本目は (o1x,o1z) で測った角度 yaw1、2本目は (o2x,o2z) で測った角度 yaw2。そのときの trueChunk の事後確率
     */
    public static double certainty2(double o1x, double o1z, double yaw1, double sigma1,
                                    double o2x, double o2z, double yaw2, double sigma2, long trueChunk) {
        Prepared p = new Prepared(candidates(o1x, o1z, yaw1, 6000.0D, band(sigma1)), o1x, o1z, trueChunk);
        if (p.trueIndex < 0) {
            return 0.0D;
        }
        double inv1 = 1.0D / (2.0D * sigma1 * sigma1);
        double inv2 = 1.0D / (2.0D * sigma2 * sigma2);
        double[] score = new double[p.chunk.length];
        for (int i = 0; i < score.length; i++) {
            double a2 = yawTo(o2x, o2z, unpackX(p.chunk[i]) * 16 + CHUNK_OFFSET, unpackZ(p.chunk[i]) * 16 + CHUNK_OFFSET);
            double e1 = wrap(yaw1 - p.angle[i]);
            double e2 = wrap(yaw2 - a2);
            score[i] = p.logPrior[i] - e1 * e1 * inv1 - e2 * e2 * inv2;
        }
        return share(score, p.trueIndex);
    }

    /** log の重みから、index の割合 */
    private static double share(double[] score, int index) {
        double max = Double.NEGATIVE_INFINITY;
        for (double v : score) {
            max = Math.max(max, v);
        }
        double sum = 0.0D;
        for (double v : score) {
            sum += Math.exp(v - max);
        }
        return Math.exp(score[index] - max) / sum;
    }
}
