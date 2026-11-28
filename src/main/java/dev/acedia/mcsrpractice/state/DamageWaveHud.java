package dev.acedia.mcsrpractice.state;

import dev.acedia.mcsrpractice.Lang;
import dev.acedia.mcsrpractice.analysis.DamageWave;
import dev.acedia.mcsrpractice.config.PracticeConfig;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawableHelper;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.world.World;

/**
 * One cycle の判定 = 爆破ダメージの波の表示。心電図のように右から左へ流れる。
 * 左 = 過去(実際の値、はっきりした線)/ 縦の白い線 = 今 / 右 = 先の2秒の予測(薄い点線)。
 * 予測の中で一番高いところに ▲ と「あと何秒・何ダメージ」。そこで押すのが一番強い。
 * 画面の中央は使わない。位置はハートの列の上(HUD配置エディタで動かせる)。
 * 波の左に、爆破したときの判定(PERFECT〜MISS とずれ)を出す(One cycle の判定をここにまとめた)。
 * 線の色: 低い = 暗い水色 → 高い = 金。無敵時間で削られている tick は、本来の値を灰色の点で残す。
 * 赤い点線 = ドラゴンの残り体力。赤い縦線と × = ベッド(アンカー)がドラゴンに壊される瞬間(それより先は爆破できない)。
 * ▲ = ベッドが壊される旋回の1つ前の旋回の一番強いところ(音もここに合わせる)。
 */
public final class DamageWaveHud {
    private static final long SHOW_MS = 2000L;

    private DamageWaveHud() {
    }

    public static void render(MatrixStack m) {
        if (!PracticeConfig.damageWave) {
            return;
        }
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.world == null || mc.options.hudHidden || mc.world.getRegistryKey() != World.END) {
            return;
        }
        DamageWave wv = DamageWave.INSTANCE;
        int sw = mc.getWindow().getScaledWidth();
        int sh = mc.getWindow().getScaledHeight();
        int h = 22;
        int w = 81;
        int x0 = sw / 2 - 91;
        int y0 = sh - 52 - h;
        // 判定(横棒の判定 OneCycleHud をやめて、ここにまとめた): 波の左に、爆破したときの判定の文字
        judge(m, mc.textRenderer, x0 - 4, y0 + 2);
        if (System.currentTimeMillis() - wv.lastTargetMs > SHOW_MS || Float.isNaN(wv.dragonHealth)) {
            return;
        }
        draw(m, mc.textRenderer, x0, y0, w, h, wv.effective(PAST), wv.rawValues(PAST), wv.future, wv.dragonHealth, wv.destroyIdx,
                wv.markIdx, wv.zeroSafe);
        // 押した瞬間のずれ(音に合わせて押したとき、4秒)。±25ms 以内なら狙った tick に入っている
        int po = wv.pressOffsetMs;
        if (po != Integer.MIN_VALUE && System.currentTimeMillis() - wv.pressOffsetAt < 4000L) {
            boolean in = wv.pressInWindow(po);
            String ps = Lang.t("押した %s", (po > 0 ? "+" : "") + po + "ms") + (in ? "" : " " + Lang.t(po > 0 ? "遅い" : "早い"));
            mc.textRenderer.drawWithShadow(m, ps, x0 + w - mc.textRenderer.getWidth(ps), y0 + h + 3, in ? 0x60FF80 : 0xFF6060);
        }
    }

    /** 判定の文字を出す時間(ms) */
    private static final long JUDGE_MS = 1500L;

    /**
     * 爆破したときの判定(PERFECT〜MISS。OneCycleJudge)を、右端を rightX にそろえて2行で描く。
     * 1行目 = 判定(色付き)、2行目 = ずれ(ms が取れれば ms、無ければ tick)。ドラゴンが着地したら「着地」。
     */
    private static void judge(MatrixStack m, TextRenderer tr, int rightX, int y) {
        dev.acedia.mcsrpractice.analysis.OneCycleJudge j = dev.acedia.mcsrpractice.analysis.OneCycleJudge.INSTANCE;
        java.util.List<dev.acedia.mcsrpractice.analysis.OneCycleJudge.Result> list = j.results;
        long now = System.currentTimeMillis();
        dev.acedia.mcsrpractice.analysis.OneCycleJudge.Result last = list.isEmpty() ? null : list.get(list.size() - 1);
        String main;
        String sub = "";
        int rgb;
        long age;
        if (j.landedMs != 0L && now - j.landedMs < 3000L && (last == null || j.landedMs > last.ms)) {
            main = Lang.t("着地");
            rgb = 0x909090;
            age = 0L;
        } else if (last != null && now - last.ms < JUDGE_MS) {
            main = Lang.t(last.grade.label);
            rgb = last.grade.color;
            age = now - last.ms;
            if (last.grade != dev.acedia.mcsrpractice.analysis.OneCycleJudge.Grade.MISS) {
                if (last.msOffset != dev.acedia.mcsrpractice.analysis.OneCycleJudge.NO_MS) {
                    sub = (last.msOffset > 0 ? "+" : "") + last.msOffset + "ms";
                } else if (last.grade != dev.acedia.mcsrpractice.analysis.OneCycleJudge.Grade.PERFECT) {
                    sub = (last.offset > 0 ? "+" : "") + last.offset + "t" + (last.beyond ? "↑" : "");
                }
            }
            if (last.plusOne) {
                sub = sub.isEmpty() ? "(+1)" : sub + " (+1)";
            }
        } else {
            return;
        }
        // 最後の 0.5 秒で薄くなる
        float a = age < JUDGE_MS - 500L ? 1.0F : 1.0F - (age - (JUDGE_MS - 500L)) / 500.0F;
        drawJudge(m, tr, rightX, y, main, rgb, sub, a);
    }

    /** 判定の文字を描く(設定画面の見本も同じ描き方を使う)。alpha は 0〜1 */
    public static void drawJudge(MatrixStack m, TextRenderer tr, int rightX, int y, String main, int rgb, String sub,
                                 float alpha) {
        int alphaI = Math.max(8, Math.min(255, Math.round(alpha * 255.0F))) << 24;
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        tr.drawWithShadow(m, main, rightX - tr.getWidth(main), y, alphaI | rgb);
        if (!sub.isEmpty()) {
            tr.drawWithShadow(m, sub, rightX - tr.getWidth(sub), y + 10, alphaI | 0xE0E0E0);
        }
        com.mojang.blaze3d.systems.RenderSystem.disableBlend();
    }

    /** 未来として描く tick 数(5秒) */
    public static final int SHOW = 100;

    /** 過去として出す tick 数 */
    public static final int PAST = 30;

    /** 波を描く(設定画面の見本からも使う)。値が -1 の tick は線を切る */
    public static void draw(MatrixStack m, TextRenderer tr, int x0, int y0, int w, int h, float[] eff, float[] raw,
                            float[] future, float health) {
        draw(m, tr, x0, y0, w, h, eff, raw, future, health, -1, -2);
    }

    /** destroyIdx = 予測の中でベッドが壊される tick(-1 = なし) */
    public static void draw(MatrixStack m, TextRenderer tr, int x0, int y0, int w, int h, float[] eff, float[] raw,
                            float[] future, float health, int destroyIdx, int markIdx) {
        draw(m, tr, x0, y0, w, h, eff, raw, future, health, destroyIdx, markIdx, null);
    }

    /**
     * zeroSafe(zero cycle): 先の tick ごとに、そこで爆破(+1 も)したら次の旋回でもベッドを爆破できるか。
     * 波の下の細い線で、緑 = 次の旋回も大丈夫、赤 = 押し上げが弱くて次の旋回でベッドが壊される、灰 = 分からない(予測が途中で止まった)
     */
    public static void draw(MatrixStack m, TextRenderer tr, int x0, int y0, int w, int h, float[] eff, float[] raw,
                            float[] future, float health, int destroyIdx, int markIdx, byte[] zeroSafe) {
        DrawableHelper.fill(m, x0 - 1, y0 - 1, x0 + w + 1, y0 + h + 1, 0x70000000);
        int n = eff.length;
        // 描くのは先の5秒まで(予測自体は10秒。▲ がその先なら右上の文字だけ「▶」付きで出す)
        int fn = future == null ? 0 : Math.min(future.length, SHOW);
        // 過去と先の幅の分け方は、予測がない tick(爆破の直後など)も同じにする(予測がないときに過去を横いっぱいに伸ばすと、
        // 爆破の前の波の形が変わったように見える)
        int wPast = Math.max(8, (int) Math.round(w * n / (double) (n + SHOW)));
        int nowX = x0 + wPast - 1;
        if (fn > 0) {
            // 未来(薄い点線)と一番高いところ
            // ▲: ベッドが壊される旋回の1つ前の旋回の一番強いところ(分かるとき)。分からなければ予測の中の一番高いところ
            int peak = -1;
            boolean beyond = future != null && markIdx >= fn && markIdx < future.length;
            if (markIdx >= 0 && markIdx < fn) {
                peak = markIdx;
            } else if (beyond) {
                String ps = String.format(java.util.Locale.ROOT, "▲%.1fs %d ▶", (markIdx + 1) / 20.0F, Math.round(future[markIdx]));
                tr.drawWithShadow(m, ps, x0 + w - tr.getWidth(ps), y0 - 10, color(future[markIdx]));
            } else if (markIdx != -1) {
                for (int k = 0; k < fn; k++) {
                    if (future[k] >= 0.0F && (peak < 0 || future[k] > future[peak])) {
                        peak = k;
                    }
                }
            }
            int fpx = -1;
            int fpy = -1;
            for (int k = 0; k < fn; k++) {
                float v = future[k];
                int x = nowX + 1 + (int) Math.round((k + 1) * (w - wPast) / (double) fn) - 1;
                if (v < 0.0F) {
                    fpx = -1;
                    continue;
                }
                int y = yOf(v, y0, h);
                int c = (color(v) & 0x00FFFFFF) | 0xA0000000;
                if (fpx >= 0 && (k % 2 == 0)) {
                    DrawableHelper.fill(m, x, Math.min(fpy, y), x + 1, Math.max(fpy, y) + 1, c);
                } else {
                    DrawableHelper.fill(m, x, y, x + 1, y + 1, c);
                }
                fpx = x;
                fpy = y;
            }
            if (peak >= 0 && future[peak] > 1.5F) {
                int x = nowX + 1 + (int) Math.round((peak + 1) * (w - wPast) / (double) fn) - 1;
                int y = yOf(future[peak], y0, h);
                DrawableHelper.fill(m, x - 1, y - 3, x + 2, y - 2, 0xFFFFE070);
                DrawableHelper.fill(m, x, y - 4, x + 1, y - 3, 0xFFFFE070);
                String ps = String.format(java.util.Locale.ROOT, "▲%.1fs %d", (peak + 1) / 20.0F, Math.round(future[peak]));
                tr.drawWithShadow(m, ps, x0 + w - tr.getWidth(ps), y0 - 10, color(future[peak]));
            }
            DrawableHelper.fill(m, nowX, y0, nowX + 1, y0 + h, 0x60FFFFFF);
            if (zeroSafe != null) {
                for (int k = 0; k < fn && k < zeroSafe.length; k++) {
                    if (zeroSafe[k] == 0) {
                        continue;
                    }
                    int x = nowX + 1 + (int) Math.round((k + 1) * (w - wPast) / (double) fn) - 1;
                    int nx = nowX + 1 + (int) Math.round((k + 2) * (w - wPast) / (double) fn) - 1;
                    DrawableHelper.fill(m, x, y0 + h + 1, Math.max(x + 1, nx), y0 + h + 3, zeroSafe[k] == 1 ? 0xE060E070 : zeroSafe[k] == 2 ? 0xE0FF4040 : 0xC0808890);
                }
            }
            if (destroyIdx >= 0 && destroyIdx < fn) {
                // ベッドが壊される瞬間: 赤い縦線と ×(時間の文字は出さない)
                int x = nowX + 1 + (int) Math.round((destroyIdx + 1) * (w - wPast) / (double) fn) - 1;
                DrawableHelper.fill(m, x, y0, x + 1, y0 + h, 0xD0FF4040);
                tr.drawWithShadow(m, "×", x - 2, y0 + h - 9, 0xFF5050);
            }
        }
        int bottom = y0 + h - 1;
        // 撃破の線(残り体力)
        if (!Float.isNaN(health) && health > 0.0F && health < DamageWave.MAX) {
            int ky = yOf(health, y0, h);
            for (int x = x0; x < x0 + w; x += 4) {
                DrawableHelper.fill(m, x, ky, Math.min(x + 2, x0 + w), ky + 1, 0xC0FF4040);
            }
        }
        int px = -1;
        int py = -1;
        int lastX = -1;
        int lastY = -1;
        float lastV = -1.0F;
        for (int k = 0; k < n; k++) {
            int x = x0 + (n <= 1 ? 0 : k * (wPast - 1) / (n - 1));
            float v = eff[k];
            if (v < 0.0F) {
                px = -1;
                continue;
            }
            float r = raw == null ? v : raw[k];
            if (r > v + 0.5F) {
                // 無敵時間で削られた分: 本来の値を灰色の点で
                DrawableHelper.fill(m, x, yOf(r, y0, h), x + 1, yOf(r, y0, h) + 1, 0x90A0A0A0);
            }
            int y = yOf(v, y0, h);
            int c = color(v);
            if (px >= 0) {
                DrawableHelper.fill(m, x, Math.min(py, y), x + 1, Math.max(py, y) + 1, c);
                if (x - px > 1) {
                    DrawableHelper.fill(m, px + 1, py, x, py + 1, c);
                }
            } else {
                DrawableHelper.fill(m, x, y, x + 1, y + 1, c);
            }
            px = x;
            py = y;
            lastX = x;
            lastY = y;
            lastV = v;
        }
        if (lastX >= 0) {
            // 今の点(光る)
            DrawableHelper.fill(m, lastX - 2, lastY - 2, lastX + 3, lastY + 3, (color(lastV) & 0x00FFFFFF) | 0x50000000);
            DrawableHelper.fill(m, lastX - 1, lastY - 1, lastX + 2, lastY + 2, 0xFFFFFFFF);
            String s = String.valueOf(Math.round(lastV));
            int tc = color(lastV);
            if (raw != null && raw.length == n && raw[n - 1] > eff[n - 1] + 0.5F) {
                s += " " + Lang.t("無敵");
                tc = 0xFFA0A0A0;
            }
            tr.drawWithShadow(m, s, x0 + 2, y0 + 1, tc);
        }
        DrawableHelper.fill(m, x0, bottom + 1, x0 + w, bottom + 2, 0x60FFFFFF);
    }

    private static int yOf(float v, int y0, int h) {
        float t = Math.max(0.0F, Math.min(1.0F, v / DamageWave.MAX));
        return y0 + h - 1 - Math.round(t * (h - 2));
    }

    /** 低い = 暗い水色 → 水色 → 金 */
    public static int color(float v) {
        float t = Math.max(0.0F, Math.min(1.0F, v / DamageWave.MAX));
        if (t < 0.5F) {
            return lerp(0xFF3A7F94, 0xFF3FC8D8, t / 0.5F);
        }
        return lerp(0xFF3FC8D8, 0xFFFFD84A, (t - 0.5F) / 0.5F);
    }

    private static int lerp(int a, int b, float t) {
        int r = (int) (((a >> 16) & 0xFF) + (((b >> 16) & 0xFF) - ((a >> 16) & 0xFF)) * t);
        int g = (int) (((a >> 8) & 0xFF) + (((b >> 8) & 0xFF) - ((a >> 8) & 0xFF)) * t);
        int bl = (int) ((a & 0xFF) + ((b & 0xFF) - (a & 0xFF)) * t);
        return 0xFF000000 | r << 16 | g << 8 | bl;
    }
}
