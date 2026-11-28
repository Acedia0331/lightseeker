package dev.acedia.mcsrpractice.gui.ui;

import dev.acedia.mcsrpractice.Lang;
import static dev.acedia.mcsrpractice.gui.ui.PreviewScene.fill;
import static dev.acedia.mcsrpractice.gui.ui.PreviewScene.outline;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.acedia.mcsrpractice.config.PracticeConfig;
import dev.acedia.mcsrpractice.gui.ui.UiModel.Preview;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawableHelper;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.texture.SpriteAtlasTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Identifier;

import java.util.Random;
import java.util.function.IntSupplier;

/**
 * 説明の上に出す、動く見本(一部の項目だけ)。
 * どれも数秒で1周して繰り返す。値で変わるもの(水・溶岩・距離)は、今の設定の値で描く。
 */
final class PreviewAnims {
    private PreviewAnims() {
    }

    static long fixedMillis = -1L;

    /** 説明欄に今出している見本と、出し始めた時刻 */
    private static UiModel.Preview shown;
    private static long shownAt, lastShown;

    /**
     * 説明欄に見本を出すたびに呼ぶ。別の見本に変わったか、しばらく出ていなかったら、時刻を 0 から数え直す。
     * どの見本も開いた瞬間に最初の場面から始まる
     */
    static void showing(UiModel.Preview p) {
        long t = System.currentTimeMillis();
        if (p != shown || t - lastShown > 300L) {
            shown = p;
            shownAt = t;
        }
        lastShown = t;
    }

    /** 見本の時刻(ミリ秒)。出し始めてからの経過時間 */
    static long now() {
        return fixedMillis >= 0L ? fixedMillis : System.currentTimeMillis() - shownAt;
    }

    private static final int LABEL = 0xFF9AA3AE;
    private static final int TEXT = 0xFFE6E9ED;
    private static final int RED = 0xFFFF3C3C;
    private static final int GREEN = 0xFF46E65A;
    private static final int YELLOW = 0xFFFFD232;
    private static final int BLUE = 0xFF468CFF;
    private static final int GOLD = 0xFFFFC830;
    private static final int ORANGE = 0xFFFF9A30;

    private static MinecraftClient mc() {
        return MinecraftClient.getInstance();
    }

    private static TextRenderer tr() {
        return mc().textRenderer;
    }

    /** 周期 period ミリ秒の中で、今どこか(0〜1) */
    private static double cyc(long period) {
        return (now() % period) / (double) period;
    }

    private static void label(MatrixStack m, String s, int x, int y) {
        tr().draw(m, Lang.t(s), x, y, LABEL);
    }

    private static void item(ItemStack s, int x, int y) {
        mc().getItemRenderer().renderGuiItemIcon(s, x, y);
    }

    private static int lerp(int a, int b, double t) {
        return a + (int) Math.round((b - a) * t);
    }

    // ------------------------------------------------------------ ボート測量(縁の色の移り変わり + 今の見本)

    static Preview boat() {
        final Preview legend = Previews.boat();
        return (dh, m, x, y, w) -> {
            int step = (int) (cyc(4800L) * 4);
            int[] colors = {BLUE, BLUE, GREEN, RED};
            String[] caps = {"乗った直後", "F3+C で角度を登録", "今投げてよい", "回った・動いた → 乗り直す"};
            Previews.ring(Items.OAK_BOAT, colors[step], step == 2 ? "+3" : null, Double.NaN, 0).draw(dh, m, x + 2, y + 2);
            if (step == 1) {
                tr().drawWithShadow(m, "F3+C", x + 22, y + 2, 0xFFFFFF);
                label(m, caps[step], x + 22, y + 12);
            } else {
                label(m, caps[step], x + 22, y + 6);
            }
            fill(m, x, y + 24, x + Math.min(120, w), y + 25, 0x40FFFFFF);
            return 28 + legend.draw(dh, m, x, y + 28, w);
        };
    }

    // ------------------------------------------------------------ 消耗度(線が全部灰色になると満腹度が1減る)

    static Preview exhaustion() {
        return (dh, m, x, y, w) -> {
            double t = cyc(3600L);
            double p = Math.min(1, t / 0.75D);
            boolean dropped = t >= 0.75D;
            int n = 4;
            int s = 12;
            int lineW = n * s;
            fill(m, x, y + 2, x + lineW, y + 3, 0xE0FFFFFF);
            fill(m, x, y + 2, x + (int) (lineW * p), y + 3, 0xE0707070);
            mc().getTextureManager().bindTexture(DrawableHelper.GUI_ICONS_TEXTURE);
            RenderSystem.enableBlend();
            for (int i = 0; i < n; i++) {
                m.push();
                m.translate(x + i * s, y + 6, 0);
                m.scale(1.3F, 1.3F, 1.0F);
                dh.drawTexture(m, 0, 0, 16, 27, 9, 9);
                boolean half = dropped && i == n - 1;
                dh.drawTexture(m, 0, 0, half ? 61 : 52, 27, 9, 9);
                m.pop();
            }
            RenderSystem.color4f(1.0F, 1.0F, 1.0F, 1.0F);
            label(m, dropped ? "全部灰色 → 満腹度が1減る" : "上の線が左から灰色になっていく", x, y + 22);
            return 32;
        };
    }

    // ------------------------------------------------------------ ゴーストブロック(0.5秒食い違ったら紫の枠)

    /** ネザーラックをダッシュで掘り進み、ゴーストブロックに引っかかる(横から見た図) */
    static Preview ghost() {
        return GhostBlockPreview.preview();
    }

    // ------------------------------------------------------------ ゴーストアイテム(0.5秒食い違ったら紫の枠)

    /** インベントリを開いた画面で、鉄のツルハシが見た目だけ消え、その欄に紫の枠が出て、ツルハシが戻る */
    static Preview ghostItem() {
        return GhostItemPreview.preview();
    }

    // ------------------------------------------------------------ 水・溶岩(今の設定の濃さで描く)

    /** 海辺から潜って沈没船の方へ泳ぐ(本物の地形の一人称。WorldPreviews) */
    static Preview water() {
        return WorldPreviews.water();
    }

    /** 平原で燃えている一人称。炎は設定の高さ(WorldPreviews) */
    static Preview fireHeight() {
        return WorldPreviews.fireHeight();
    }

    /** ネザーの溶岩湖の岸から沈んで、溶岩の中の廃ポータルの方を見る(本物の地形の一人称。WorldPreviews) */
    static Preview lava() {
        return WorldPreviews.lava();
    }

    private interface Haze {
        double at(int i);
    }

    /** Storyboard 5.3's right-facing 4x20 player, including its 2x4 arm. */
    private static void person(MatrixStack m, int x, int feet, int armLift) {
        fill(m, x, feet - 20, x + 4, feet - 16, 0xFFE0B090);
        fill(m, x, feet - 16, x + 4, feet - 8, 0xFF30A0D0);
        fill(m, x, feet - 8, x + 4, feet, 0xFF3040A0);
        fill(m, x + 4, feet - 15 - armLift, x + 6, feet - 11 - armLift, 0xFFE0B090);
    }

    // ------------------------------------------------------------ ルート(上から見た図)

    // ------------------------------------------------------------ SeedPicker: 距離(今の値の範囲をマス目で)

    static Preview seedDistance(final IntSupplier within, final String origin, final ItemStack structure) {
        return seedDistance(within, origin, structure, 16);
    }

    /** max はバーの右端(ネザー要塞は 32)。32 だと 1 チャンク 1px で、すき間なしで並べる */
    static Preview seedDistance(final IntSupplier within, final String origin, final ItemStack structure, final int max) {
        return (dh, m, x, y, w) -> {
            int n = 2 * max + 1;
            int cell = Math.max(1, Math.min(3, (Math.min(w, 128) - 2) / n));
            int gap = cell > 1 ? 1 : 0;
            int d = Math.max(1, Math.min(max, within.getAsInt()));
            for (int i = 0; i < n; i++) {
                for (int j = 0; j < n; j++) {
                    int dist = Math.max(Math.abs(i - max), Math.abs(j - max));
                    int c = dist <= d ? 0xFF3C7A46 : 0xFF2A2E33;
                    fill(m, x + i * cell, y + j * cell, x + i * cell + cell - gap, y + j * cell + cell - gap, c);
                }
            }
            int c0 = max - d;
            int c1 = max + d + 1;
            outline(m, x + c0 * cell - 1, y + c0 * cell - 1, x + c1 * cell, y + c1 * cell, 0xFFFFFFFF);
            fill(m, x + max * cell, y + max * cell, x + max * cell + Math.max(1, cell - gap), y + max * cell + Math.max(1, cell - gap), 0xFFFFFFFF);
            // 構造物の例(範囲の端のあたり)
            int sx = x + (max + Math.max(1, d * 2 / 3)) * cell - 4;
            int sy = y + (max - Math.max(1, d / 2)) * cell - 4;
            // アイテムの描画は MatrixStack を見ないので、RenderSystem 側に位置を渡す(画面の左上に出ていた)
            com.mojang.blaze3d.systems.RenderSystem.pushMatrix();
            com.mojang.blaze3d.systems.RenderSystem.multMatrix(m.peek().getModel());
            com.mojang.blaze3d.systems.RenderSystem.translatef(sx, sy, 0.0F);
            com.mojang.blaze3d.systems.RenderSystem.scalef(0.5F, 0.5F, 1.0F);
            item(structure, 0, 0);
            com.mojang.blaze3d.systems.RenderSystem.popMatrix();
            int ty = y + n * cell + 3;
            tr().draw(m, "§f■§r " + origin, x, ty, LABEL);
            tr().draw(m, Lang.t("§a■§r %sチャンク以内(%sブロック)", d, d * 16), x, ty + 10, LABEL);
            return n * cell + 24;
        };
    }

    // ------------------------------------------------------------ 廃ポータル: すぐに完成可能

    static Preview portal() {
        return (dh, m, x, y, w) -> {
            int u = 7;
            // 4×5 の枠。欠けている場所(角は数えない)
            int[][] missing = {{0, 2}, {3, 1}, {2, 4}};
            double t = cyc(4800L);
            int filled = t < 0.15D ? 0 : Math.min(3, (int) ((t - 0.15D) / 0.13D) + 1);
            boolean lit = t >= 0.6D;
            boolean portal = t >= 0.72D;
            for (int c = 0; c < 4; c++) {
                for (int r = 0; r < 5; r++) {
                    boolean frame = c == 0 || c == 3 || r == 0 || r == 4;
                    boolean corner = (c == 0 || c == 3) && (r == 0 || r == 4);
                    if (!frame || corner) {
                        continue;
                    }
                    int bx = x + c * u;
                    int by = y + r * u;
                    int idx = -1;
                    for (int k = 0; k < missing.length; k++) {
                        if (missing[k][0] == c && missing[k][1] == r) {
                            idx = k;
                        }
                    }
                    if (idx >= 0 && idx >= filled) {
                        outline(m, bx, by, bx + u - 1, by + u - 1, 0xFF707070);
                        continue;
                    }
                    fill(m, bx, by, bx + u - 1, by + u - 1, idx >= 0 ? 0xFF3B2A6C : 0xFF1A0F2E);
                    outline(m, bx, by, bx + u - 1, by + u - 1, idx >= 0 ? 0xFF8C6CE0 : 0xFF3B2A5C);
                }
            }
            if (portal) {
                fill(m, x + u, y + u, x + 3 * u - 1, y + 4 * u - 1, 0xC07A2BD6);
            } else if (lit) {
                fill(m, x + u + 3, y + 4 * u - 6, x + 2 * u + 3, y + 4 * u - 1, ORANGE);
                fill(m, x + u + 5, y + 4 * u - 9, x + 2 * u + 1, y + 4 * u - 5, YELLOW);
            }
            String cap = t < 0.15D ? "枠が欠けている" : t < 0.6D ? "黒曜石か、溶岩とバケツで埋める" : t < 0.72D ? "チェストの火打石と打ち金で着火" : "完成";
            label(m, cap, x, y + 5 * u + 4);
            return 5 * u + 14;
        };
    }
}
