package dev.acedia.mcsrpractice.gui.ui;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.acedia.mcsrpractice.analysis.SilverfishFinder.Kind;
import dev.acedia.mcsrpractice.analysis.SpawnerRenderer;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 説明文の行の頭に置くアイコン({icon:名前})。続けて書くと横に並ぶ */
final class DocIcons {
    private DocIcons() {
    }

    static final Pattern MARK = Pattern.compile("^\\{icon:([a-z_]+)\\}");
    /** アイコンの一辺(練習の記録のシード値のアイコンと同じ) */
    static final int SIZE = 8;
    /** アイコンの行の高さ(文字の行と同じ) */
    static final int ROW = 10;
    /** 文字の左端(アイコンの左端から。練習の記録のシード値と同じ) */
    static final int INDENT = 11;

    /** 1行の頭のアイコンと、その後ろの文字 */
    static final class Line {
        final List<UiModel.IconPainter> icons = new ArrayList<>();
        final String text;

        Line(String para) {
            Matcher mark = MARK.matcher(para);
            while (mark.find()) {
                UiModel.IconPainter icon = get(mark.group(1));
                if (icon == null) {
                    break;
                }
                icons.add(icon);
                para = para.substring(mark.end());
                mark = MARK.matcher(para);
            }
            text = para;
        }

        int indent() {
            return left(icons.size());
        }

        /** i 番目のアイコンの左端 */
        int left(int i) {
            int x = 0;
            for (UiModel.IconPainter icon : icons.subList(0, i)) {
                x += icon instanceof Seconds ? ((Seconds) icon).width() + INDENT - SIZE : INDENT;
            }
            return x;
        }
    }

    /** 名前に対応するアイコン。知らない名前は null(その行は文字だけで出す) */
    static UiModel.IconPainter get(String key) {
        switch (key) {
            case "chest":
                return item(Items.CHEST);
            case "gold_block":
                return item(Items.GOLD_BLOCK);
            case "iron_sword":
                return item(Items.IRON_SWORD);
            case "golden_helmet":
                return item(Items.GOLDEN_HELMET);
            case "seconds_green":
                return new Seconds(SpawnerRenderer.color(true, false));
            case "seconds_red":
                return new Seconds(SpawnerRenderer.color(true, true));
            case "seconds_gray":
                return new Seconds(SpawnerRenderer.color(false, false));
            // スポナーの枠の色(StateRenderer)と、対応する mob
            case "spawner_silverfish":
                return ringed(SPAWNER, Kind.SILVERFISH.color);
            case "spawner_blaze":
                return ringed(SPAWNER, Kind.BLAZE.color);
            case "spawner_magma_cube":
                return ringed(SPAWNER, Kind.MAGMA_CUBE.color);
            case "spawner_other":
                return ringed(SPAWNER, Kind.OTHER.color);
            case "silverfish":
            case "blaze":
            case "magma_cube":
            case "zombie":
                return MobModels.mobPainter(key);
            case "boots_green":
                return ringed(BOOTS, 0xFF40E060);
            case "boots_red":
                return ringed(BOOTS, 0xFFFF4040);
            case "compass_green":
                return ringed(COMPASS, 0xFF40E060);
            case "compass_red":
                return ringed(COMPASS, 0xFFFF4040);
            case "piglin_angry":
                return (m, x, y, s) -> MobModels.glowingPiglinIcon(m, x, y, s, MobModels.ANGRY);
            case "piglin_angry_no_gold":
                return (m, x, y, s) -> MobModels.glowingPiglinIcon(m, x, y, s, MobModels.ANGRY_NO_GOLD);
            default:
                return null;
        }
    }

    private static final ItemStack SPAWNER = new ItemStack(Items.SPAWNER);
    private static final ItemStack BOOTS = new ItemStack(Items.IRON_BOOTS);
    private static final ItemStack COMPASS = new ItemStack(Items.COMPASS);

    /** スポナーの上の秒数の色の見本(SpawnerRenderer と同じ色)。幅は文字の幅 */
    private static final class Seconds implements UiModel.IconPainter {
        private static final String TEXT = "5.0s";
        private final int color;

        Seconds(int color) {
            this.color = color;
        }

        int width() {
            return MinecraftClient.getInstance().textRenderer.getWidth(TEXT);
        }

        @Override
        public void paint(net.minecraft.client.util.math.MatrixStack m, int x, int y, int s) {
            MinecraftClient.getInstance().textRenderer.drawWithShadow(m, TEXT, x, y, color);
        }
    }

    private static final int[][] RING = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}, {-1, -1}, {1, -1}, {-1, 1}, {1, 1}};

    /**
     * 色の縁取りのアイコン(スポナーの枠・同期状態。ゲーム中と同じ)。IconHud.itemWithRing は 16px 用で、
     * 深度を消すために画面の切り抜きを使い替えるので使わない。縁は 1px ずつずらした一色の形を奥(z -30)に描く
     */
    private static UiModel.IconPainter ringed(ItemStack item, int ring) {
        return (m, x, y, s) -> {
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
            dev.acedia.mcsrpractice.state.IconHud.beginSilhouette(ring);
            try {
                for (int[] o : RING) {
                    draw(item, x + o[0], y + o[1], -30.0F, s);
                }
            } finally {
                dev.acedia.mcsrpractice.state.IconHud.endSilhouette();
            }
            draw(item, x, y, 0.0F, s);
        };
    }

    private static void draw(ItemStack stack, int x, int y, float z, int s) {
        RenderSystem.pushMatrix();
        try {
            RenderSystem.translatef(x, y, z);
            RenderSystem.scalef(s / 16.0F, s / 16.0F, 1.0F);
            MinecraftClient.getInstance().getItemRenderer().renderGuiItemIcon(stack, 0, 0);
        } finally {
            RenderSystem.popMatrix();
        }
    }

    private static UiModel.IconPainter item(Item it) {
        final ItemStack stack = new ItemStack(it);
        return (m, x, y, s) -> {
            // チェストなどの立体のアイテムは深度テストが要る(見本の描画で切れたままのことがある)
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
            draw(stack, x, y, 0.0F, s);
        };
    }
}
