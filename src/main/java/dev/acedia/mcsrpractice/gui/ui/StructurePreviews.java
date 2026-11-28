package dev.acedia.mcsrpractice.gui.ui;

import dev.acedia.mcsrpractice.gui.ui.SeedConditionUi.Dim;
import dev.acedia.mcsrpractice.gui.ui.UiModel.Preview;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawableHelper;
import net.minecraft.client.texture.AbstractTexture;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.List;

/**
 * SeedPicker の構造物の見本(斜め上から)。
 *
 * <pre>
 * 本物の 1.16.1 のワールドから切り取った地形を、目標の見本と同じ見え方(斜め上から)で絵にしたもの(512 × 384)。
 * 8 × 6 マスの窓に縮めて描く。同梱の PNG ではなくゲームの中でテクスチャから描く(SeedScenes)。
 * 廃要塞は型ごとに 1 枚あり、選んでいる型(選んでいなければ全部)を 2.5 秒ずつ順に出す。村は種類によらず 1 枚。
 * 大きいもの(村・廃要塞・ネザー要塞)は一部分だけを映す。
 * </pre>
 */
final class StructurePreviews {
    private StructurePreviews() {
    }

    private static final long STEP = 2500L;

    /** 構造物の見本。廃要塞は選んでいる型を順に */
    static Preview of(String id) {
        return (dh, m, x, y, w) -> draw(m, x, y, w, id, selected(id));
    }

    /** 型によらない行の見本。廃要塞はハウジングの絵を、型の名前なしで出す */
    static Preview plain(String id) {
        return id.equals("bastion") ? kind(id, "housing") : of(id);
    }

    /** 型を 1 つに決めた見本(廃要塞の型ごとの行) */
    static Preview kind(String id, String kind) {
        List<String> one = new ArrayList<>();
        one.add(kind);
        return (dh, m, x, y, w) -> draw(m, x, y, w, id, one);
    }

    /**
     * オーバーワールドの見出しの見本: 村・埋もれた宝・沈没船・砂漠のピラミッド・廃ポータルを縦長に切り出して横に並べる。
     */
    static Preview overworld() {
        return (dh, m, x, y, w) -> {
            MinecraftClient mc = MinecraftClient.getInstance();
            try (PreviewScene s = new PreviewScene(w)) {
                int h = s.window(m, x, y, 8, 6, PreviewScene.Sky.OVERWORLD);
                for (int i = 0; i < OW.length; i++) {
                    int px = i * (OW_W + OW_GAP);
                    Identifier tex = SeedScenes.texture(OW[i]);
                    if (tex == null) {
                        continue;
                    }
                    mc.getTextureManager().bindTexture(tex);
                    AbstractTexture t = mc.getTextureManager().getTexture(tex);
                    if (t != null) {
                        t.setFilter(true, false);
                    }
                    com.mojang.blaze3d.systems.RenderSystem.color4f(1, 1, 1, 1);
                    int[] c = OW_CROP[i];
                    int ch = c[2], cw = ch * OW_W / 96;
                    DrawableHelper.drawTexture(m, px, 0, OW_W, 96, c[0] - cw / 2, c[1], cw, ch, 512, 384);
                }
                PreviewScene.flat();
                for (int i = 1; i < OW.length; i++) {
                    int gx = i * (OW_W + OW_GAP) - OW_GAP;
                    DrawableHelper.fill(m, gx, 0, gx + OW_GAP, 96, 0xFF000000);
                }
                return h;
            }
        };
    }

    /** 廃要塞の中項目・距離の見本: ハウジング・ステーブル・トレジャー・ブリッジを田の字に並べる */
    static Preview bastionGrid() {
        return (dh, m, x, y, w) -> {
            MinecraftClient mc = MinecraftClient.getInstance();
            try (PreviewScene s = new PreviewScene(w)) {
                int h = s.window(m, x, y, 8, 6, PreviewScene.Sky.NETHER);
                int tw = (128 - GRID_GAP) / 2, th = (96 - GRID_GAP) / 2;
                for (int i = 0; i < 4 && i < SeedConditionUi.BASTION.length; i++) {
                    Identifier tex = SeedScenes.texture("bastion_" + SeedConditionUi.BASTION[i]);
                    if (tex == null) {
                        continue;
                    }
                    mc.getTextureManager().bindTexture(tex);
                    AbstractTexture t = mc.getTextureManager().getTexture(tex);
                    if (t != null) {
                        t.setFilter(true, false);
                    }
                    com.mojang.blaze3d.systems.RenderSystem.color4f(1, 1, 1, 1);
                    int px = (i % 2) * (tw + GRID_GAP), py = (i / 2) * (th + GRID_GAP);
                    DrawableHelper.drawTexture(m, px, py, tw, th, GRID_CROP[0], GRID_CROP[1], 512 - GRID_CROP[0] * 2, 384 - GRID_CROP[1] * 2, 512, 384);
                }
                PreviewScene.flat();
                DrawableHelper.fill(m, tw, 0, tw + GRID_GAP, 96, 0xFF000000);
                DrawableHelper.fill(m, 0, th, 128, th + GRID_GAP, 0xFF000000);
                return h;
            }
        };
    }

    private static final int GRID_GAP = 2;
    /** 田の字の 1 枚で、512 × 384 の絵の外側を削る幅 {横, 縦} */
    private static final int[] GRID_CROP = {32, 24};

    private static final String[] OW = {"village", "buried_treasure", "shipwreck", "desert_pyramid", "ruined_portal"};
    private static final int OW_W = 24, OW_GAP = 2;
    /** 512 × 384 の絵から切り出す縦長の部分 {中心の x, 上の y, 高さ}(幅は高さの 1/4) */
    private static final int[][] OW_CROP = {{200, 60, 320}, {256, 70, 256}, {364, 20, 320}, {144, 60, 320}, {258, 0, 384}};

    private static List<String> selected(String id) {
        List<String> out = new ArrayList<>();
        if (!id.equals("bastion")) {
            return out;
        }
        List<String> kinds = SeedConditionUi.strings(SeedPickerUi.readPrefs(Dim.NETHER, id), "kinds");
        for (String k : SeedConditionUi.BASTION) {
            if (kinds.isEmpty() || kinds.contains(k)) {
                out.add(k);
            }
        }
        return out;
    }

    private static String label(String id, String kind) {
        for (int i = 0; i < SeedConditionUi.BASTION.length; i++) {
            if (SeedConditionUi.BASTION[i].equals(kind)) {
                return SeedConditionUi.BASTION_JA[i];
            }
        }
        return kind;
    }

    private static int draw(net.minecraft.client.util.math.MatrixStack m, int x, int y, int w, String id, List<String> kinds) {
        String kind = kinds.isEmpty() ? null : kinds.get((int) (PreviewAnims.now() / STEP % kinds.size()));
        // 同梱の PNG ではなく、ゲームの中でテクスチャから描いた絵(SeedScenes)
        Identifier tex = SeedScenes.texture(id + (kind == null ? "" : "_" + kind));
        MinecraftClient mc = MinecraftClient.getInstance();
        boolean nether = id.equals("bastion") || id.equals("fortress");
        try (PreviewScene s = new PreviewScene(w)) {
            int h = s.window(m, x, y, 8, 6, nether ? PreviewScene.Sky.NETHER : PreviewScene.Sky.OVERWORLD);
            if (tex != null) {
                mc.getTextureManager().bindTexture(tex);
                AbstractTexture t = mc.getTextureManager().getTexture(tex);
                if (t != null) {
                    t.setFilter(true, false);
                }
                com.mojang.blaze3d.systems.RenderSystem.color4f(1, 1, 1, 1);
                DrawableHelper.drawTexture(m, 0, 0, 128, 96, 0, 0, 512, 384, 512, 384);
            }
            PreviewScene.flat();
            if (kind != null && kinds.size() > 1) {
                String text = label(id, kind);
                int tw = MinecraftClient.getInstance().textRenderer.getWidth(text);
                DrawableHelper.fill(m, 2, 96 - 13, 2 + tw + 4, 96 - 2, 0x50000000);
                MinecraftClient.getInstance().textRenderer.drawWithShadow(m, text, 4, 96 - 11, 0xFFFFFF);
            }
            return h;
        }
    }
}
