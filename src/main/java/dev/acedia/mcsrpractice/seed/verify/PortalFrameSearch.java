package dev.acedia.mcsrpractice.seed.verify;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 残っている黒曜石を一番うまく使えるポータルの枠を探す(Minecraft のクラスを使わないので単体で試せる)。
 *
 * <p>枠は NetherPortalBlock の合法な内寸 2〜21 × 3〜21 の長方形で、角はいらない。
 * X 向き・Z 向きの両方について、黒曜石が1個でも辺(角を除く)に乗る長方形を全部数え、
 * 足りない黒曜石が一番少ないものを選ぶ。同じなら、今ある黒曜石を多く使うものを選ぶ。
 *
 * <p>「黒曜石が左右の辺に来る位置」からだけ長方形を作ると、上辺・下辺にだけ黒曜石が残る形(横倒しの portal_10 など)を見落とす。
 * 今ある黒曜石は1〜3個でも使えば補う数が減るので、使う数の下限は設けない。
 *
 * <p>枠の内側に水がある枠は使わない(火をつけられない。流れ込んでいる水も)。
 */
final class PortalFrameSearch {
    /** 内寸 2×3 を何もないところから作るときの数(角なし)。どの枠もこれより悪くはならない */
    static final int FRESH = 2 * 2 + 2 * 3;

    static final int MIN_W = 2, MAX_W = 21, MIN_H = 3, MAX_H = 21;

    /** 見つけた枠。axis 0 = X 向き(枠が X-Y 面にある)、1 = Z 向き。x/y/z は枠の角(u=0, v=0)の位置 */
    static final class Result {
        int missing = FRESH, existing = 0;
        boolean found;
        int x, y, z, width, height, axis;
    }

    /** その位置に水があるか */
    interface Water {
        boolean at(int x, int y, int z);
    }

    /** blocks は通常の黒曜石の座標 {x, y, z} の並び(泣く黒曜石は入れない) */
    static Result best(List<int[]> blocks) {
        return best(blocks, null);
    }

    /** water が null でなければ、内側に水がある枠は使わない */
    static Result best(List<int[]> blocks, Water water) {
        Result r = new Result();
        for (int ax = 0; ax < 2; ax++) {
            // 同じ面(X 向きなら z が同じ、Z 向きなら x が同じ)の黒曜石をまとめる
            Map<Integer, List<int[]>> planes = new HashMap<>();
            for (int[] b : blocks) {
                int plane = ax == 0 ? b[2] : b[0];
                int u = ax == 0 ? b[0] : b[2];
                planes.computeIfAbsent(plane, k -> new ArrayList<>()).add(new int[] {u, b[1]});
            }
            for (Map.Entry<Integer, List<int[]>> e : planes.entrySet())
                searchPlane(r, ax, e.getKey(), e.getValue(), water);
        }
        return r;
    }

    private static void searchPlane(Result r, int ax, int plane, List<int[]> pts, Water water) {
        int n = pts.size();
        int minU = Integer.MAX_VALUE, maxU = Integer.MIN_VALUE;
        int minY = Integer.MAX_VALUE, maxY = Integer.MIN_VALUE;
        for (int[] p : pts) {
            minU = Math.min(minU, p[0]);
            maxU = Math.max(maxU, p[0]);
            minY = Math.min(minY, p[1]);
            maxY = Math.max(maxY, p[1]);
        }
        for (int w = MIN_W; w <= MAX_W; w++)
            for (int h = MIN_H; h <= MAX_H; h++) {
                int need = 2 * w + 2 * h;
                // この大きさでは、面の黒曜石を全部使えても r.missing より悪いなら調べない
                if (need - Math.min(n, need) > r.missing) continue;
                // 枠のどこかに黒曜石が1個は乗る位置だけ調べる(乗らない枠は FRESH 以上)
                for (int baseU = minU - (w + 1); baseU <= maxU; baseU++)
                    for (int baseY = minY - (h + 1); baseY <= maxY; baseY++) {
                        if (baseY < 0 || baseY + h + 1 > 255) continue;
                        int have = 0;
                        for (int[] p : pts) {
                            int du = p[0] - baseU, dv = p[1] - baseY;
                            if (du < 0 || du > w + 1 || dv < 0 || dv > h + 1) continue;
                            boolean side = du == 0 || du == w + 1;
                            boolean cap = dv == 0 || dv == h + 1;
                            if (side != cap) have++; // 辺の上で、角ではない
                        }
                        if (have == 0) continue;
                        int missing = need - have;
                        if ((missing < r.missing || missing == r.missing && have > r.existing)
                                && !wet(water, ax, plane, baseU, baseY, w, h)) {
                            r.missing = missing;
                            r.existing = have;
                            r.found = true;
                            r.axis = ax;
                            r.width = w;
                            r.height = h;
                            r.y = baseY;
                            r.x = ax == 0 ? baseU : plane;
                            r.z = ax == 0 ? plane : baseU;
                        }
                    }
            }
    }

    /** 枠の内側(w × h)に水があるか */
    private static boolean wet(Water water, int ax, int plane, int baseU, int baseY, int w, int h) {
        if (water == null) return false;
        for (int u = baseU + 1; u <= baseU + w; u++)
            for (int y = baseY + 1; y <= baseY + h; y++)
                if (ax == 0 ? water.at(u, y, plane) : water.at(plane, y, u)) return true;
        return false;
    }

    private PortalFrameSearch() {}
}
