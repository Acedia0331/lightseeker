package dev.acedia.mcsrpractice.gui.ui;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.acedia.mcsrpractice.gui.ui.UiModel.Preview;
import dev.acedia.mcsrpractice.state.GhostItems;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawableHelper;
import net.minecraft.client.render.DiffuseLighting;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.potion.PotionUtil;
import net.minecraft.potion.Potions;
import net.minecraft.text.TranslatableText;
import net.minecraft.util.Identifier;

/**
 * ゴーストアイテム(カード ghostitem)の見本。8×6 に、インベントリを開いた画面(176×166)をそのまま縮めて描く。
 *
 * <pre>
 * ホットバーの 3 番目の鉄のツルハシが、サーバーにはあるのに見た目では消える(ゴーストアイテム)。
 * 食い違いが約0.5秒続くと(GhostItems: 5tick ごとに比べて 3 回続けて違ったら)空いて見える欄に紫の枠が出る。
 * そのあとクライアントがサーバーに合わせると、ツルハシが戻って枠もなくなる。
 * チェストなど BuiltinModelItemRenderer で描くアイテムは、インベントリと同じく奥行きの判定と GUI の光を有効にして描く。
 * 画面は InventoryScreen と同じ: 背景の暗い帯(renderBackground)、inventory.png、レシピ本のボタン、
 * 「クラフト」の文字、自分のモデル(drawEntity と同じ位置・大きさ 30)、欄のアイテムと数。
 * 枠は GhostItems.outline(16×16 の外側 1px、0xFFFF3CFF)をそのまま使う。
 * </pre>
 */
final class GhostItemPreview {
    private GhostItemPreview() {
    }

    private static final int COLS = 8, ROWS = 6;
    private static final int W = COLS * 16, H = ROWS * 16;
    private static final Identifier INVENTORY = new Identifier("minecraft", "textures/gui/container/inventory.png");
    private static final Identifier RECIPE_BUTTON = new Identifier("minecraft", "textures/gui/recipe_button.png");

    /** 1 ループ(ms) */
    private static final long PERIOD = 5000L;
    /** 見た目だけツルハシが消える(サーバーにはある) */
    private static final long DESYNC = 800L;
    /** 枠が出る(食い違いから約0.5秒: 5tick ごとに比べて 3 回続けて違ったら) */
    private static final long OUTLINE = DESYNC + 600L;
    /** クライアントがサーバーに合わせる(ツルハシが戻り、枠もなくなる) */
    private static final long RESYNC = 3400L;
    /** 鉄のツルハシのホットバーの欄(0 から数えて 2 = 3 番目) */
    private static final int PICKAXE_SLOT = 2;
    /** 手に持っている欄(ホットバーの 3 番目 = 鉄のツルハシ) */
    private static final int SELECTED = PICKAXE_SLOT;
    /** マウスの位置(モデルの足元から 50 上の点から見て、左へ dx・上へ dy。GUI の px) */
    private static final double MOUSE_DX = 45, MOUSE_DY = 30;
    /** 見本の座標で、マウスの方(画面の左)へ回す向き */
    private static final double TURN_SIGN = -1;
    /** オフハンド(焼き鮭 2 個) */
    private static final ItemStack OFFHAND = stack(Items.COOKED_SALMON, 2);

    private static final ItemStack[] HOTBAR = {
            stack(Items.SOUL_SAND, 64), stack(Items.IRON_AXE, 1), stack(Items.IRON_PICKAXE, 1),
            stack(Items.IRON_SHOVEL, 1), stack(Items.GRAVEL, 48), stack(Items.LAVA_BUCKET, 1),
            stack(Items.FIRE_CHARGE, 3), stack(Items.ENDER_EYE, 8), stack(Items.ENDER_PEARL, 8)};
    /** 持ち物(上の段から、左から) */
    private static final ItemStack[] MAIN = {
            stack(Items.SOUL_SAND, 48), stack(Items.GLOWSTONE, 16), stack(Items.CRYING_OBSIDIAN, 27),
            stack(Items.ARROW, 24), stack(Items.BLAZE_ROD, 2), stack(Items.OAK_PLANKS, 30),
            stack(Items.IRON_NUGGET, 56), stack(Items.CHEST, 1), stack(Items.WHITE_WOOL, 18),
            stack(Items.STICK, 2), stack(Items.CRAFTING_TABLE, 1), stack(Items.OAK_BOAT, 1),
            stack(Items.CROSSBOW, 1), fireResistance(), stack(Items.CRIMSON_PLANKS, 7),
            stack(Items.CRYING_OBSIDIAN, 4), stack(Items.NETHER_BRICKS, 37), stack(Items.IRON_INGOT, 2),
            fireResistance(), stack(Items.NETHER_BRICK, 15), stack(Items.LEATHER, 3),
            stack(Items.GOLD_INGOT, 2), stack(Items.BONE, 1), stack(Items.STRING, 5),
            stack(Items.IRON_SWORD, 1), stack(Items.GRAVEL, 25), stack(Items.ENDER_PEARL, 7)};

    private static ItemStack stack(Item item, int count) {
        return new ItemStack(item, count);
    }

    private static ItemStack fireResistance() {
        return PotionUtil.setPotion(new ItemStack(Items.POTION), Potions.FIRE_RESISTANCE);
    }

    private static MinecraftClient mc() {
        return MinecraftClient.getInstance();
    }

    static Preview preview() {
        return (dh, m, x, y, w) -> {
            long t = (long) (PreviewAnims.now() % PERIOD);
            boolean pickaxe = t < DESYNC || t >= RESYNC;
            boolean outline = t >= OUTLINE && t < RESYNC;
            PreviewScene s = new PreviewScene(w);
            int h;
            try {
                h = s.window(m, x, y, COLS, ROWS, PreviewScene.Sky.NETHER);
                PreviewScene.flat();
                // Screen.renderBackground(ワールドの上): 上 0xC0101010 → 下 0xD0101010
                fillGradient(m, W, H, 0xC0101010, 0xD0101010);
                // インベントリ(176×166)を高さ 96 に合わせて、真ん中に
                float sc = H / 166.0F;
                m.push();
                m.translate((W - 176 * sc) / 2.0F, 0, 0);
                m.scale(sc, sc, 1);
                drawScreen(m, pickaxe, outline);
                m.pop();
            } finally {
                s.close();
            }
            return h;
        };
    }

    /** InventoryScreen と同じ並び(画面の左上が 0, 0) */
    private static void drawScreen(MatrixStack m, boolean pickaxe, boolean outline) {
        PreviewScene.flat();
        mc().getTextureManager().bindTexture(INVENTORY);
        DrawableHelper.drawTexture(m, 0, 0, 0, 0, 0, 176, 166, 256, 256);
        // レシピ本のボタン(this.x + 104, this.height / 2 - 22 = 画面の上から 61)
        mc().getTextureManager().bindTexture(RECIPE_BUTTON);
        DrawableHelper.drawTexture(m, 104, 61, 0, 0, 0, 20, 18, 256, 256);
        // 「クラフト」(titleX 97, titleY 8、色 4210752)
        mc().textRenderer.draw(m, new TranslatableText("container.crafting"), 97, 8, 4210752);
        // 自分のモデル(InventoryScreen.drawEntity(x + 51, y + 75, 30, ...))。右手に鉄のツルハシ(見た目で消えている間は持たない)、左手に焼き鮭
        m.push();
        m.translate(51, 75, 0);
        m.scale(30 / 16.0F, 30 / 16.0F, 1);
        // マウスが画面の左上にあるときの向き(InventoryScreen.drawEntity: f = atan(dx / 40)、g = atan(dy / 40)。
        // 体は f × 20°、頭はさらに f × 20° マウスの方へ、頭は g × 20° 見上げる。全体の傾きは見本の奥行きと合わないので入れない)
        double f = Math.atan(MOUSE_DX / 40.0), g = Math.atan(MOUSE_DY / 40.0);
        MobModels.Pose p = MobModels.pose().still().turn(90 + TURN_SIGN * f * 20)
                .headYaw(TURN_SIGN * Math.toRadians(f * 20)).head(-Math.toRadians(g * 20))
                .holdRight(pickaxe ? HOTBAR[SELECTED] : ItemStack.EMPTY).holdLeft(OFFHAND);
        MobModels.biped(m, MobModels.Who.PLAYER, 0, 0, true, p);
        m.pop();
        OmniScene.gui(m, () -> {
            // HandledScreen と同じく、奥行きの判定と GUI の光を有効にして描く(チェストは 3D のモデルで描かれる)
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
            DiffuseLighting.enableGuiDepthLighting();
            for (int i = 0; i < MAIN.length; i++) {
                drawItem(MAIN[i], 8 + (i % 9) * 18, 84 + (i / 9) * 18);
            }
            // オフハンドの欄(PlayerScreenHandler: 77, 62)
            drawItem(OFFHAND, 77, 62);
            for (int i = 0; i < HOTBAR.length; i++) {
                if (i == PICKAXE_SLOT && !pickaxe) {
                    continue;
                }
                drawItem(HOTBAR[i], 8 + i * 18, 142);
            }
        });
        if (outline) {
            PreviewScene.flat();
            GhostItems.outline(m, 8 + PICKAXE_SLOT * 18, 142);
        }
    }

    private static void drawItem(ItemStack stack, int x, int y) {
        mc().getItemRenderer().renderGuiItemIcon(stack, x, y);
        mc().getItemRenderer().renderGuiItemOverlay(mc().textRenderer, stack, x, y);
    }

    private static void fillGradient(MatrixStack m, int w, int h, int top, int bottom) {
        for (int py = 0; py < h; py++) {
            double p = py / (double) (h - 1);
            int a = mix(top >>> 24, bottom >>> 24, p);
            int r = mix((top >> 16) & 255, (bottom >> 16) & 255, p);
            int g = mix((top >> 8) & 255, (bottom >> 8) & 255, p);
            int b = mix(top & 255, bottom & 255, p);
            DrawableHelper.fill(m, 0, py, w, py + 1, (a << 24) | (r << 16) | (g << 8) | b);
        }
    }

    private static int mix(int a, int b, double p) {
        return (int) Math.round(a + (b - a) * p);
    }
}
