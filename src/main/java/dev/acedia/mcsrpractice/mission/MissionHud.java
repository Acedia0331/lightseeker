package dev.acedia.mcsrpractice.mission;

import dev.acedia.mcsrpractice.config.PracticeConfig;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawableHelper;
import net.minecraft.client.util.math.MatrixStack;

/**
 * ミッションの進み具合を画面の右上に「丸だけ」で出す(画面の中央は使わない)。ポーションの効果アイコンがあればその下。
 *   丸の意味は dots() を参照(平均だけ / それ以外 で変わる)
 * 成功 = 金●(緑から変更)/ 失敗 = 赤● / まだ = ○。ミッションを達成したら左に金の ★。ミッションの中身・数字は設定の Pacemaker タブで見る。達成したときはチャットにも出す。
 */
public final class MissionHud {
    private static final int RED = 0xE04040;
    private static final int GOLD = 0xFFC830;
    public static final int EMPTY = 0x707070;
    /** 丸を横に並べる数(これを超えたら下の段へ) */
    public static final int PER = 5;
    private static final int WHITE = 0xE0E0E0;

    private MissionHud() {
    }

    public static void render(MatrixStack m) {
        if (!PracticeConfig.missionHud) {
            return;
        }
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.options.hudHidden || mc.options.debugEnabled) {
            return;
        }
        Mission ms = MissionManager.INSTANCE.mission();
        if (!ms.counting()) {
            return;
        }
        int[] dots = dots(ms);
        if (dots.length == 0) {
            return;
        }
        TextRenderer tr = mc.textRenderer;
        int sw = mc.getWindow().getScaledWidth();
        int y = 4 + (mc.player.getStatusEffects().isEmpty() ? 0 : 52);
        int step = 8;
        int star = ms.achieved ? 10 : 0;
        // 横は PER 個まで。超えたら下の段へ
        int cols = Math.min(PER, dots.length), rows = (dots.length + PER - 1) / PER;
        int w = cols * step + star;
        int x0 = sw - w - 4;
        DrawableHelper.fill(m, x0 - 2, y - 2, sw - 2, y + 9 * rows, 0x50000000);
        if (ms.achieved) {
            tr.drawWithShadow(m, "★", x0, y, GOLD); // ミッション達成
        }
        for (int i = 0; i < dots.length; i++) {
            tr.drawWithShadow(m, dots[i] == EMPTY ? "○" : "●", x0 + star + (i % PER) * step, y + (i / PER) * 9, dots[i]);
        }
    }

    /**
     * 丸ごとの色(EMPTY = ○)。
     * 平均だけ ON: 完走した回の数だけ●(今の平均が目標以下なら金、超えていれば白。1回ごとの良し悪しは出さない)、○ = まだ
     * それ以外(成功率を含む): 直近の挑戦を 金● = 成功 / 赤● = 失敗、○ = まだ。
     *   平均も ON なら、平均が目標を超えている間は成功の●を白にする
     */
    public static int[] dots(Mission m) {
        boolean avgOk = m.recentAverage() >= 0 && m.recentAverage() <= m.avgSec * 20;
        if (m.useAvg && !m.useOfN) {
            int n = Math.max(1, m.avgN);
            int count = Math.min(n, m.times.size());
            int[] d = new int[n];
            for (int i = 0; i < n; i++) {
                d[i] = i < count ? (avgOk ? GOLD : WHITE) : EMPTY;
            }
            return d;
        }
        int n = 1;
        if (m.useOfN) {
            n = Math.max(n, m.ofN);
        }
        if (m.useAvg) {
            n = Math.max(n, m.avgN);
        }
        int from = Math.max(0, m.history.length() - n);
        String recent = m.history.substring(from);
        int good = m.useAvg && !avgOk ? WHITE : GOLD;
        int[] d = new int[n];
        for (int i = 0; i < n; i++) {
            d[i] = i < recent.length() ? (recent.charAt(i) == '1' ? good : RED) : EMPTY;
        }
        return d;
    }
}
