package dev.acedia.mcsrpractice.gui.ui;

import dev.acedia.mcsrpractice.Lang;
import static dev.acedia.mcsrpractice.gui.ui.UiStyle.ACCENT;
import static dev.acedia.mcsrpractice.gui.ui.UiStyle.MUTED;
import static dev.acedia.mcsrpractice.gui.ui.UiStyle.ON_ACCENT;
import static dev.acedia.mcsrpractice.gui.ui.UiStyle.TEXT;
import static dev.acedia.mcsrpractice.gui.ui.PreviewScene.outline;
import dev.acedia.mcsrpractice.config.PracticeConfig;
import dev.acedia.mcsrpractice.state.DamageWaveHud;
import dev.acedia.mcsrpractice.state.HudLayout;
import dev.acedia.mcsrpractice.state.HudLayout.Element;
import dev.acedia.mcsrpractice.state.IconHud;
import net.minecraft.client.gui.DrawableHelper;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.text.LiteralText;

import java.util.ArrayList;
import java.util.List;

/**
 * HUD配置エディタ。この mod の HUD を画面の上でドラッグして置き直す。
 *
 * <pre>
 * 表示ごとに枠(初期位置の大きさ)と見本を描く。開いている間は本物の表示を止める(二重にならないように)。
 * ドラッグで移動。画面の端・真ん中・ホットバーの端・他の表示の端に 4px 以内で吸着(水色の線)。Shift で吸着なし。
 * 右クリックでその表示だけ初期位置へ。下のバー: 吸着 ON/OFF / 全部初期位置 / 完了(Esc でも閉じる)。
 * 位置は「初期位置からのずれ」で保存するので、画面の大きさを変えても同じ辺からの距離が保たれる。
 * </pre>
 */
public class HudEditorScreen extends Screen {
    private static final int SNAP = 4;
    private static boolean snapOn = true;

    private final Screen parent;
    private Element dragging;
    private int grabX;
    private int grabY;
    private Element selected;
    /** 吸着の線(このフレームで効いているもの) */
    private int guideX = Integer.MIN_VALUE;
    private int guideY = Integer.MIN_VALUE;
    private final List<int[]> buttons = new ArrayList<>();

    public HudEditorScreen(Screen parent) {
        super(new LiteralText(Lang.t("HUD配置")));
        this.parent = parent;
    }

    @Override
    protected void init() {
        HudLayout.editing = true;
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
        DrawableHelper.fill(m, 0, 0, this.width, this.height, 0x30000000);
        // ホットバーの位置(目安)
        int hx = this.width / 2 - 91;
        int hy = this.height - 22;
        outline(m, hx, hy, hx + 182, hy + 22, 0x60FFFFFF);
        if (guideX != Integer.MIN_VALUE) {
            DrawableHelper.fill(m, guideX, 0, guideX + 1, this.height, 0xC03FC8D8);
        }
        if (guideY != Integer.MIN_VALUE) {
            DrawableHelper.fill(m, 0, guideY, this.width, guideY + 1, 0xC03FC8D8);
        }
        Element hover = dragging != null ? dragging : at(mx, my);
        for (Element e : Element.values()) {
            int[] r = HudLayout.rect(e, this.width, this.height);
            boolean active = e == hover || e == selected;
            DrawableHelper.fill(m, r[0], r[1], r[0] + r[2], r[1] + r[3], active ? 0x303FC8D8 : 0x18FFFFFF);
            sample(m, e, r);
            if (active) {
                outline(m, r[0], r[1], r[0] + r[2], r[1] + r[3], ACCENT);
                // 四隅の取っ手
                for (int[] c : new int[][]{{r[0], r[1]}, {r[0] + r[2], r[1]}, {r[0], r[1] + r[3]}, {r[0] + r[2], r[1] + r[3]}}) {
                    DrawableHelper.fill(m, c[0] - 2, c[1] - 2, c[0] + 2, c[1] + 2, ACCENT);
                }
            } else {
                dashed(m, r[0], r[1], r[0] + r[2], r[1] + r[3], 0x90FFFFFF);
            }
            // 名前の札(枠の上。上に場所がなければ下)
            String name = Lang.t(e.label);
            int tw = this.textRenderer.getWidth(name) + 6;
            int ty = r[1] - 11 >= 0 ? r[1] - 11 : r[1] + r[3] + 1;
            int tx = Math.min(r[0], this.width - tw);
            DrawableHelper.fill(m, tx, ty, tx + tw, ty + 10, active ? ACCENT : 0xA0000000);
            this.textRenderer.draw(m, name, tx + 3, ty + 1, active ? 0xFF06252A : 0xFFC9CFD6);
        }
        renderToolbar(m, mx, my);
        super.render(m, mx, my, delta);
    }

    /** 下のバー。HUD の枠と重ならない場所(右下 → 上の真ん中 → 左の真ん中)に置く */
    private void renderToolbar(MatrixStack m, int mx, int my) {
        buttons.clear();
        String[] labels = {Lang.t("吸着 %s", snapOn ? "ON" : "OFF"), Lang.t("全部初期位置"), Lang.t("完了")};
        String hint = Lang.t("ドラッグで移動 / 右クリックで初期位置 / Shift で吸着なし");
        int pad = 4;
        int bw = pad;
        for (String l : labels) {
            bw += this.textRenderer.getWidth(l) + 12 + pad;
        }
        int w = Math.max(bw, this.textRenderer.getWidth(hint) + 8);
        int h = 34;
        int[][] spots = {{this.width - w - 4, this.height - h - 4}, {(this.width - w) / 2, 4}, {4, (this.height - h) / 2}};
        int[] at = spots[0];
        for (int[] s : spots) {
            if (!overlapsAny(s[0], s[1], w, h)) {
                at = s;
                break;
            }
        }
        int x = at[0];
        int y = at[1];
        DrawableHelper.fill(m, x, y, x + w, y + h, 0xE0111418);
        outline(m, x, y, x + w, y + h, 0xFF2A3038);
        this.textRenderer.draw(m, hint, x + 4, y + 3, MUTED);
        int bx = x + pad;
        int by = y + 15;
        for (int i = 0; i < labels.length; i++) {
            int lw = this.textRenderer.getWidth(labels[i]) + 12;
            boolean hov = mx >= bx && mx < bx + lw && my >= by && my < by + 15;
            int bg = i == 2 ? ACCENT : (i == 0 && snapOn ? 0xFF12363B : 0xFF1B2027);
            if (hov) {
                bg = i == 2 ? 0xFF7FDDE8 : 0xFF262D36;
            }
            DrawableHelper.fill(m, bx, by, bx + lw, by + 15, bg);
            outline(m, bx, by, bx + lw, by + 15, i == 0 && snapOn ? ACCENT : 0xFF2A3038);
            this.textRenderer.draw(m, labels[i], bx + 6, by + 4, i == 2 ? ON_ACCENT : TEXT);
            buttons.add(new int[]{bx, by, lw, 15, i});
            bx += lw + pad;
        }
    }

    private boolean overlapsAny(int x, int y, int w, int h) {
        for (Element e : Element.values()) {
            int[] r = HudLayout.rect(e, this.width, this.height);
            if (x < r[0] + r[2] && x + w > r[0] && y < r[1] + r[3] && y + h > r[1]) {
                return true;
            }
        }
        return false;
    }

    /** 表示ごとの見本(実際の表示と同じ描き方) */
    private void sample(MatrixStack m, Element e, int[] r) {
        int x = r[0];
        int y = r[1];
        int w = r[2];
        try {
            switch (e) {
                case STRIP: {
                    // 今の表示に合わせた見本(右から: ボート測量のアイ・攻撃の判定・燃焼時間)
                    int ix = x + w - 16 - 10;
                    int iy = y + 4; // 実際のアイコン列と同じ高さ(枠の上から 4)
                    this.client.getItemRenderer().renderGuiItemIcon(new ItemStack(Items.ENDER_EYE), ix, iy);
                    IconHud.small(this.client, new ItemStack(Items.OAK_BOAT), ix + 8, iy + 8);
                    IconHud.badge(this.client, new ItemStack(Items.IRON_BOOTS), ix + 17, iy, true);
                    IconHud.badge(this.client, new ItemStack(Items.COMPASS), ix + 17, iy + 8, true);
                    IconHud.number(m, this.textRenderer, "+3", ix, iy, 0xFFFFFF);
                    IconHud.certaintyLabel(m, this.textRenderer, "94%", "99%", false, false, ix, iy);
                    ix -= 20;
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
                case PANEL: {
                    String[] ls = Lang.t(new String[]{"§7着弾まで: §f23 tick §7(1.15 s)", "§7水平 §f31.25 §7/ 高低差 §f-2.0", "§7テレポート先: §f120.5, 64.0, -33.2"});
                    int ly = y + 2;
                    for (String s : ls) {
                        this.textRenderer.drawWithShadow(m, s, x + w - 2 - this.textRenderer.getWidth(s), ly, 0xFFFFFF);
                        ly += 10;
                    }
                    break;
                }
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
            // 見本が描けなくても枠は出す
        }
    }

    private static void dashed(MatrixStack m, int x1, int y1, int x2, int y2, int c) {
        for (int x = x1; x < x2; x += 4) {
            DrawableHelper.fill(m, x, y1, Math.min(x + 2, x2), y1 + 1, c);
            DrawableHelper.fill(m, x, y2 - 1, Math.min(x + 2, x2), y2, c);
        }
        for (int y = y1; y < y2; y += 4) {
            DrawableHelper.fill(m, x1, y, x1 + 1, Math.min(y + 2, y2), c);
            DrawableHelper.fill(m, x2 - 1, y, x2, Math.min(y + 2, y2), c);
        }
    }

    // ------------------------------------------------------------ 操作

    private Element at(double mx, double my) {
        Element[] es = Element.values();
        for (int i = es.length - 1; i >= 0; i--) {
            int[] r = HudLayout.rect(es[i], this.width, this.height);
            if (mx >= r[0] && mx < r[0] + r[2] && my >= r[1] && my < r[1] + r[3]) {
                return es[i];
            }
        }
        return null;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        for (int[] b : buttons) {
            if (mx >= b[0] && mx < b[0] + b[2] && my >= b[1] && my < b[1] + b[3]) {
                PracticeUi.playClick();
                if (b[4] == 0) {
                    snapOn = !snapOn;
                } else if (b[4] == 1) {
                    PracticeConfig.hudOffsets.clear();
                    PracticeConfig.save();
                } else {
                    onClose();
                }
                return true;
            }
        }
        Element e = at(mx, my);
        if (e == null) {
            selected = null;
            return super.mouseClicked(mx, my, button);
        }
        selected = e;
        if (button == 1) {
            PracticeUi.playClick();
            HudLayout.setOffset(e, 0, 0);
            PracticeConfig.save();
            return true;
        }
        int[] r = HudLayout.rect(e, this.width, this.height);
        dragging = e;
        grabX = (int) mx - r[0];
        grabY = (int) my - r[1];
        return true;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (dragging == null) {
            return super.mouseDragged(mx, my, button, dx, dy);
        }
        int[] d = dragging.defaultRect(this.width, this.height);
        int x = (int) mx - grabX;
        int y = (int) my - grabY;
        x = Math.max(0, Math.min(this.width - d[2], x));
        y = Math.max(0, Math.min(this.height - d[3], y));
        guideX = Integer.MIN_VALUE;
        guideY = Integer.MIN_VALUE;
        if (snapOn && !hasShiftDown()) {
            int[] sx = snap(x, d[2], xTargets(dragging));
            int[] sy = snap(y, d[3], yTargets(dragging));
            x = sx[0];
            y = sy[0];
            guideX = sx[1];
            guideY = sy[1];
        }
        HudLayout.setOffset(dragging, x - d[0], y - d[1]);
        return true;
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        if (dragging != null) {
            dragging = null;
            guideX = Integer.MIN_VALUE;
            guideY = Integer.MIN_VALUE;
            PracticeConfig.save();
            return true;
        }
        return super.mouseReleased(mx, my, button);
    }

    /** 吸着する線の候補(x) */
    private List<Integer> xTargets(Element self) {
        List<Integer> t = new ArrayList<>();
        t.add(0);
        t.add(this.width);
        t.add(this.width / 2);
        t.add(this.width / 2 - 91);
        t.add(this.width / 2 + 91);
        for (Element e : Element.values()) {
            if (e != self) {
                int[] r = HudLayout.rect(e, this.width, this.height);
                t.add(r[0]);
                t.add(r[0] + r[2]);
            }
        }
        return t;
    }

    private List<Integer> yTargets(Element self) {
        List<Integer> t = new ArrayList<>();
        t.add(0);
        t.add(this.height);
        t.add(this.height / 2);
        t.add(this.height - 22);
        t.add(this.height - 39);
        for (Element e : Element.values()) {
            if (e != self) {
                int[] r = HudLayout.rect(e, this.width, this.height);
                t.add(r[1]);
                t.add(r[1] + r[3]);
            }
        }
        return t;
    }

    /** 始まり・真ん中・終わりのどれかが線に 4px 以内なら合わせる。{新しい位置, 線(なければ MIN_VALUE)} */
    private static int[] snap(int pos, int size, List<Integer> lines) {
        int best = SNAP + 1;
        int bestPos = pos;
        int bestLine = Integer.MIN_VALUE;
        for (int line : lines) {
            int[] edges = {pos, pos + size / 2, pos + size};
            int[] shifts = {0, size / 2, size};
            for (int i = 0; i < 3; i++) {
                int d = Math.abs(edges[i] - line);
                if (d < best) {
                    best = d;
                    bestPos = line - shifts[i];
                    bestLine = line;
                }
            }
        }
        return new int[]{bestPos, bestLine};
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (selected != null && keyCode >= 262 && keyCode <= 265) {
            // 矢印キーで 1px ずつ
            int[] d = selected.defaultRect(this.width, this.height);
            int[] r = HudLayout.rect(selected, this.width, this.height);
            int dx = keyCode == 262 ? 1 : keyCode == 263 ? -1 : 0;
            int dy = keyCode == 264 ? 1 : keyCode == 265 ? -1 : 0;
            HudLayout.setOffset(selected, r[0] + dx - d[0], r[1] + dy - d[1]);
            PracticeConfig.save();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }
}
