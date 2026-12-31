package dev.acedia.mcsrpractice.gui.ui;

import net.minecraft.client.gui.DrawableHelper;
import net.minecraft.client.util.math.MatrixStack;

/** 設定画面の色・大きさと、状態を持たない描画の部品(PracticeUi などで使う)。 */
final class UiStyle {
    private UiStyle() {
    }

    // ---- 色(ARGB)
    static final int PANEL = 0xD8111418;
    static final int SIDE = 0xC00D1014;
    static final int LINE = 0xFF22272E;
    static final int LINE2 = 0xFF2A3038;
    static final int CARD = 0xB0171B21;
    static final int CARD_HOVER = 0xC01D232B;
    static final int ROW_HOVER = 0xA01B2129;
    static final int TEXT = 0xFFE8EAED;
    static final int MUTED = 0xFF9AA3AE;
    static final int DIM = 0xFF6B7480;
    static final int ACCENT = 0xFF3FC8D8;
    static final int ACCENT_DARK = 0xFF12363B;
    static final int ACCENT_TEXT = 0xFF7FDDE8;
    static final int ON_ACCENT = 0xFF06252A;
    static final int OFF = 0xFF3A414B;
    static final int GOLD = 0xFFE8B33A;
    static final int GOOD = 0xFF6BD38A;

    static final int SIDE_W = 118;
    static final int GROUP_H = 18;
    static final int ROW_H = 20;

    /** 角を1ピクセル落とした四角 */
    static void box(MatrixStack m, int x1, int y1, int x2, int y2, int c) {
        if (x2 - x1 < 3 || y2 - y1 < 3) {
            DrawableHelper.fill(m, x1, y1, x2, y2, c);
            return;
        }
        DrawableHelper.fill(m, x1 + 1, y1, x2 - 1, y2, c);
        DrawableHelper.fill(m, x1, y1 + 1, x1 + 1, y2 - 1, c);
        DrawableHelper.fill(m, x2 - 1, y1 + 1, x2, y2 - 1, c);
    }
    static void outline(MatrixStack m, int x1, int y1, int x2, int y2, int c) {
        DrawableHelper.fill(m, x1 + 1, y1, x2 - 1, y1 + 1, c);
        DrawableHelper.fill(m, x1 + 1, y2 - 1, x2 - 1, y2, c);
        DrawableHelper.fill(m, x1, y1 + 1, x1 + 1, y2 - 1, c);
        DrawableHelper.fill(m, x2 - 1, y1 + 1, x2, y2 - 1, c);
    }
    /** スイッチ(20×10)。v = 0(OFF)〜 1(ON) */
    static void toggle(MatrixStack m, int x, int y, float v) {
        box(m, x, y, x + 20, y + 10, lerpColor(OFF, ACCENT, v));
        int kx = x + 1 + Math.round(10 * v);
        box(m, kx, y + 1, kx + 8, y + 9, 0xFFF2F4F6);
    }
    static int lerpColor(int a, int b, float t) {
        int r = (int) (((a >> 16) & 0xFF) + (((b >> 16) & 0xFF) - ((a >> 16) & 0xFF)) * t);
        int g = (int) (((a >> 8) & 0xFF) + (((b >> 8) & 0xFF) - ((a >> 8) & 0xFF)) * t);
        int bl = (int) ((a & 0xFF) + ((b & 0xFF) - (a & 0xFF)) * t);
        return 0xFF000000 | r << 16 | g << 8 | bl;
    }
    static boolean isAscii(char c) {
        return c > ' ' && c < 0x7F;
    }
    static boolean inside(double mx, double my, int x1, int y1, int x2, int y2) {
        return mx >= x1 && mx < x2 && my >= y1 && my < y2;
    }
    static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
