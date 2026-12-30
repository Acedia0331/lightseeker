package dev.acedia.mcsrpractice.analysis;

import java.util.BitSet;
import java.util.List;

/** 今ピグリンが移動せずに拾える金インゴットを、すべて交易し終えるまでの時間。手の空いたピグリンから順に1個ずつ拾うとして数える */
public final class BarterPlan {
    /** 落ちている金インゴットの束 */
    public static final class Pile {
        final int count;
        /** 拾えるようになるまでの tick */
        final int ready;
        /** この束に届くピグリン(free の番号) */
        final BitSet reach;

        public Pile(int count, int ready, BitSet reach) {
            this.count = count;
            this.ready = ready;
            this.reach = reach;
        }
    }

    private BarterPlan() {
    }

    /**
     * @param free  ピグリンごとの、今の交易が終わるまでの tick(交易していなければ 0)
     * @param cycle 1個の交易にかかる tick
     * @return 全部終わるまでの tick(拾えるものも交易中のものもなければ 0)
     */
    public static int ticks(int[] free, List<Pile> piles, int cycle) {
        int[] at = free.clone();
        int[] left = new int[piles.size()];
        for (int i = 0; i < left.length; i++) {
            left[i] = piles.get(i).count;
        }
        int end = 0;
        for (int t : at) {
            end = Math.max(end, t);
        }
        while (true) {
            int who = -1, what = -1, best = Integer.MAX_VALUE;
            for (int i = 0; i < left.length; i++) {
                if (left[i] <= 0) {
                    continue;
                }
                Pile pile = piles.get(i);
                for (int p = pile.reach.nextSetBit(0); p >= 0; p = pile.reach.nextSetBit(p + 1)) {
                    int start = Math.max(at[p], pile.ready);
                    if (start < best) {
                        best = start;
                        who = p;
                        what = i;
                    }
                }
            }
            if (who < 0) {
                return end;
            }
            left[what]--;
            at[who] = best + cycle;
            end = Math.max(end, at[who]);
        }
    }
}
