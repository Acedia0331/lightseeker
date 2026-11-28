package dev.acedia.mcsrpractice.gui.ui;

import dev.acedia.mcsrpractice.Lang;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.acedia.mcsrpractice.config.PracticeConfig;
import dev.acedia.mcsrpractice.gui.ui.UiModel.Preview;
import dev.acedia.mcsrpractice.state.IconHud;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawableHelper;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Identifier;

/**
 * 説明の上に出す「実際の表示」の見本。ゲーム中と同じ描き方(IconHud の縁取り・ゲージ・数字、
 * バニラのハートの絵など)で、代表的な状態を横に並べ、下に一言ずつ添える。
 */
final class Previews {
    private static final Identifier BARS = new Identifier("minecraft", "textures/gui/bars.png");
    private static final int LABEL = 0xFF9AA3AE;
    private static final int GREEN = 0xFF46E65A;
    private static final int YELLOW = 0xFFFFD232;
    private static final int RED = 0xFFFF3C3C;
    private static final int GRAY = 0xFF969696;
    private static final int BLUE = 0xFF468CFF;
    private static final int GOLD = 0xFFFFC830;

    private Previews() {
    }

    /** 1マス分の絵(16x16 のアイコンの左上が x, y) */
    interface Cell {
        void draw(DrawableHelper dh, MatrixStack m, int x, int y);
    }

    private static MinecraftClient mc() {
        return MinecraftClient.getInstance();
    }

    private static TextRenderer tr() {
        return mc().textRenderer;
    }

    /** 見本を横に並べ、下に説明を一言ずつ */
    static Preview cells(final String[] labels, final Cell... cells) {
        return (dh, m, x, y, w) -> {
            int n = cells.length;
            int cellW = Math.max(28, Math.min(48, w / Math.max(1, n)));
            for (int i = 0; i < n; i++) {
                int cx = x + i * cellW;
                cells[i].draw(dh, m, cx + (cellW - 16) / 2, y + 8);
                String l = Lang.t(labels[i]);
                while (l.length() > 1 && tr().getWidth(l) > cellW - 2) {
                    l = l.substring(0, l.length() - 1);
                }
                tr().draw(m, l, cx + (cellW - tr().getWidth(l)) / 2.0F, y + 28, LABEL);
            }
            return 40;
        };
    }

    static Cell ring(final Item item, final int argb, final String num, final double gauge, final int gaugeColor) {
        final ItemStack stack = new ItemStack(item);
        return (dh, m, x, y) -> {
            if (argb != 0) {
                IconHud.itemWithRing(mc(), stack, x, y, argb);
            } else {
                mc().getItemRenderer().renderGuiItemIcon(stack, x, y);
            }
            if (num != null) {
                IconHud.number(m, tr(), num, x, y, 0xFFFFFF);
            }
            if (!Double.isNaN(gauge)) {
                IconHud.gauge(m, x, y + 17, gauge, gaugeColor);
            }
        };
    }

    static Cell disc(final int color) {
        return (dh, m, x, y) -> {
            IconHud.disc(m, x + 8, y + 8, 5, 0xFF101010);
            IconHud.disc(m, x + 8, y + 8, 4, color);
        };
    }

    /** バニラのハート(tint = 0 なら普通の赤、それ以外はその色で中身を塗る) */
    static Cell heart(final int tint) {
        return (dh, m, x, y) -> {
            mc().getTextureManager().bindTexture(DrawableHelper.GUI_ICONS_TEXTURE);
            RenderSystem.enableBlend();
            m.push();
            m.translate(x + 1, y + 1, 0);
            m.scale(1.6F, 1.6F, 1.0F);
            dh.drawTexture(m, 0, 0, 16, 0, 9, 9);
            if (tint == 0) {
                dh.drawTexture(m, 0, 0, 52, 0, 9, 9);
            } else {
                IconHud.beginSilhouette(tint);
                try {
                    dh.drawTexture(m, 0, 0, 52, 0, 9, 9);
                } finally {
                    IconHud.endSilhouette();
                }
            }
            m.pop();
            RenderSystem.color4f(1.0F, 1.0F, 1.0F, 1.0F);
        };
    }

    /** ドラゴンの体力バー(一部)。tint = 0 なら普通、border != 0 なら縁 */
    static Cell bossBar(final int tint, final int border) {
        return (dh, m, x, y) -> {
            int bx = x - 8;
            int by = y + 6;
            int w = 32;
            mc().getTextureManager().bindTexture(BARS);
            RenderSystem.enableBlend();
            dh.drawTexture(m, bx, by, 0, 0, w, 5);
            if (tint == 0) {
                dh.drawTexture(m, bx, by, 0, 5, w * 3 / 4, 5);
            } else {
                IconHud.beginSilhouette(tint);
                try {
                    dh.drawTexture(m, bx, by, 0, 5, w * 3 / 4, 5);
                } finally {
                    IconHud.endSilhouette();
                }
            }
            RenderSystem.color4f(1.0F, 1.0F, 1.0F, 1.0F);
            if (border != 0) {
                DrawableHelper.fill(m, bx - 1, by - 1, bx + w + 1, by, border);
                DrawableHelper.fill(m, bx - 1, by + 5, bx + w + 1, by + 6, border);
                DrawableHelper.fill(m, bx - 1, by, bx, by + 5, border);
                DrawableHelper.fill(m, bx + w, by, bx + w + 1, by + 5, border);
            }
        };
    }

    /** 食料のアイコン(金の縁 = 隠し満腹度)と上の消耗度の線 */
    static Cell food() {
        return (dh, m, x, y) -> {
            mc().getTextureManager().bindTexture(DrawableHelper.GUI_ICONS_TEXTURE);
            RenderSystem.enableBlend();
            m.push();
            m.translate(x + 1, y + 2, 0);
            m.scale(1.6F, 1.6F, 1.0F);
            IconHud.beginSilhouette(GOLD);
            try {
                dh.drawTexture(m, -1, 0, 52, 27, 9, 9);
                dh.drawTexture(m, 1, 0, 52, 27, 9, 9);
                dh.drawTexture(m, 0, -1, 52, 27, 9, 9);
                dh.drawTexture(m, 0, 1, 52, 27, 9, 9);
            } finally {
                IconHud.endSilhouette();
            }
            dh.drawTexture(m, 0, 0, 16, 27, 9, 9);
            dh.drawTexture(m, 0, 0, 52, 27, 9, 9);
            m.pop();
            RenderSystem.color4f(1.0F, 1.0F, 1.0F, 1.0F);
            DrawableHelper.fill(m, x, y - 2, x + 16, y - 1, 0xE0FFFFFF);
            DrawableHelper.fill(m, x, y - 2, x + 6, y - 1, 0xE0707070);
        };
    }

    /** 枠で囲んだブロック(幽霊ブロック) */
    static Cell framed(final Item item, final int color) {
        final ItemStack stack = new ItemStack(item);
        return (dh, m, x, y) -> {
            mc().getItemRenderer().renderGuiItemIcon(stack, x, y);
            DrawableHelper.fill(m, x - 2, y - 2, x + 18, y - 1, color);
            DrawableHelper.fill(m, x - 2, y + 17, x + 18, y + 18, color);
            DrawableHelper.fill(m, x - 2, y - 1, x - 1, y + 17, color);
            DrawableHelper.fill(m, x + 17, y - 1, x + 18, y + 17, color);
        };
    }

    // ------------------------------------------------------------ 機能ごとの見本

    static Preview boat() {
        return cells(new String[]{"投げてよい", "待つ", "乗り直す", "F3+C"},
                ring(Items.OAK_BOAT, GREEN, "+3", 0.85D, GREEN),
                ring(Items.OAK_BOAT, YELLOW, null, Double.NaN, 0),
                ring(Items.OAK_BOAT, RED, null, Double.NaN, 0),
                ring(Items.OAK_BOAT, BLUE, null, Double.NaN, 0));
    }

    static Preview attack() {
        return cells(new String[]{"フル", "ほぼフル", "早すぎ"},
                ring(Items.IRON_SWORD, 0xFF40E060, "100✦", 0.6D, 0xFF50A0FF),
                ring(Items.IRON_SWORD, 0xFFFFD030, "95", 0.95D, 0xFFFFA030),
                ring(Items.IRON_SWORD, 0xFFFF4040, "70", 0.4D, 0xFF50A0FF));
    }

    static Preview breaking() {
        return cells(new String[]{"次で壊れる", "掘っている"},
                ring(Items.IRON_PICKAXE, 0xFF40E060, "1", 0.95D, 0xFF50E060),
                ring(Items.IRON_PICKAXE, 0xFFFFFFFF, "6", 0.4D, 0xFF50E060));
    }

    static Preview finder() {
        return (dh,m,x,y,w) -> {
            MinecraftClient mc=MinecraftClient.getInstance();String[] labels={"1個","2個以上","未描画"};
            for(int i=0;i<3;i++){
                int cx=x+(2*i+1)*w/6;
                dev.acedia.mcsrpractice.state.FinderPanel.badge(mc,m,dev.acedia.mcsrpractice.analysis.SilverfishFinder.Kind.SILVERFISH,cx-16,y+1,i<2,i==0?1:i==1?3:2,false);
                String li=Lang.t(labels[i]);mc.textRenderer.drawWithShadow(m,li,cx-mc.textRenderer.getWidth(li)/2F,y+38,LABEL);
            }return 51;
        };
    }

    static Preview barter() {
        return cells(new String[]{"交易中", "止まっている"},
                ring(Items.GOLD_INGOT, 0xFFFFD030, "2", 0.4D, 0xFFFFD030),
                ring(Items.GOLD_INGOT, 0xFF808080, null, 0.0D, 0xFFFFD030));
    }

    /** 無敵時間: 今の色の設定で描く */
    static Preview invul() {
        return (dh, m, x, y, w) -> {
            int tint = PracticeConfig.invulTint ? PracticeConfig.INVUL_COLOR : 0;
            return cells(new String[]{"いつも", "殴られた直後", "ドラゴン直後", "もう少し"},
                    heart(0), heart(tint), bossBar(tint, 0), bossBar(0, 0xFF40E060)).draw(dh, m, x, y, w);
        };
    }

    static Preview ghost() {
        return cells(new String[]{"ゴーストブロック"}, framed(Items.GLASS, 0xFFFF3CFF));
    }

    static Preview trajectoryDistance() { return StaticProjectileMore.distance(); }
    static Preview trajectoryPanel() { return StaticProjectileMore.panel(); }

    /** One Cycle の判定(カード wave): 上に波、下に噴水でのベッド爆破(OneCyclePreview) */
    static Preview wave() {
        return OneCyclePreview.preview();
    }

    /** 目標(カード mission): 右上の進み具合の丸と、達成したときのチャット(MissionPreview) */
    static Preview mission() {
        return MissionPreview.preview();
    }
}
