package dev.acedia.mcsrpractice.gui.ui;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.acedia.mcsrpractice.Lang;
import dev.acedia.mcsrpractice.config.PracticeConfig;
import dev.acedia.mcsrpractice.state.DamageWaveHud;
import dev.acedia.mcsrpractice.state.HudLayout;
import dev.acedia.mcsrpractice.state.HudLayout.Element;
import dev.acedia.mcsrpractice.state.IconHud;
import net.minecraft.client.gui.DrawableHelper;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.text.LiteralText;
import net.minecraft.util.Identifier;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static dev.acedia.mcsrpractice.gui.ui.UiStyle.*;

/**
 * HUD配置。この mod の HUD を、実際の画面の上で動かす。
 *
 * <pre>
 * 背景: ワールドの中 = 今いるワールドをそのまま / 外 = タイトル画面のパノラマに、バニラのホットバーと体力を重ねる。
 * 開いている間は本物の表示を止めて、見本を描く(HudLayout.editing)。
 * 枠と名前は、カーソルを合わせたものと選んだものだけ。設定で OFF の表示は暗くする。
 * 操作: ドラッグ・矢印キーで移動、Shift で吸着なし(矢印は 10px)、Ctrl+Z で戻す。
 * 位置は「初期位置からのずれ」で保存するので、画面の大きさを変えても同じ辺からの距離が保たれる。
 * </pre>
 */
public class HudEditorScreen extends Screen {
    private static final Identifier WIDGETS = new Identifier("textures/gui/widgets.png");
    private static final Identifier ICONS = new Identifier("textures/gui/icons.png");
    private static final int NONE = Integer.MIN_VALUE;
    private static final int SNAP = 4;
    private static final int PANEL_W = 134;
    private static final int HEAD_H = 16;
    private static final int ROW = 15;
    private static final int BTN = 14;
    private static final int UNDO_MAX = 50;

    private static boolean snapOn = true;
    /** 動かしたパネルの位置(ゲームを閉じるまで覚えておく)。NONE = まだ動かしていない */
    private static int panelX = NONE;
    private static int panelY;

    private final Screen parent;
    private Element dragging;
    private Element selected;
    private boolean panelDragging;
    private int grabX;
    private int grabY;
    /** 吸着の線(今効いているもの) */
    private int guideX = NONE;
    private int guideY = NONE;
    /** パネルの四角 {x, y, 幅, 高さ} と、その中の押せる場所(描くたびに作り直す) */
    private int[] panel = {0, 0, 0, 0};
    /** 動かしていないときのパネルの位置。開いたとき・画面の大きさが変わったときに1回だけ決める */
    private int[] auto;
    private final List<Hit> hits = new ArrayList<>();
    /** 前の配置(Ctrl+Z で戻す) */
    private final Deque<Map<String, int[]>> undo = new ArrayDeque<>();
    private Map<String, int[]> beforeDrag;
    /** 矢印キーを続けて押した分は、まとめて1回で戻す */
    private long nudgeMs;

    private static final class Hit {
        final int[] r;
        final Runnable run;

        Hit(int x, int y, int w, int h, Runnable run) {
            this.r = new int[]{x, y, w, h};
            this.run = run;
        }
    }

    public HudEditorScreen(Screen parent) {
        super(new LiteralText(Lang.t("HUD配置")));
        this.parent = parent;
    }

    @Override
    protected void init() {
        HudLayout.editing = true;
        auto = null;
    }

    @Override
    public void removed() {
        HudLayout.editing = false;
    }

    @Override
    public void onClose() {
        HudLayout.editing = false;
        PracticeConfig.save();
        this.client.openScreen(parent);
    }

    // ------------------------------------------------------------ 描画

    @Override
    public void render(MatrixStack m, int mx, int my, float delta) {
        if (this.client.world == null) {
            titleBackground(m);
        }
        boolean onPanel = dragging == null && in(panel, mx, my);
        Element hover = dragging != null ? dragging : onPanel || panelDragging ? null : at(mx, my);
        for (Element e : Element.values()) {
            int[] r = HudLayout.rect(e, this.width, this.height);
            sample(m, e, r);
            if (!e.enabled()) {
                shade(m, frame(e));
            }
        }
        RenderSystem.pushMatrix();
        RenderSystem.translatef(0.0F, 0.0F, 300.0F);
        if (guideX != NONE) {
            DrawableHelper.fill(m, guideX, 0, guideX + 1, this.height, 0xC03FC8D8);
        }
        if (guideY != NONE) {
            DrawableHelper.fill(m, 0, guideY, this.width, guideY + 1, 0xC03FC8D8);
        }
        if (selected != null && selected != hover) {
            tag(m, selected, true);
        }
        if (hover != null) {
            tag(m, hover, hover == selected);
        }
        RenderSystem.popMatrix();
        hits.clear();
        if (dragging == null) {
            RenderSystem.pushMatrix();
            RenderSystem.translatef(0.0F, 0.0F, 400.0F);
            renderPanel(m, mx, my);
            RenderSystem.popMatrix();
        }
        super.render(m, mx, my, delta);
    }

    /** ワールドの外: ゲームに入っているタイトル画面の背景と、バニラのホットバー・体力・満腹度・経験値 */
    private void titleBackground(MatrixStack m) {
        TitleScreen.PANORAMA_CUBE_MAP.draw(this.client, 10.0F, 0.0F, 1.0F);
        RenderSystem.enableAlphaTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.color4f(1.0F, 1.0F, 1.0F, 1.0F);
        int cx = this.width / 2;
        int h = this.height;
        this.client.getTextureManager().bindTexture(WIDGETS);
        DrawableHelper.drawTexture(m, cx - 91, h - 22, 0.0F, 0.0F, 182, 22, 256, 256);
        DrawableHelper.drawTexture(m, cx - 92, h - 23, 0.0F, 22.0F, 24, 22, 256, 256);
        this.client.getTextureManager().bindTexture(ICONS);
        DrawableHelper.drawTexture(m, cx - 91, h - 29, 0.0F, 64.0F, 182, 5, 256, 256);
        for (int i = 0; i < 10; i++) {
            DrawableHelper.drawTexture(m, cx - 91 + i * 8, h - 39, 16.0F, 0.0F, 9, 9, 256, 256);
            DrawableHelper.drawTexture(m, cx - 91 + i * 8, h - 39, 52.0F, 0.0F, 9, 9, 256, 256);
            DrawableHelper.drawTexture(m, cx + 82 - i * 8, h - 39, 16.0F, 27.0F, 9, 9, 256, 256);
            DrawableHelper.drawTexture(m, cx + 82 - i * 8, h - 39, 52.0F, 27.0F, 9, 9, 256, 256);
        }
    }

    /** 枠と名前の札(枠の上。上に場所がなければ下) */
    private void tag(MatrixStack m, Element e, boolean active) {
        int[] r = frame(e);
        outline(m, r[0] - 1, r[1] - 1, r[0] + r[2] + 1, r[1] + r[3] + 1, active || e == dragging ? ACCENT : 0xFFC9CFD6);
        String name = Lang.t(e.label);
        int w = this.textRenderer.getWidth(name) + 8;
        int x = Math.max(0, Math.min(r[0] - 1, this.width - w));
        int y = r[1] - 14 >= 0 ? r[1] - 14 : r[1] + r[3] + 2;
        box(m, x, y, x + w, y + 12, PANEL);
        this.textRenderer.draw(m, name, x + 4, y + 2, active || e == dragging ? ACCENT : TEXT);
    }

    private static void shade(MatrixStack m, int[] r) {
        RenderSystem.pushMatrix();
        RenderSystem.translatef(0.0F, 0.0F, 280.0F);
        DrawableHelper.fill(m, r[0], r[1], r[0] + r[2], r[1] + r[3], 0xB0151A20);
        RenderSystem.popMatrix();
    }

    private void renderPanel(MatrixStack m, int mx, int my) {
        String[][] keys = {{Lang.t("Shift+ドラッグ"), Lang.t("吸着なし")}, {Lang.t("矢印キー"), Lang.t("1px移動")}, {"Ctrl+Z", Lang.t("元に戻す")}};
        Element[] es = Element.values();
        int body = HEAD_H + 3 + es.length * ROW + 3 + BTN + 6 + BTN + 3 + BTN + 3 + BTN + 4;
        // 操作の説明は、縦に入るときだけ
        boolean help = body + keys.length * 10 + 4 + 8 <= this.height;
        int h = body + (help ? keys.length * 10 + 4 : 0);
        place(h);
        int x = panel[0];
        int y = panel[1];
        int x2 = x + PANEL_W;
        box(m, x, y, x2, y + h, 0xF0111418);
        outline(m, x, y, x2, y + h, LINE2);
        boolean head = panelDragging || in(new int[]{x, y, PANEL_W, HEAD_H}, mx, my);
        this.textRenderer.draw(m, Lang.t("HUD配置"), x + 8, y + 4, TEXT);
        // つかめる所の印
        for (int i = 0; i < 3; i++) {
            DrawableHelper.fill(m, x2 - 18, y + 5 + i * 3, x2 - 8, y + 6 + i * 3, head ? MUTED : LINE2);
        }
        DrawableHelper.fill(m, x + 1, y + HEAD_H, x2 - 1, y + HEAD_H + 1, LINE);
        int cy = y + HEAD_H + 3;
        for (Element e : es) {
            boolean sel = e == selected;
            boolean hv = in(new int[]{x + 4, cy, PANEL_W - 8, ROW - 1}, mx, my);
            if (sel || hv) {
                box(m, x + 4, cy, x2 - 4, cy + ROW - 1, sel ? 0xFF1F262F : 0xFF181D24);
            }
            if (sel) {
                DrawableHelper.fill(m, x + 4, cy + 2, x + 6, cy + ROW - 3, ACCENT);
            }
            RenderSystem.pushMatrix();
            RenderSystem.translatef(x + 9, cy + 1, 0.0F);
            RenderSystem.scalef(0.75F, 0.75F, 1.0F);
            this.client.getItemRenderer().renderGuiItemIcon(new ItemStack(icon(e)), 0, 0);
            RenderSystem.popMatrix();
            this.textRenderer.draw(m, trim(Lang.t(e.label), PANEL_W - 34), x + 25, cy + 3, sel ? ACCENT : e.enabled() ? TEXT : DIM);
            hits.add(new Hit(x + 4, cy, PANEL_W - 8, ROW - 1, () -> selected = e));
            cy += ROW;
        }
        cy += 3;
        boolean moved = selected != null && PracticeConfig.hudOffsets.containsKey(selected.id);
        button(m, Lang.t("初期位置に戻す"), x + 6, cy, PANEL_W - 12, moved, false, mx, my, () -> {
            remember();
            HudLayout.setOffset(selected, 0, 0);
        });
        cy += BTN + 6;
        DrawableHelper.fill(m, x + 6, cy - 4, x2 - 6, cy - 3, LINE);
        this.textRenderer.draw(m, Lang.t("吸着"), x + 8, cy + 3, snapOn ? TEXT : MUTED);
        toggle(m, x2 - 28, cy + 2, snapOn ? 1.0F : 0.0F);
        hits.add(new Hit(x + 4, cy, PANEL_W - 8, BTN, () -> snapOn = !snapOn));
        cy += BTN + 3;
        button(m, Lang.t("全て初期位置に戻す"), x + 6, cy, PANEL_W - 12, !PracticeConfig.hudOffsets.isEmpty(), false, mx, my, () -> {
            remember();
            PracticeConfig.hudOffsets.clear();
        });
        cy += BTN + 3;
        button(m, Lang.t("完了"), x + 6, cy, PANEL_W - 12, true, true, mx, my, this::onClose);
        cy += BTN + 5;
        if (help) {
            int kw = 0;
            for (String[] k : keys) {
                kw = Math.max(kw, this.textRenderer.getWidth(k[0]));
            }
            for (String[] k : keys) {
                this.textRenderer.draw(m, k[0], x + 8, cy, MUTED);
                this.textRenderer.draw(m, trim(k[1], PANEL_W - kw - 22), x + 8 + kw + 6, cy, DIM);
                cy += 10;
            }
        }
    }

    private void button(MatrixStack m, String s, int x, int y, int w, boolean on, boolean main, int mx, int my, Runnable run) {
        boolean hv = on && in(new int[]{x, y, w, BTN}, mx, my);
        box(m, x, y, x + w, y + BTN, main ? (hv ? 0xFF1E7480 : 0xFF155C66) : hv ? 0xFF262D36 : 0xFF1B2027);
        outline(m, x, y, x + w, y + BTN, main ? ACCENT : LINE2);
        String t = trim(s, w - 6);
        this.textRenderer.draw(m, t, x + (w - this.textRenderer.getWidth(t)) / 2.0F, y + 3, !on ? DIM : main ? 0xFFFFFFFF : TEXT);
        if (on) {
            hits.add(new Hit(x, y, w, BTN, run));
        }
    }

    /** パネルの置き場所。動かしていなければ、表示と重ならない所(左上 → 真ん中 → 右上 → 左の真ん中)に */
    private void place(int h) {
        if (panelX == NONE && auto == null) {
            int[][] spots = {{8, 8}, {(this.width - PANEL_W) / 2, Math.max(4, (this.height - h) / 2 - 20)}, {this.width - PANEL_W - 8, 17},
                    {8, (this.height - h) / 2}};
            auto = spots[0];
            for (int[] s : spots) {
                boolean clear = true;
                for (Element e : Element.values()) {
                    int[] r = frame(e);
                    clear &= s[0] >= r[0] + r[2] || s[0] + PANEL_W <= r[0] || s[1] >= r[1] + r[3] || s[1] + h <= r[1];
                }
                if (clear) {
                    auto = s;
                    break;
                }
            }
        }
        int x = panelX == NONE ? auto[0] : panelX;
        int y = panelX == NONE ? auto[1] : panelY;
        panel = new int[]{Math.max(0, Math.min(this.width - PANEL_W, x)), Math.max(0, Math.min(this.height - h, y)), PANEL_W, h};
    }

    private String trim(String s, int w) {
        if (this.textRenderer.getWidth(s) <= w) {
            return s;
        }
        return this.textRenderer.trimToWidth(s, Math.max(0, w - this.textRenderer.getWidth("…"))) + "…";
    }

    private static Item icon(Element e) {
        switch (e) {
            case STRIP:
                return Items.OAK_BOAT;
            case DISTANCE:
                return Items.ENDER_PEARL;
            case MISSION:
                return Items.ENCHANTING_TABLE;
            case WAVE:
            default:
                return Items.RED_BED;
        }
    }

    /** 見本の中身に合わせた枠 {x, y, 幅, 高さ}。つかむ範囲も同じ */
    private int[] frame(Element e) {
        int[] r = HudLayout.rect(e, this.width, this.height);
        switch (e) {
            case STRIP:
                return new int[]{r[0] + 22, r[1], r[2] - 22, r[3]};
            case DISTANCE: {
                int w = Math.max(this.textRenderer.getWidth(Lang.t("§dハング中 ×1")), 18 + this.textRenderer.getWidth("34.6"));
                return new int[]{r[0], r[1] + 12, w + 4, r[3] - 12};
            }
            case MISSION: {
                int w = this.textRenderer.getWidth("●●●○○") + 4;
                return new int[]{r[0] + r[2] - w, r[1] + 1, w, r[3] - 2};
            }
            default:
                return r;
        }
    }

    /** 表示ごとの見本(実際の表示と同じ描き方) */
    private void sample(MatrixStack m, Element e, int[] r) {
        int x = r[0];
        int y = r[1];
        int w = r[2];
        try {
            switch (e) {
                case STRIP: {
                    // 右から: ボート測量のアイ・攻撃の判定・燃焼時間
                    // 特定率の文字の幅だけ空けるのも、実際の表示と同じ
                    int out = Math.max(0, (int) Math.ceil((this.textRenderer.getWidth("94%→99%") * 0.75D - 16.0D) / 2.0D));
                    int ix = x + w - 16 - Math.max(10, out - 4);
                    int iy = y + 4; // 実際のアイコン列と同じ高さ(枠の上から 4)
                    this.client.getItemRenderer().renderGuiItemIcon(new ItemStack(Items.ENDER_EYE), ix, iy);
                    IconHud.small(this.client, new ItemStack(Items.OAK_BOAT), ix + 8, iy + 8);
                    IconHud.badge(this.client, new ItemStack(Items.IRON_BOOTS), ix + 17, iy, true);
                    IconHud.badge(this.client, new ItemStack(Items.COMPASS), ix + 17, iy + 8, true);
                    IconHud.number(m, this.textRenderer, "+3", ix, iy, 0xFFFFFF);
                    IconHud.certaintyLabel(m, this.textRenderer, "94%", "99%", false, false, ix, iy);
                    ix -= Math.max(20, 18 + out);
                    ix -= IconHud.attackIcon(m, this.client, this.textRenderer, new ItemStack(Items.IRON_SWORD), true, 1.0F,
                            true, false, false, 2.8D, ix, iy);
                    IconHud.itemWithLevelRing(this.client, new ItemStack(Items.FIRE_CHARGE), ix, iy, 0xFFFF7010, 0.6D);
                    IconHud.number(m, this.textRenderer, "120", ix, iy, 0xFFB060);
                    break;
                }
                case DISTANCE:
                    this.textRenderer.drawWithShadow(m, Lang.t("§dハング中 ×1"), x + 2, y + 14, 0xFFFFFF);
                    this.client.getItemRenderer().renderGuiItemIcon(new ItemStack(Items.ENDER_PEARL), x + 2, y + 26);
                    this.textRenderer.drawWithShadow(m, "34.6", x + 20, y + 30, 0xFFFFFF);
                    break;
                case MISSION: {
                    String s = "●●●○○";
                    int sx = x + w - 2 - this.textRenderer.getWidth(s);
                    DrawableHelper.fill(m, sx - 2, y + 1, x + w, y + 12, 0x50000000);
                    this.textRenderer.drawWithShadow(m, s, sx, y + 3, 0xFFC830);
                    break;
                }
                case WAVE: {
                    float[] past = new float[30];
                    float[] fut = new float[40];
                    for (int k = 0; k < 70; k++) {
                        float v = (float) (3.0D + Math.exp(-Math.pow((k - 48) / 5.0D, 2)) * 55.0D);
                        if (k < 30) {
                            past[k] = v;
                        } else {
                            fut[k - 30] = v;
                        }
                    }
                    DamageWaveHud.draw(m, this.textRenderer, x + 1, y + 12, w - 2, 22, past, past, fut, 40.0F);
                    break;
                }
                default:
                    break;
            }
        } catch (RuntimeException ignored) {
            // 見本が描けなくても、枠と操作は使える
        }
    }

    // ------------------------------------------------------------ 操作

    private static boolean in(int[] r, double mx, double my) {
        return inside(mx, my, r[0], r[1], r[0] + r[2], r[1] + r[3]);
    }

    private Element at(double mx, double my) {
        if (selected != null && in(frame(selected), mx, my)) {
            return selected; // 重なっているときは、選んでいるものを優先
        }
        Element[] es = Element.values();
        for (int i = es.length - 1; i >= 0; i--) {
            if (in(frame(es[i]), mx, my)) {
                return es[i];
            }
        }
        return null;
    }

    private static Map<String, int[]> copy() {
        Map<String, int[]> c = new HashMap<>();
        PracticeConfig.hudOffsets.forEach((k, v) -> c.put(k, v.clone()));
        return c;
    }

    private void remember() {
        remember(copy());
    }

    private void remember(Map<String, int[]> before) {
        undo.push(before);
        if (undo.size() > UNDO_MAX) {
            undo.removeLast();
        }
        nudgeMs = 0L;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button != 0) {
            return true;
        }
        if (in(panel, mx, my)) {
            for (Hit h : new ArrayList<>(hits)) {
                if (in(h.r, mx, my)) {
                    PracticeUi.playClick();
                    h.run.run();
                    PracticeConfig.save();
                    return true;
                }
            }
            if (my < panel[1] + HEAD_H) {
                panelDragging = true;
                grabX = (int) mx - panel[0];
                grabY = (int) my - panel[1];
            }
            return true;
        }
        selected = at(mx, my);
        if (selected != null) {
            int[] r = HudLayout.rect(selected, this.width, this.height);
            dragging = selected;
            beforeDrag = copy();
            grabX = (int) mx - r[0];
            grabY = (int) my - r[1];
        }
        return true;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (panelDragging) {
            panelX = (int) mx - grabX;
            panelY = (int) my - grabY;
            return true;
        }
        if (dragging == null) {
            return super.mouseDragged(mx, my, button, dx, dy);
        }
        int[] r = HudLayout.rect(dragging, this.width, this.height);
        int[] f = frame(dragging);
        int x = (int) mx - grabX;
        int y = (int) my - grabY;
        guideX = NONE;
        guideY = NONE;
        if (snapOn && !hasShiftDown()) {
            // 見えている枠で合わせる
            int ox = f[0] - r[0];
            int oy = f[1] - r[1];
            int[] sx = snap(x + ox, f[2], targets(true));
            int[] sy = snap(y + oy, f[3], targets(false));
            x = sx[0] - ox;
            y = sy[0] - oy;
            guideX = sx[1];
            guideY = sy[1];
        }
        move(dragging, x, y);
        return true;
    }

    /** 画面の中に収めて置く */
    private void move(Element e, int x, int y) {
        int[] d = e.defaultRect(this.width, this.height);
        x = Math.max(0, Math.min(this.width - d[2], x));
        y = Math.max(0, Math.min(this.height - d[3], y));
        HudLayout.setOffset(e, x - d[0], y - d[1]);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        if (panelDragging) {
            panelDragging = false;
            panelX = panel[0]; // 画面の外へ引っ張った分は捨てる
            panelY = panel[1];
            return true;
        }
        if (dragging == null) {
            return super.mouseReleased(mx, my, button);
        }
        if (!Arrays.equals(beforeDrag.get(dragging.id), PracticeConfig.hudOffsets.get(dragging.id))) {
            remember(beforeDrag);
        }
        dragging = null;
        guideX = NONE;
        guideY = NONE;
        PracticeConfig.save();
        return true;
    }

    /** 吸着する線: 画面の端と真ん中・ホットバーの端・ほかの表示の端 */
    private List<Integer> targets(boolean horizontal) {
        List<Integer> t = new ArrayList<>(horizontal
                ? Arrays.asList(0, this.width, this.width / 2, this.width / 2 - 91, this.width / 2 + 91)
                : Arrays.asList(0, this.height, this.height / 2, this.height - 22, this.height - 39));
        for (Element e : Element.values()) {
            if (e != dragging) {
                int[] r = frame(e);
                int i = horizontal ? 0 : 1;
                t.add(r[i]);
                t.add(r[i] + r[i + 2]);
            }
        }
        return t;
    }

    /** 始まり・真ん中・終わりのどれかが線に 4px 以内なら合わせる。{新しい位置, 線(なければ NONE)} */
    static int[] snap(int pos, int size, List<Integer> lines) {
        int best = SNAP + 1;
        int bestPos = pos;
        int bestLine = NONE;
        for (int line : lines) {
            for (int shift : new int[]{0, size / 2, size}) {
                int d = Math.abs(pos + shift - line);
                if (d < best) {
                    best = d;
                    bestPos = line - shift;
                    bestLine = line;
                }
            }
        }
        return new int[]{bestPos, bestLine};
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == 90 && (modifiers & 2) != 0) { // Ctrl+Z
            if (dragging == null && !undo.isEmpty()) {
                PracticeConfig.hudOffsets.clear();
                PracticeConfig.hudOffsets.putAll(undo.pop());
                nudgeMs = 0L;
                PracticeConfig.save();
            }
            return true;
        }
        if (selected != null && dragging == null && keyCode >= 262 && keyCode <= 265) { // → ← ↓ ↑
            int step = (modifiers & 1) != 0 ? 10 : 1; // Shift
            int[] r = HudLayout.rect(selected, this.width, this.height);
            long now = net.minecraft.util.Util.getMeasuringTimeMs();
            if (now - nudgeMs > 1000L) {
                remember();
            }
            nudgeMs = now;
            move(selected, r[0] + (keyCode == 262 ? step : keyCode == 263 ? -step : 0), r[1] + (keyCode == 264 ? step : keyCode == 265 ? -step : 0));
            PracticeConfig.save();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }
}
