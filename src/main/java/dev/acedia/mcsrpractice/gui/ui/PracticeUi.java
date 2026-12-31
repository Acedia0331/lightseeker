package dev.acedia.mcsrpractice.gui.ui;

import dev.acedia.mcsrpractice.Lang;
import static dev.acedia.mcsrpractice.gui.ui.UiStyle.*;
import dev.acedia.mcsrpractice.KeyBinds;
import dev.acedia.mcsrpractice.config.PracticeConfig;
import dev.acedia.mcsrpractice.gui.ui.UiModel.Card;
import dev.acedia.mcsrpractice.gui.ui.UiModel.Chip;
import dev.acedia.mcsrpractice.gui.ui.UiModel.Group;
import dev.acedia.mcsrpractice.gui.ui.UiModel.Row;
import dev.acedia.mcsrpractice.mission.MissionManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawableHelper;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.sound.SoundEvents;
import net.minecraft.client.options.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.text.LiteralText;
import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 新しい設定画面(Lunar Client のようなオリジナルの UI)。
 *
 * <pre>
 * 左: 大項目のサイドバー(名前と、中に何があるか)。下に「HUD配置」のボタン。
 * 中央: 機能ごとの区切り(セクション)を縦に並べ、中の設定の行をそのまま出す。
 *       見出しの右のスイッチで機能ごと ON/OFF。行が1つだけの機能は、その操作を見出しの右に置く
 * 右: 今マウスが乗っている項目の説明。Pacemaker ではその上にミッションの進み具合(成功率・直近20回・完走タイム)
 * 上: 検索(全部の大項目のカード名・説明・行の名前から探す)
 * </pre>
 *
 * バニラのボタン部品は使わず、毎フレーム自分で描いて、クリックできる場所(Hit)をその都度登録する。
 * 中身は Catalog(UiModel の定義)から作るので、設定を足すときは Catalog だけ触ればよい。
 */
public class PracticeUi extends Screen {
    /** 最後に開いていた大項目(画面を閉じても覚えておく) */
    private static int lastGroup;

    private final Screen parent;
    private final List<Group> groups;
    private int group;
    private String query = "";
    private boolean searchFocus;
    private double scroll;
    private KeyBinding waitingKey;

    // ---- スライダーのドラッグ
    private Row dragging;
    /** 矢印キーで動かすスライダー: マウスが乗っているもの、なければ最後に動かしたもの */
    private Row hoverSlider;
    /** そろえるスライダーの、名前の欄と値の欄の幅。alignRow が true の行だけに使う */
    private int alignLabelW;
    private int alignValW;
    private boolean alignRow;
    private Row lastSlider;
    /**
     * lastSlider の行を見分ける鍵(中項目 + 行の名前 + 同じ名前の何番目か)。毎フレーム作り直される行を、今の設定で引き直す。
     * シードの条件のカードには「範囲」「鉄」など同じ名前の行が構造物ごとに並ぶので、何番目かまで含める
     */
    private String lastSliderKey;
    /** hoverSlider の鍵(矢印キーで動かしたあと、lastSliderKey をこの行に移す) */
    private String hoverSliderKey;
    /** このフレームで描いたスライダーの鍵ごとの数(同じ名前の行の何番目かを数える) */
    private final Map<String, Integer> sliderKeyCount = new HashMap<>();
    private int dragX1;
    /** スクロールバーをつかんでいる: つかんだ時のマウスの y・スクロール量と、1px あたりのスクロール量 */
    private boolean barDragging;
    private double barGrabY;
    private double barGrabScroll;
    private double barScale;
    private int dragX2;

    // ---- 毎フレーム作り直すもの
    private final List<Hit> hits = new ArrayList<>();
    private final Map<String, Float> anim = new HashMap<>();
    private int[] clip;
    private String hoverDocTitle;
    private String hoverDoc;

    /** 左右の矢印で選ぶ項目の説明では、選択肢の名前を <名前> で出す */
    static String bracketOptions(String doc, String[] options) {
        if (doc == null || options == null) return doc;
        for (String o : options) {
            if (o == null || o.isEmpty()) continue;
            doc = doc.replace("§f" + o + "§r", "§f<" + o + ">§r").replace("（" + o + "）", "<" + o + ">").replace("(" + o + ")", "<" + o + ">");
        }
        return doc;
    }
    private UiModel.Preview hoverPreview;
    /** 今描いているセクションの見本(行・タグにマウスが乗ったとき用) */
    private UiModel.Preview sectionPreview;
    /** いま描いているチップの行の見本 */
    private UiModel.Preview chipRowPreview;
    private String retainedTitle, retainedDoc, helpContext;
    private UiModel.Preview retainedPreview;
    /** 右の欄に自由に描く中身(練習の記録のラン) */
    private UiModel.Aside hoverAside, retainedAside;
    private final UiModel.Sink sink = new UiModel.Sink() {
        @Override
        public void click(int x1, int y1, int x2, int y2, Runnable r) {
            hit(x1, y1, x2, y2, b -> r.run());
        }

        @Override
        public void aside(int x1, int y1, int x2, int y2, UiModel.Aside aside) {
            if (hover(x1, y1, x2, y2)) {
                hoverAside = aside;
            }
        }

        @Override
        public boolean hover(int x1, int y1, int x2, int y2) {
            return inside(lastMouseX, lastMouseY, x1, y1, x2, y2) && inClip(lastMouseX, lastMouseY);
        }
    };
    private int searchX1;
    private int searchY1;
    private int searchX2;
    private int searchY2;
    /** 文字の入力欄のカーソルの点滅(描いた回数ではなく時間で。打っている間は消さない) */
    private boolean silverfishReady;
    private long caretFrom = net.minecraft.util.Util.getMeasuringTimeMs();

    private boolean caretOn() {
        return (net.minecraft.util.Util.getMeasuringTimeMs() - caretFrom) / 530 % 2 == 0;
    }

    public PracticeUi(Screen parent) {
        super(new LiteralText("lightseeker"));
        this.parent = parent;
        this.groups = Catalog.build();
        this.group = Math.min(lastGroup, groups.size() - 1);
    }

    /** 開いたときにこのカードまでスクロールする(null = しない) */
    private String focusCard;

    /** 指定したカードを開いた状態で開く(prenav基準値の自動測定が終わったとき) */
    public static PracticeUi openCard(Screen parent, String cardId) {
        PracticeUi ui = new PracticeUi(parent);
        for (int g = 0; g < ui.groups.size(); g++) {
            for (Card c : ui.groups.get(g).cards) {
                if (c.id.equals(cardId)) {
                    ui.group = g;
                    lastGroup = g;
                    ui.scroll = 0;
                    ui.focusCard = cardId;
                }
            }
        }
        return ui;
    }

    /** 目標(Pacemaker の中)を直接開く */
    public static PracticeUi mission(Screen parent) {
        PracticeUi ui = new PracticeUi(parent);
        for (int g = 0; g < ui.groups.size(); g++) {
            for (Card c : ui.groups.get(g).cards) {
                if (c.mission) {
                    ui.group = g;
                    ui.scroll = 0;
                }
            }
        }
        return ui;
    }

    /** 言語を変えたとき: 画面の文を作り直す(同じ大項目・同じスクロールで開き直す) */
    static void rebuild() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.currentScreen instanceof PracticeUi) {
            final PracticeUi old = (PracticeUi) mc.currentScreen;
            mc.execute(() -> {
                PracticeUi ui = new PracticeUi(old.parent);
                ui.scroll = old.scroll;
                mc.openScreen(ui);
            });
        }
    }

    // ------------------------------------------------------------ 描画

    @Override
    public void render(MatrixStack m, int mouseX, int mouseY, float delta) {
        // 見本の絵(SeedPicker の構造物・円グラフのシルバーフィッシュ)は、開いた時点で先に作っておく
        if (!silverfishReady) {
            silverfishReady = true;
            dev.acedia.mcsrpractice.state.FinderPanel.preload(this.client);
        }
        SeedScenes.preloadOne();
        if (this.client.world != null) {
            // ゲーム中は後ろが少し見えるように、バニラより薄く暗くするだけ
            DrawableHelper.fill(m, 0, 0, this.width, this.height, 0x50000000);
        } else {
            this.renderBackground(m);
        }
        lastMouseX = mouseX;
        lastMouseY = mouseY;
        hits.clear();
        hoverSlider = null;
        hoverSliderKey = null;
        sliderKeyCount.clear();
        hoverDocTitle = null;
        hoverDoc = null;
        hoverPreview = null;
        hoverAside = null;

        int pw = Math.min(this.width - 16, 660);
        int ph = Math.min(this.height - 16, 380);
        int px = (this.width - pw) / 2;
        int py = (this.height - ph) / 2;
        box(m, px, py, px + pw, py + ph, PANEL);
        outline(m, px, py, px + pw, py + ph, LINE2);

        // 狭い画面(GUI の大きさが大きいとき)は左の列をアイコンだけにして、項目の幅を空ける
        navCompact = pw < COMPACT_PW;
        sideW = navCompact ? 30 : SIDE_W;
        navTip = null;
        renderSidebar(m, px, py, ph, mouseX, mouseY);

        int cx = px + sideW + 12;
        int cw = pw - sideW - 24;
        int cy = py + 10;
        renderHeader(m, cx, cy, cw);
        DrawableHelper.fill(m, cx, cy + 20, cx + cw, cy + 21, LINE);
        int by = cy + 27;
        int bh = py + ph - 10 - by;
        renderBody(m, cx, by, cw, bh, mouseX, mouseY);
        super.render(m, mouseX, mouseY, delta);
        if (navTip != null) {
            renderTooltip(m, new net.minecraft.text.LiteralText(navTip), mouseX, mouseY);
        }
    }

    /** これより狭い画面では、左の列をアイコンだけにする */
    private static final int COMPACT_PW = 560;
    private boolean navCompact;
    private int sideW = SIDE_W;
    /** アイコンだけの列で、マウスが乗っている大項目の名前 */
    private String navTip;

    /** 大項目ごとの「右へずらす量」(0〜1。選んだものだけ 1 へ近づく) */
    private float[] navShift = new float[0];
    private long navLastNs;
    /** 大項目の名前の大きさ(一番長い名前が短くなったので大きく) */
    private static final float NAV_NAME_SCALE = 1.0F; // 1.25 倍は太く見えたので元の大きさに
    /** 選んだ大項目を右へずらす px */
    private static final int NAV_SHIFT_PX = 4;

    private void renderSidebar(MatrixStack m, int px, int py, int ph, int mx, int my) {
        DrawableHelper.fill(m, px + 1, py + 1, px + sideW, py + ph - 1, SIDE);
        DrawableHelper.fill(m, px + sideW, py + 1, px + sideW + 1, py + ph - 1, LINE);
        int hy = py + ph - 8 - 16;
        int top = py + 26;
        int bottom = py + ph - 50;
        // 入るなら2行(名前 + 中身)、入らなければ名前だけ
        boolean twoLines = !navCompact && (bottom - top) >= groups.size() * 27;
        int itemH = twoLines ? 26 : GROUP_H;
        if (!twoLines && (bottom - top) < groups.size() * (itemH + 1)) {
            // 入りきらないときは、上の lightseeker をやめ、HUD配置のすぐ上まで使って詰める(項目が HUD配置に重ならないように)
            top = py + 6;
            bottom = hy - 4;
            itemH = Math.max(12, Math.min(GROUP_H, (bottom - top) / groups.size() - 1));
        } else {
            text(m, navCompact ? "ls" : "lightseeker", px + (navCompact ? 9 : 10), py + 10, TEXT);
        }
        // 選んだ大項目だけ、0.12 秒ほどで少し右へずらす
        if (navShift.length != groups.size()) {
            navShift = new float[groups.size()];
        }
        long now = System.nanoTime();
        float dt = navLastNs == 0 ? 0 : Math.min(0.1F, (now - navLastNs) / 1.0E9F);
        navLastNs = now;
        int y = top;
        for (int i = 0; i < groups.size(); i++) {
            final int gi = i;
            Group g = groups.get(i);
            boolean active = i == group && query.isEmpty();
            float goal = active ? 1 : 0;
            navShift[i] += (goal - navShift[i]) * Math.min(1, dt * 18);
            float e = navShift[i];
            int sx = Math.round(e * NAV_SHIFT_PX);
            boolean hover = inside(mx, my, px + 4, y, px + sideW - 4, y + itemH);
            if (active) {
                box(m, px + 4, y, px + sideW - 4, y + itemH, 0xFF1F262F);
                DrawableHelper.fill(m, px + 4, y + 2, px + 6, y + itemH - 2, ACCENT);
            } else if (hover) {
                box(m, px + 4, y, px + sideW - 4, y + itemH, 0xFF181D24);
            }
            if (navCompact) {
                item(g.icon.get(), px + (sideW - 16) / 2 + sx / 2, y + (itemH - 16) / 2);
                if (hover) {
                    navTip = g.name;
                }
                final int gi2 = i;
                hit(px + 4, y, px + sideW - 4, y + itemH, b -> {
                    group = gi2;
                    lastGroup = gi2;
                    query = "";
                    searchFocus = false;
                    scroll = 0;
                });
                y += itemH + 1;
                continue;
            }
            item(g.icon.get(), px + 8 + sx, y + (itemH - 16) / 2);
            int nameW = (int) ((sideW - 34 - sx) / NAV_NAME_SCALE);
            int nameColor = active ? ACCENT : 0xFFC9CFD6;
            m.push();
            m.translate(px + 27 + sx, y + (twoLines ? 4 : 5), 0);
            m.scale(NAV_NAME_SCALE, NAV_NAME_SCALE, 1);
            text(m, trim(g.name, nameW), 0, 0, nameColor);
            m.pop();
            if (twoLines) {
                text(m, trim(g.sub, sideW - 34 - sx), px + 27 + sx, y + 14, DIM);
            }
            hit(px + 4, y, px + sideW - 4, y + itemH, b -> {
                group = gi;
                lastGroup = gi;
                query = "";
                searchFocus = false;
                scroll = 0;
            });
            y += itemH + 1;
        }
        // HUD配置エディタ。一番下に
        boolean hh = inside(mx, my, px + 6, hy, px + sideW - 6, hy + 16);
        // 青で目立たせず、項目の枠と同じ色(マウスが乗ると少し明るく)
        box(m, px + 6, hy, px + sideW - 6, hy + 16, hh ? CARD_HOVER : CARD);
        outline(m, px + 6, hy, px + sideW - 6, hy + 16, LINE2);
        centered(m, navCompact ? "HUD" : Lang.t("HUD配置"), px + sideW / 2, hy + 4, hh ? TEXT : MUTED);
        if (navCompact && hh) {
            navTip = Lang.t("HUD配置");
        }
        hit(px + 6, hy, px + sideW - 6, hy + 16, b -> this.client.openScreen(new HudEditorScreen(this)));
    }

    private void renderHeader(MatrixStack m, int cx, int cy, int cw) {
        boolean searching = !query.isEmpty();
        String title;
        String sub;
        if (searching) {
            title = Lang.t("検索");
            sub = "";
        } else {
            Group g = groups.get(group);
            title = g.name;
            sub = g.sub;
        }
        // 検索欄(右上)
        int sw = Math.min(120, cw / 3);
        searchX1 = cx + cw - sw;
        searchY1 = cy;
        searchX2 = cx + cw;
        searchY2 = cy + 14;
        box(m, searchX1, searchY1, searchX2, searchY2, SIDE);
        outline(m, searchX1, searchY1, searchX2, searchY2, searchFocus ? ACCENT : LINE2);
        String q = query;
        int maxW = sw - 10;
        while (q.length() > 0 && this.textRenderer.getWidth(q) > maxW) {
            q = q.substring(1);
        }
        if (q.isEmpty() && !searchFocus) {
            text(m, Lang.t("検索(Ctrl+F)"), searchX1 + 5, cy + 3, DIM);
        } else {
            text(m, q, searchX1 + 5, cy + 3, TEXT);
            if (searchFocus && caretOn()) {
                int tx = searchX1 + 5 + this.textRenderer.getWidth(q);
                DrawableHelper.fill(m, tx, cy + 2, tx + 1, cy + 12, TEXT);
            }
        }
        int titleMax = searchX1 - 8 - cx;
        String t = trim(title, titleMax);
        text(m, t, cx, cy + 3, TEXT);
        int tw = this.textRenderer.getWidth(t);
        if (!sub.isEmpty() && tw + 12 < titleMax) {
            text(m, trim(sub, titleMax - tw - 10), cx + tw + 8, cy + 3, DIM);
        }
    }

    // ---- 中身: 機能ごとの区切り(セクション)を縦に並べ、その中に設定の行をそのまま出す

    private List<Card> visibleCards() {
        List<Card> cards = new ArrayList<>();
        if (!query.isEmpty()) {
            String q = query.toLowerCase();
            for (Group g : groups) {
                for (Card c : g.cards) {
                    if (matches(c, q)) {
                        cards.add(c);
                    }
                }
            }
        } else {
            cards.addAll(groups.get(group).cards);
        }
        return cards;
    }

    /** 行が1つだけでスイッチがないセクションは、その行の操作を見出しの右に置く(1行で済ませる) */
    private static Row inlineRow(Card c, List<Row> rows) {
        if (c.master == null && rows.size() == 1) {
            Row r = rows.get(0);
            if (r.kind == Row.Kind.CHOICE || r.kind == Row.Kind.TOGGLE || r.kind == Row.Kind.BUTTON) {
                return r;
            }
        }
        return null;
    }

    private void renderBody(MatrixStack m, int x, int y, int w, int h, int mx, int my) {
        String context = group + "\n" + query;
        if (!context.equals(helpContext)) {
            retainedTitle = retainedDoc = null;
            retainedPreview = null;
            retainedAside = null;
            helpContext = context;
        }
        // 矢印キーで動かすスライダーは、今の画面に出ている押せる行だけにする(下の行を描くときに lastSliderKey で引き直す)
        lastSlider = null;
        boolean searching = !query.isEmpty();
        // 見本(8×6 ブロック = 横 128)がちょうど収まる幅。余った分は真ん中の項目に回す
        int asideW = Math.min(148, (int) (w * 0.4D));
        int lw = w - asideW - 10;
        List<Card> cards = visibleCards();

        // 高さを先に数える
        int contentH = 0;
        List<List<Row>> rowsOf = new ArrayList<>();
        for (Card c : cards) {
            List<Row> rows = c.rows.get();
            rowsOf.add(rows);
            if (c.id.equals(focusCard)) {
                scroll = contentH;
                focusCard = null;
            }
            contentH += sectionHeight(c, rows, lw) + 6;
        }
        measureAlign(cards, rowsOf);
        scroll = clamp(scroll, 0, Math.max(0, contentH - h));
        pushClip(m, x, y, x + lw, y + h);
        int sy = y - (int) scroll;
        for (int i = 0; i < cards.size(); i++) {
            Card c = cards.get(i);
            List<Row> rows = rowsOf.get(i);
            int sh = sectionHeight(c, rows, lw);
            if (sy + sh >= y && sy <= y + h) {
                int hitsBefore = hits.size();
                renderSection(m, c, rows, x, sy, lw, sh, mx, my, searching);
                if (c.available != null && !c.available.getAsBoolean()) {
                    // 使えない項目(通常の測量でのボート測量だけの項目など)は、名前・アイコンも含めて灰色にして押せなくする
                    while (hits.size() > hitsBefore) {
                        hits.remove(hits.size() - 1);
                    }
                    m.push();
                    m.translate(0, 0, 300);
                    DrawableHelper.fill(m, x, sy, x + lw, sy + sh, 0xB0151A20);
                    m.pop();
                }
            }
            sy += sh + 6;
        }
        if (cards.isEmpty()) {
            text(m, Lang.t("見つかりませんでした"), x, y + 6, MUTED);
        }
        popClip();
        if (contentH > h) {
            int barH = Math.max(12, h * h / contentH);
            int barY = y + (int) ((h - barH) * (scroll / Math.max(1, contentH - h)));
            boolean onBar = barDragging || inside(mx, my, x + lw, y, x + lw + 9, y + h);
            DrawableHelper.fill(m, x + lw + 3, barY, x + lw + 5 + (onBar ? 1 : 0), barY + barH, onBar ? 0xFF6A7380 : 0xFF3A414B);
            // つかんで上下に動かす。棒の外を押したら、そこへ跳んでからつかむ
            final int top = y;
            final int track = h - barH;
            final int fbarY = barY;
            final int fbarH = barH;
            final double max = contentH - h;
            hit(x + lw, y, x + lw + 9, y + h, b -> {
                if (lastMouseY < fbarY || lastMouseY > fbarY + fbarH) {
                    scroll = clamp((lastMouseY - top - fbarH / 2.0D) / Math.max(1, track) * max, 0, max);
                }
                barDragging = true;
                barGrabY = lastMouseY;
                barGrabScroll = scroll;
                barScale = max / Math.max(1, track);
            });
        }

        // 右: 説明
        if (hoverAside != null) {
            retainedAside = hoverAside;
            retainedTitle = retainedDoc = null;
            retainedPreview = null;
        } else if (hoverDocTitle != null || hoverDoc != null) {
            retainedAside = null;
        } else if (retainedAside != null) {
            hoverAside = retainedAside;
        }
        asideMax = 0;
        if (hoverAside != null) {
            int ax0 = x + w - asideW;
            box(m, ax0, y, x + w, y + h, SIDE);
            outline(m, ax0, y, x + w, y + h, LINE);
            PreviewAnims.showing(null);
            pushClip(m, ax0 + 1, y + 1, x + w - 1, y + h - 1);
            try {
                hoverAside.draw(m, ax0 + 8, y + 8, asideW - 16, h - 16, sink);
            } catch (RuntimeException ignored) {
                // 描けなくても画面は止めない
            }
            popClip();
            return;
        }
        if (hoverDocTitle != null || hoverDoc != null) {
            retainedTitle = hoverDocTitle;
            retainedDoc = hoverDoc;
            retainedPreview = hoverPreview;
        } else if (retainedTitle != null || retainedDoc != null) {
            hoverDocTitle = retainedTitle;
            hoverDoc = retainedDoc;
            hoverPreview = retainedPreview;
        }
        int ax = x + w - asideW;
        box(m, ax, y, x + w, y + h, SIDE);
        outline(m, ax, y, x + w, y + h, LINE);
        int ty = y + 8;
        // 見出しは置かず、項目の名前から書く
        String title;
        String doc;
        if (hoverDoc != null || hoverDocTitle != null) {
            title = hoverDocTitle == null ? "" : hoverDocTitle;
            doc = hoverDoc == null ? "" : hoverDoc;
        } else if (searching) {
            title = Lang.t("%s件", cards.size());
            doc = "";
        } else {
            // 左の大項目を選んだだけのときは何も出さない(空欄)
            title = "";
            doc = "";
        }
        if (!title.isEmpty()) {
            // 長い名前(英語など)は切らずに2行まで折り返す。3行目からは最後の行を「…」で切る
            List<String> tl = wrap(title, asideW - 16);
            if (tl.size() > 2) {
                tl = new ArrayList<>(tl.subList(0, 2));
                tl.set(1, trim(tl.get(1) + " …", asideW - 16));
            }
            for (int i = 0; i < tl.size(); i++) {
                text(m, tl.get(i), ax + 8, ty, TEXT);
                ty += i == tl.size() - 1 ? 13 : 10;
            }
        }
        PreviewAnims.showing(hoverPreview);
        UiModel.Preview pv = hoverPreview;
        int pvW = asideW - 20;
        if (pv != null) {
            // 縦が狭い画面(GUI の大きさが大きいとき)は、説明文が下で切れないように見本を小さくする。半分より小さくなるなら見本は出さない
            Float ratio = previewRatio.get(previewKey(title, pv));
            if (ratio != null && ratio > 0) {
                int room = y + h - 6 - docHeight(doc, asideW) - (ty + 14);
                int fitW = (int) Math.floor(room / ratio);
                if (fitW < pvW) {
                    if (fitW < pvW / 2) {
                        pv = null;
                    } else {
                        pvW = fitW;
                    }
                }
            }
        }
        if (pv != null) {
            // 実際の表示の見本(ゲーム中と同じ描き方)。枠で囲んで、下に文字の説明
            int pTop = ty;
            int ph = 0;
            int pvX = ax + 10 + (asideW - 20 - pvW) / 2;
            try {
                ph = pv.draw(this, m, pvX, pTop + 4, pvW);
                if (pvW == asideW - 20 && pvW > 0) {
                    previewRatio.put(previewKey(title, pv), ph / (float) pvW);
                }
            } catch (RuntimeException ignored) {
                // 見本が描けなくても説明は出す
            }
            outline(m, pvX - 4, pTop, pvX + pvW + 4, pTop + ph + 8, LINE2);
            ty = pTop + ph + 14;
        }
        // 説明文が入りきらないときは、右の欄にマウスを乗せてホイールで送れるようにする(右端に送りのバー)
        if (!doc.equals(asideDoc)) {
            asideDoc = doc;
            asideScroll = 0;
        }
        int docTop = ty;
        int docBottom = y + h - 4;
        asideMax = Math.max(0, docHeight(doc, asideW) - (docBottom - docTop));
        asideScroll = Math.max(0, Math.min(asideScroll, asideMax));
        asideRect = new int[]{ax, y, x + w, y + h};
        if (asideMax > 0) {
            int track = docBottom - docTop;
            int thumb = Math.max(8, track * track / (track + asideMax));
            int ty0 = docTop + (track - thumb) * asideScroll / asideMax;
            box(m, x + w - 4, ty0, x + w - 2, ty0 + thumb, LINE2);
        }
        pushClip(m, ax + 1, docTop, x + w - 1, docBottom);
        ty -= asideScroll;
        for (String para : doc.split("\n", -1)) {
            if (ty > y + h) {
                break;
            }
            // 行の頭の {icon:名前} はアイコンにする。練習の記録のシード値と同じ 8px・文字は x+11、同じ高さ
            DocIcons.Line row = new DocIcons.Line(para);
            if (row.icons.isEmpty()) {
                for (String line : wrap(para, asideW - 16)) {
                    text(m, line, ax + 8, ty, 0xFFB4BCC6);
                    ty += 10;
                }
                continue;
            }
            List<String> lines = wrap(row.text, asideW - 16 - row.indent());
            int blockH = Math.max(DocIcons.ROW, lines.size() * 10);
            for (int i = 0; i < row.icons.size(); i++) {
                paintIcon(m, row.icons.get(i), ax + 8 + row.left(i), ty, DocIcons.SIZE);
            }
            int ly = ty;
            for (String line : lines) {
                text(m, line, ax + 8 + row.indent(), ly, 0xFFB4BCC6);
                ly += 10;
            }
            ty += blockH;
        }
        popClip();
    }

    /** 見本の高さ÷幅(いちばん大きく描いたときに測る。説明文が入るように見本を小さくするのに使う)。見本は描くたびに作り直されるので、項目の名前と見本の種類で覚える */
    private final java.util.Map<String, Float> previewRatio = new java.util.HashMap<>();

    private static String previewKey(String title, UiModel.Preview pv) {
        return title + "\u0000" + pv.getClass().getName();
    }

    /** 右の説明文の送り */
    private String asideDoc;
    private int asideScroll, asideMax;
    private int[] asideRect;

    /** 右の説明文の高さ(renderAside と同じ折り返し) */
    private int docHeight(String doc, int asideW) {
        int hgt = 0;
        for (String para : doc.split("\n", -1)) {
            DocIcons.Line row = new DocIcons.Line(para);
            if (!row.icons.isEmpty()) {
                hgt += Math.max(DocIcons.ROW, wrap(row.text, asideW - 16 - row.indent()).size() * 10);
            } else {
                hgt += wrap(para, asideW - 16).size() * 10;
            }
        }
        return hgt;
    }

    /**
     * 中項目の名前の下に説明文(Card.desc)を出すか。
     * 右の説明文と重なるので出さない(文言は Catalog などにある)
     */
    private static final boolean CARD_DESC = false;
    /** 中項目の見出しの高さ。説明文を出さないときは 1 行ぶんにする */
    private static final int SECTION_HEAD = CARD_DESC ? 30 : 24;
    /** 見出しの中の縦の位置(アイコン・名前・スイッチ・行の操作) */
    private static final int HEAD_ICON_Y = CARD_DESC ? 7 : 4;
    private static final int HEAD_NAME_Y = CARD_DESC ? 6 : 8;
    private static final int HEAD_TOGGLE_Y = CARD_DESC ? 10 : 7;
    private static final int HEAD_CONTROL_Y = CARD_DESC ? 5 : 2;

    private int sectionHeight(Card c, List<Row> rows, int w) {
        if (inlineRow(c, rows) != null || rows.isEmpty()) {
            return SECTION_HEAD;
        }
        int hgt = SECTION_HEAD;
        for (Row r : rows) {
            hgt += rowHeight(r, w - 12);
        }
        return hgt + 4;
    }

    private void renderSection(MatrixStack m, final Card c, List<Row> rows, int x, int y, int w, int h, int mx, int my,
                               boolean searching) {
        box(m, x, y, x + w, y + h, CARD);
        outline(m, x, y, x + w, y + h, 0xFF262B33);
        boolean headHover = inside(mx, my, x, y, x + w, y + SECTION_HEAD) && inClip(mx, my);
        if (headHover) {
            box(m, x + 1, y + 1, x + w - 1, y + SECTION_HEAD, CARD_HOVER);
            hoverDocTitle = c.name;
            hoverDoc = c.doc;
            hoverPreview = c.preview;
        }
        boolean on = c.master == null || c.master.getAsBoolean();
        Row inline = inlineRow(c, rows);
        // 見出しの右に置いた ON/OFF の行(同期状態の表示など)も、その機能のスイッチとして見る
        boolean inlineOff = inline != null && inline.kind == Row.Kind.TOGGLE && inline.get != null && !inline.get.getAsBoolean();
        // 見出しの名前の色: スイッチが OFF、または中の構造物を OFF にしている(SeedPicker の廃要塞など)と灰色
        boolean nameOn = on && !inlineOff && (c.active == null || c.active.getAsBoolean());
        item(c.icon.get(), x + 6, y + HEAD_ICON_Y);
        int ctlRight = x + w - 8;
        int ctlW = 0;
        if (c.master != null) {
            ctlW = 28;
        } else if (inline != null) {
            ctlW = Math.min(150, (int) (w * 0.5D));
        }
        int textMax = w - 26 - ctlW - 12;
        String name = c.name;
        if (CARD_DESC) {
            text(m, trim(name, textMax), x + 26, y + HEAD_NAME_Y, nameOn ? TEXT : MUTED);
            String desc = searching ? c.group.name + " › " + c.desc : c.desc;
            text(m, trim(desc, textMax), x + 26, y + 17, DIM);
        } else {
            String shown = trim(name, textMax);
            text(m, shown, x + 26, y + HEAD_NAME_Y, nameOn ? TEXT : MUTED);
            if (searching) {
                // 検索中は、どの大項目の中項目かを名前の右に薄く出す
                int nx = x + 26 + this.textRenderer.getWidth(shown) + 6;
                int left = x + 26 + textMax - nx;
                if (left > 20) {
                    text(m, trim(c.group.name, left), nx, y + HEAD_NAME_Y, DIM);
                }
            }
        }

        if (c.master != null) {
            int sx = ctlRight - 20;
            int sy = y + HEAD_TOGGLE_Y;
            toggle(m, "sec/" + c.id, on, sx, sy);
            final boolean cur = on;
            hit(x, y, x + w, y + SECTION_HEAD, b -> {
                c.setMaster.accept(!cur);
                PracticeConfig.save();
            });
        } else if (inline != null) {
            renderControl(m, c.id, inline, x, y + HEAD_CONTROL_Y, w - 2, ROW_H, ctlRight - ctlW, ctlRight, mx, my,
                    inline.enabled == null || inline.enabled.getAsBoolean());
        }
        if (inline != null || rows.isEmpty()) {
            return;
        }
        int ry = y + SECTION_HEAD;
        sectionPreview = c.preview;
        DrawableHelper.fill(m, x + 6, ry - 1, x + w - 6, ry, LINE);
        for (Row r : rows) {
            int rh = rowHeight(r, w - 12);
            int hitsBefore = hits.size();
            boolean rowOn = (on || r.independent) && (r.enabled == null || r.enabled.getAsBoolean());
            alignRow = c.group != null && c.group.alignSliders && r.kind == Row.Kind.SLIDER;
            if (r.rule && ry > y + SECTION_HEAD) {
                // 区切りの線(SeedPicker の構造物・廃要塞の型の間)
                DrawableHelper.fill(m, x + 6, ry, x + w - 6, ry + 1, LINE);
            }
            renderRow(m, c.id, r, x + 6, ry, w - 12, rh, mx, my, !rowOn);
            alignRow = false;
            if (!rowOn) {
                // 中項目のスイッチが OFF: 小項目はグレーアウトして押せなくする
                while (hits.size() > hitsBefore) {
                    hits.remove(hits.size() - 1);
                }
                shade(m, x + 6, ry, x + w - 6, ry + rh);
            }
            ry += rh;
        }
    }

    /** 選べない行を暗くする。アイテムの絵は手前(奥行き)に描かれるので、奥行きを見ずに重ねる */
    private static void shade(MatrixStack m, int x1, int y1, int x2, int y2) {
        boolean depth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        com.mojang.blaze3d.systems.RenderSystem.disableDepthTest();
        DrawableHelper.fill(m, x1, y1, x2, y2, 0xA0151A20);
        if (depth) {
            com.mojang.blaze3d.systems.RenderSystem.enableDepthTest();
        }
    }

    private static boolean matches(Card c, String q) {
        StringBuilder hay = new StringBuilder(c.name).append(' ').append(c.desc).append(' ').append(c.group.name)
                .append(' ').append(c.group.sub);
        for (Row r : c.rows.get()) {
            hay.append(' ').append(r.label);
            if (r.second != null) {
                hay.append(' ').append(r.second.label);
            }
            if (r.chips != null) {
                for (Chip ch : r.chips) {
                    hay.append(' ').append(ch.label);
                }
            }
        }
        return hay.toString().toLowerCase().contains(q);
    }

    private int rowHeight(Row r, int w) {
        switch (r.kind) {
            case HEADER:
                return 18;
            case INFO:
                return r.wide ? wrap(r.text.get(), w - 8).size() * 10 + 2 : 12;
            case METER:
                return 14;
            case NOTE:
                return 11;
            case SUBHEAD:
                return 17;
            case ACTION:
                return ROW_H + 6; // 上の行との間を少し広く
            case PANEL:
                return r.panel.height(w);
            case CHOICE:
                return r.second != null ? ROW_H * 2 : ROW_H; // 2段
            case CHIPS:
                return chipLayout(r.chips, 0, 0, w - 8, null, null) + 6;
            case TABS:
                return tabLayout(r, 0, 0, w - 8, null) + 6;
            default:
                return ROW_H;
        }
    }

    /** SeedPicker のスライダーは、名前と値の最大幅でバーの両端をそろえる */
    private void measureAlign(List<Card> cards, List<List<Row>> rowsOf) {
        alignLabelW = 0;
        alignValW = 0;
        for (int i = 0; i < cards.size(); i++) {
            Group g = cards.get(i).group;
            if (g == null || !g.alignSliders) {
                continue;
            }
            for (String s : g.alignLabels) {
                alignLabelW = Math.max(alignLabelW, this.textRenderer.getWidth(s));
            }
            for (String s : g.alignValues) {
                alignValW = Math.max(alignValW, this.textRenderer.getWidth(s));
            }
            for (Row r : rowsOf.get(i)) {
                if (r.kind != Row.Kind.SLIDER) {
                    continue;
                }
                alignLabelW = Math.max(alignLabelW, this.textRenderer.getWidth(r.label));
                for (int v = r.min; v <= r.max; v += r.step) {
                    alignValW = Math.max(alignValW, this.textRenderer.getWidth(r.fmt.apply(v)));
                }
            }
        }
    }

    private void renderRow(MatrixStack m, String cardId, final Row r, int x, int y, int w, int h, int mx, int my, boolean dim) {
        boolean hover = inside(mx, my, x, y, x + w, y + h) && inClip(mx, my);
        if (r.kind == Row.Kind.HEADER) {
            text(m, r.label, x + 2, y + 7, ACCENT);
            return;
        }
        if (r.kind == Row.Kind.INFO) {
            if (r.wide) {
                String value = r.text.get(); int lineY = y + 2;
                for (String line : wrap(value, w - 8)) { text(m, (value.startsWith("§c") ? "§c" : "") + line, x + 4, lineY, TEXT); lineY += 10; }
            } else text(m, trim(r.text.get(), w - 8), x + 4, y + 2, TEXT);
            if (hover && r.doc != null) {
                hoverDoc = r.doc;
            }
            return;
        }
        if (r.kind == Row.Kind.PANEL) {
            r.panel.draw(m, x, y, w, sink);
            return;
        }
        if (r.kind == Row.Kind.CHIPS) {
            chipRowPreview = r.preview; // チップの上でも、行の見本を出したまま(村の種類など)
            chipLayout(r.chips, x + 4, y + 3, w - 8, m, r.sharedChipDoc ? r : null);
            chipRowPreview = null;
            return;
        }
        if (r.kind == Row.Kind.ACTION) {
            // 真ん中のボタン(上を 6px 空ける)
            String s = r.text.get();
            int bw = this.textRenderer.getWidth(s) + 16;
            int bx = x + (w - bw) / 2;
            int by = y + 6 + 2, by2 = y + h - 2;
            boolean bh = !dim && inside(mx, my, bx, by, bx + bw, by2) && inClip(mx, my);
            boolean hl = !dim && r.highlight != null && r.highlight.getAsBoolean(); // 未設定の変更あり
            box(m, bx, by, bx + bw, by2, hl ? (bh ? 0xFF1E7480 : 0xFF155C66) : bh ? 0xFF262D36 : 0xFF1B2027);
            outline(m, bx, by, bx + bw, by2, hl ? ACCENT : LINE2);
            centered(m, s, bx + bw / 2, by + 4, dim ? MUTED : hl ? 0xFFFFFFFF : TEXT);
            if (hover && (r.doc != null || r.docFn != null)) {
                hoverDocTitle = r.docTitle != null ? Lang.t(r.docTitle) : s;
                hoverDoc = r.docFn != null ? r.docFn.get() : r.doc;
                hoverPreview = r.preview != null ? r.preview : sectionPreview; // 見本は出したまま
            }
            hit(bx, by, bx + bw, by2, b -> {
                r.action.run();
                PracticeConfig.save();
            });
            return;
        }
        if (r.kind == Row.Kind.TABS) {
            tabLayout(r, x + 4, y + 3, w - 8, m);
            return;
        }
        if (r.kind == Row.Kind.METER) {
            renderMeter(m, r, x, y, w, h, hover);
            return;
        }
        if (r.kind == Row.Kind.NOTE) {
            text(m, trim(r.text.get(), w - 8), x + 4, y + 1, DIM);
            if (hover && r.doc != null) {
                hoverDoc = r.doc;
            }
            return;
        }
        if (r.kind == Row.Kind.SUBHEAD) {
            int tx = x + 4;
            if (r.painter != null) {
                paintIcon(m, r.painter, x + 3, y + 3, 12);
                tx += 15;
            } else if (r.icon != null) {
                itemScaled(r.icon.get(), x + 3, y + 3, 0.75F);
                tx += 15;
            }
            text(m, trim(r.label, w - 8 - (tx - x)), tx, y + 6, r.plain ? TEXT : ACCENT_TEXT);
            if (hover && r.doc != null) {
                hoverDocTitle = r.label;
                hoverDoc = r.doc;
            }
            if (hover && r.preview != null) {
                hoverPreview = r.preview; // 見出しの上でも見本を出す(廃要塞の交易の最低保証・バイオーム)
            }
            return;
        }
        if (hover || r == dragging) {
            box(m, x, y, x + w, y + h, ROW_HOVER);
            hoverDocTitle = r.label.trim();
            hoverDoc = r.arrows || r.drawnArrows ? bracketOptions(r.second != null ? bracketOptions(r.doc, r.second.options) : r.doc, r.options) : r.doc;
            hoverPreview = r.preview != null ? r.preview : sectionPreview;
        }
        int ctlW = r.wide ? Math.max(Math.min(150, (int) (w * 0.55D)), w - 6 - Math.max(40, this.textRenderer.getWidth(r.label) + 12))
                : r.kind == Row.Kind.TOGGLE ? 28 // スイッチは小さいので、名前を長く出せる
                : Math.min(150, (int) (w * 0.55D));
        if (alignRow) {
            // 名前の欄はいちばん長い名前の幅。バーはそのすぐ右から始める
            ctlW = Math.max(40, w - 6 - (6 + alignLabelW + 8));
        }
        if (r.kind == Row.Kind.SLIDER) {
            // 狭い画面でも、値の文字とバー(30px)が名前に重ならない幅は取る。足りない分は名前を「…」で切る
            int valW = alignRow ? alignValW + 4 : Math.max(36, this.textRenderer.getWidth(r.fmt.apply(r.iget.getAsInt())) + 4);
            ctlW = Math.min(Math.max(ctlW, valW + 6 + 30), w - 40);
        }
        int labelMax = w - ctlW - 12;
        int lx = x + 6;
        String label = r.label;
        if (r.icon != null) {
            // 行の頭のアイコン(SeedPicker の構造物など)
            // 少し大きく(14px)して、名前の高さに合わせる
            // 名前が字下げしてあれば、アイコンも同じだけ下げる(廃要塞の型)
            int indent = 0;
            while (indent < label.length() && label.charAt(indent) == ' ') indent++;
            int ix = this.textRenderer.getWidth(label.substring(0, indent));
            label = label.substring(indent);
            if (r.painter != null) {
                try {
                    r.painter.paint(m, x + 4 + ix, y + 3, 14);
                } catch (RuntimeException ignored) {
                    // 絵が描けなくても画面は出す
                }
            } else {
                itemScaled(r.icon.get(), x + 4 + ix, y + 3, 0.875F);
            }
            lx += 17 + ix;
            labelMax -= 17 + ix;
        }
        // ON/OFF の行は、OFF のとき名前を灰色にする(中項目の名前・失敗条件のチップと同じ)
        boolean off = r.kind == Row.Kind.TOGGLE && r.get != null && !r.get.getAsBoolean();
        text(m, trim(label, labelMax), lx, y + 6, dim || off ? MUTED : TEXT);
        int x2 = x + w - 6;
        renderControl(m, cardId, r, x, y, w, h, x2 - ctlW, x2, mx, my, !dim);
    }

    /**
     * 行の右側の操作部品。(rx, ry, rw, rh) は押せる範囲(行全体)、(c1, c2) は部品を置く横の範囲。
     * enabled = false の行(中項目が OFF・条件が OFF)は、マウスが乗っていても矢印キーの対象にしない
     */
    private void renderControl(MatrixStack m, String cardId, final Row r, int rx, int ry, int rw, int rh, int c1, int c2,
                               int mx, int my, boolean enabled) {
        int y = ry;
        int h = rh;
        switch (r.kind) {
            case TOGGLE: {
                final boolean on = r.get.getAsBoolean();
                toggle(m, cardId + "/" + r.label, on, c2 - 20, y + 5);
                hit(rx, ry, rx + rw, ry + rh, b -> {
                    r.set.accept(!on);
                    if (r.after != null) {
                        r.after.run();
                    }
                    PracticeConfig.save();
                });
                break;
            }
            case SLIDER: {
                int v = r.iget.getAsInt();
                String vt = r.fmt.apply(v);
                int valW = alignRow ? alignValW + 4 : Math.max(36, this.textRenderer.getWidth(vt) + 4);
                int tx1 = c1;
                int tx2 = c2 - valW - 6;
                int ty = y + h / 2;
                DrawableHelper.fill(m, tx1, ty - 1, tx2, ty + 1, OFF);
                double t = r.max == r.min ? 0 : (v - r.min) / (double) (r.max - r.min);
                int kx = tx1 + (int) Math.round((tx2 - tx1) * t);
                DrawableHelper.fill(m, tx1, ty - 1, kx, ty + 1, ACCENT);
                if (r.mark != Integer.MIN_VALUE && r.max != r.min) {
                    // 目印(バニラの値など): 白い細い線
                    double mt = (r.mark - r.min) / (double) (r.max - r.min);
                    int mx0 = tx1 + (int) Math.round((tx2 - tx1) * mt);
                    DrawableHelper.fill(m, mx0, ty - 4, mx0 + 1, ty + 4, 0xB0FFFFFF);
                }
                box(m, kx - 2, ty - 5, kx + 3, ty + 5, r == dragging ? ACCENT_TEXT : 0xFFF2F4F6);
                text(m, vt, c2 - this.textRenderer.getWidth(vt), y + 6, ACCENT);
                final int a = tx1;
                final int bnd = tx2;
                final String base = cardId + "/" + r.label;
                final int nth = sliderKeyCount.merge(base, 1, Integer::sum);
                final String key = base + "#" + nth;
                if (key.equals(lastSliderKey)) {
                    // 同じ行を作り直したものに差し替える。中項目や条件が OFF になった行は対象から外す
                    lastSlider = enabled ? r : null;
                }
                if (enabled && inside(mx, my, rx, ry, rx + rw, ry + rh) && inClip(mx, my)) {
                    hoverSlider = r;
                    hoverSliderKey = key;
                }
                hit(tx1 - 4, y, tx2 + 4, y + h, b -> {
                    dragging = r;
                    lastSlider = r;
                    lastSliderKey = key;
                    dragX1 = a;
                    dragX2 = bnd;
                });
                break;
            }
            case CHOICE:
                if (r.second != null) {
                    // 2つの選択肢を2段に重ねる(下がもう1つ)。幅はそろえる
                    int bw = Math.max(choiceWidth(r), choiceWidth(r.second));
                    renderChoice(m, r, c2 - bw, y, c2, ROW_H, mx, my);
                    renderChoice(m, r.second, c2 - bw, y + ROW_H, c2, ROW_H, mx, my);
                } else {
                    renderChoice(m, r, c1, y, c2, h, mx, my);
                }
                break;
            case NUMBER:
                renderNumber(m, cardId, r, y, c2, h, mx, my);
                break;
            case KEY: {
                final KeyBinding k = r.key;
                String s;
                int c;
                if (k == waitingKey) {
                    s = "> ? <";
                    c = GOLD;
                } else if (k.isUnbound()) {
                    s = Lang.t("なし");
                    c = DIM;
                } else {
                    s = k.getBoundKeyLocalizedText().getString();
                    c = conflicts(k) ? 0xFFFF6A60 : TEXT;
                }
                int bw = Math.max(64, this.textRenderer.getWidth(s) + 12);
                int bx = c2 - bw;
                box(m, bx, y + 2, c2, y + h - 2, SIDE);
                outline(m, bx, y + 2, c2, y + h - 2, k == waitingKey ? GOLD : LINE2);
                DrawableHelper.fill(m, bx + 1, y + h - 3, c2 - 1, y + h - 2, LINE2);
                centered(m, s, bx + bw / 2, y + 6, c);
                hit(rx, ry, rx + rw, ry + rh, b -> waitingKey = k);
                break;
            }
            case BUTTON: {
                String s = r.text.get();
                int bw = this.textRenderer.getWidth(s) + 16;
                int bx = c2 - bw;
                boolean bh = inside(mx, my, bx, y + 2, c2, y + h - 2);
                box(m, bx, y + 2, c2, y + h - 2, bh ? 0xFF262D36 : 0xFF1B2027);
                outline(m, bx, y + 2, c2, y + h - 2, LINE2);
                centered(m, s, bx + bw / 2, y + 6, TEXT);
                hit(bx, y + 2, c2, y + h - 2, b -> {
                    r.action.run();
                    PracticeConfig.save();
                });
                break;
            }
            default:
                break;
        }
    }

    /**
     * 2つの値を棒で並べる行(prenav基準値の自動測定の結果)。左から 名前 / B の棒と平均 / U の棒と平均。
     * 棒は 0〜100%。薄い棒 = 平均まで、濃い帯 = 最小〜最大、白い線 = 平均。細かい数字は右の説明に出す
     */
    private void renderMeter(MatrixStack m, Row r, int x, int y, int w, int h, boolean hover) {
        int labelW = Math.max(70, w * 40 / 100);
        int colW = (w - labelW - 8) / 2;
        int ax = x + labelW;
        int bx = ax + colW + 6;
        if (r.meterA == null && r.meterB == null) {
            text(m, trim(r.label, labelW - 8), x + 6, y + 2, DIM);
            text(m, trim("blockentities", colW), ax, y + 2, ACCENT_TEXT);
            text(m, trim("unspecified", colW), bx, y + 2, GOLD);
            if (hover && r.doc != null) {
                hoverDocTitle = Lang.t("blockentities と unspecified");
                hoverDoc = r.doc;
            }
            return;
        }
        if (hover) {
            box(m, x, y, x + w, y + h, ROW_HOVER);
            hoverDocTitle = r.label;
            hoverDoc = r.doc;
        }
        int tx = x + 12;
        if (r.painter != null) {
            paintIcon(m, r.painter, x + 12, y + 1, 12);
            tx += 15;
        } else if (r.icon != null) {
            itemScaled(r.icon.get(), x + 12, y + 1, 0.75F);
            tx += 15;
        }
        text(m, trim(r.label, labelW - (tx - x) - 2), tx, y + 3, TEXT);
        meterBar(m, ax, y, colW, r.meterA, ACCENT);
        meterBar(m, bx, y, colW, r.meterB, GOLD);
    }

    private void meterBar(MatrixStack m, int x, int y, int w, double[] v, int color) {
        if (v == null) {
            return;
        }
        String num = String.format(java.util.Locale.ROOT, "%.1f", v[0]);
        int numW = this.textRenderer.getWidth("00.0") + 4;
        int bw = Math.max(20, w - numW - 4);
        int by = y + 5;
        int rgb = color & 0x00FFFFFF;
        DrawableHelper.fill(m, x, by, x + bw, by + 5, 0xFF1A1F26);
        int mean = x + (int) Math.round(bw * Math.max(0.0D, Math.min(1.0D, v[0] / 100.0D)));
        int r1 = x + (int) Math.round(bw * Math.max(0.0D, Math.min(1.0D, v[1] / 100.0D)));
        int r2 = x + (int) Math.round(bw * Math.max(0.0D, Math.min(1.0D, v[2] / 100.0D)));
        DrawableHelper.fill(m, x, by + 1, mean, by + 4, rgb | 0x60000000);
        DrawableHelper.fill(m, r1, by, Math.max(r1 + 1, r2), by + 5, rgb | 0xD0000000);
        DrawableHelper.fill(m, mean, by - 1, mean + 1, by + 6, 0xFFFFFFFF);
        text(m, num, x + bw + 4 + numW - 4 - this.textRenderer.getWidth(num), y + 3, TEXT);
    }

    /** 選択肢: 全部が入るなら横並び(押したものが選ばれる)、入らなければ「‹ 今の値 ›」(左右で前後) */
    private void renderChoice(MatrixStack m, final Row r, int x1, int y, int x2, int h, int mx, int my) {
        final String[] opts = r.options;
        final int cur = r.iget.getAsInt();
        int total = 4;
        for (String o : opts) {
            total += this.textRenderer.getWidth(o) + 10;
        }
        int top = y + 2;
        int bottom = y + h - 2;
        r.drawnArrows = r.arrows || total > x2 - x1;
        if (!r.arrows && total <= x2 - x1) {
            int bx = x2 - total;
            box(m, bx, top, x2, bottom, SIDE);
            outline(m, bx, top, x2, bottom, LINE2);
            int ox = bx + 2;
            for (int i = 0; i < opts.length; i++) {
                final int idx = i;
                int ow = this.textRenderer.getWidth(opts[i]) + 10;
                boolean sel = i == cur;
                boolean hover = inside(mx, my, ox, top + 2, ox + ow, bottom - 2);
                if (sel) {
                    box(m, ox, top + 2, ox + ow, bottom - 2, ACCENT);
                } else if (hover) {
                    box(m, ox, top + 2, ox + ow, bottom - 2, 0xFF222932);
                }
                text(m, opts[i], ox + 5, y + 6, sel ? ON_ACCENT : 0xFFC9CFD6);
                hit(ox, top, ox + ow, bottom, b -> pick(r, idx));
                ox += ow;
            }
            return;
        }
        // 前後に回す。幅は一番長い選択肢に合わせる(行の右側いっぱいには広げない)
        int longest = 0;
        for (String o : opts) {
            longest = Math.max(longest, this.textRenderer.getWidth(o));
        }
        x1 = r.second != null || r.paired ? x1 : Math.max(x1, x2 - (longest + 34)); // 2段のときは渡された幅のまま
        box(m, x1, top, x2, bottom, SIDE);
        outline(m, x1, top, x2, bottom, LINE2);
        String s = cur >= 0 && cur < opts.length ? opts[cur] : "—";
        boolean hl = inside(mx, my, x1, top, x1 + 14, bottom);
        boolean hr = inside(mx, my, x2 - 14, top, x2, bottom);
        text(m, "<", x1 + 5, y + 6, hl ? ACCENT : MUTED);
        text(m, ">", x2 - 10, y + 6, hr ? ACCENT : MUTED);
        centered(m, trim(s, x2 - x1 - 30), (x1 + x2) / 2, y + 6, TEXT);
        final int n = opts.length;
        hit(x1, top, (x1 + x2) / 2, bottom, b -> pick(r, cur < 0 ? n - 1 : (cur + n - 1) % n));
        hit((x1 + x2) / 2, top, x2, bottom, b -> pick(r, b == 1 ? (cur < 0 ? n - 1 : (cur + n - 1) % n) : (cur + 1) % n));
    }

    /** 左右の矢印の形で出すときの幅 */
    private int choiceWidth(Row r) {
        int longest = 0;
        for (String o : r.options) {
            longest = Math.max(longest, this.textRenderer.getWidth(o));
        }
        return longest + 34;
    }

    private static void pick(Row r, int i) {
        r.iset.accept(i);
        if (r.after != null) {
            r.after.run();
        }
        PracticeConfig.save();
    }

    // ---- 数を打ち込む箱。箱を押すと打ち込める。Enter・Esc・ほかを押すと決まる

    /** 打ち込み中の行(カード + 名前で見分ける。行は毎回作り直されるので、今の Row は描くたびに入れ直す) */
    private String numberKey;
    private Row numberRow;
    private String numberText = "";

    private void renderNumber(MatrixStack m, String cardId, final Row r, int y, int c2, int h, int mx, int my) {
        final String key = cardId + "/" + r.label;
        boolean editing = key.equals(numberKey);
        if (editing) {
            numberRow = r;
        }
        String unit = r.fmt == null ? "" : r.fmt.apply(r.iget.getAsInt());
        // 数 → 単位の順(「xx 個以上」)。単位の欄は一番長い言葉の幅で取って、並びをそろえる
        int unitW = unit.isEmpty() ? 0 : Math.max(this.textRenderer.getWidth(unit), this.textRenderer.getWidth(Lang.t("問わない"))) + 6;
        int bw = 14;
        int boxW = 34;
        int up2 = c2 - unitW;
        int up1 = up2 - bw;
        int bx2 = up1 - 2;
        int bx1 = bx2 - boxW;
        int dn2 = bx1 - 2;
        int dn1 = dn2 - bw;
        int top = y + 3;
        int bottom = y + h - 3;
        if (unitW > 0) {
            text(m, unit, up2 + 6, y + 6, MUTED);
        }
        for (int i = 0; i < 2; i++) {
            int a1 = i == 0 ? dn1 : up1;
            int a2 = i == 0 ? dn2 : up2;
            boolean hv = inside(mx, my, a1, top, a2, bottom);
            box(m, a1, top, a2, bottom, hv ? 0xFF262D36 : 0xFF1B2027);
            outline(m, a1, top, a2, bottom, LINE2);
            centered(m, i == 0 ? "▼" : "▲", (a1 + a2) / 2, y + 6, TEXT);
            final int d = i == 0 ? -1 : 1;
            hit(a1, top, a2, bottom, b -> {
                commitNumber();
                int v = Math.max(r.min, Math.min(r.max, r.iget.getAsInt() + d * (hasShiftDown() ? 10 : 1)));
                r.iset.accept(v);
                if (r.after != null) {
                    r.after.run();
                }
                PracticeConfig.save();
            });
        }
        box(m, bx1, top, bx2, bottom, SIDE);
        outline(m, bx1, top, bx2, bottom, editing ? ACCENT : LINE2);
        String s = editing ? numberText : String.valueOf(r.iget.getAsInt());
        text(m, s, bx2 - 4 - this.textRenderer.getWidth(s), y + 6, editing ? TEXT : ACCENT);
        if (editing && caretOn()) {
            DrawableHelper.fill(m, bx2 - 3, y + 5, bx2 - 2, y + 15, TEXT);
        }
        hit(bx1, top, bx2, bottom, b -> {
            commitNumber();
            numberKey = key;
            numberRow = r;
            numberText = String.valueOf(r.iget.getAsInt());
            caretFrom = net.minecraft.util.Util.getMeasuringTimeMs();
        });
    }

    /** 打ち込んだ数を決める(範囲に収める)。打ち込み中でなければ何もしない */
    private void commitNumber() {
        if (numberKey == null || numberRow == null) {
            numberKey = null;
            return;
        }
        Row r = numberRow;
        numberKey = null;
        numberRow = null;
        if (numberText.isEmpty()) {
            return;
        }
        try {
            int v = Math.max(r.min, Math.min(r.max, Integer.parseInt(numberText)));
            r.iset.accept(v);
            if (r.after != null) {
                r.after.run();
            }
            PracticeConfig.save();
        } catch (NumberFormatException ignored) {
            // 数でなければ元のまま
        }
    }

    // ---- チェックボックス付きのタブ

    /**
     * チェックボックス付きのタブ。1列に同じ幅で並べ、選んでいるタブは下の線を切って中身とつなげる。
     * □ を押すと ON/OFF だけ(タブは切り替えない)、名前を押すとタブを切り替える
     */
    private int tabLayout(Row r, int x, int y, int w, MatrixStack m) {
        int tabH = 16;
        int n = Math.max(1, r.tabs.size());
        if (m == null) {
            return tabH + 2;
        }
        int tw = w / n;
        int base = y + tabH;
        int mx = lastMouseX;
        int my = lastMouseY;
        // 下の線(選んでいるタブの下だけ切る)
        DrawableHelper.fill(m, x, base, x + w, base + 1, LINE2);
        for (int i = 0; i < n; i++) {
            final UiModel.Tab t = r.tabs.get(i);
            int cx = x + i * tw;
            int cw = i == n - 1 ? x + w - cx : tw;
            boolean sel = t.selected.getAsBoolean();
            boolean on = t.checked.getAsBoolean();
            boolean hover = inside(mx, my, cx, y, cx + cw, base) && inClip(mx, my);
            int ty = sel ? y : y + 2;
            box(m, cx + 1, ty, cx + cw - 1, base + (sel ? 1 : 0), sel ? 0xFF1E252E : hover ? 0xFF181D24 : 0xFF121519);
            // 上と左右の線(選んでいないタブは少し低く・暗く)
            int lc = sel ? ACCENT : LINE2;
            DrawableHelper.fill(m, cx + 1, ty, cx + cw - 1, ty + 1, lc);
            DrawableHelper.fill(m, cx, ty + 1, cx + 1, base, lc);
            DrawableHelper.fill(m, cx + cw - 1, ty + 1, cx + cw, base, lc);
            if (sel) {
                DrawableHelper.fill(m, cx + 1, ty + 1, cx + cw - 1, ty + 2, ACCENT);
            }
            // □ / ☑
            int bx = cx + 5;
            int by = ty + 4;
            outline(m, bx, by, bx + 9, by + 9, on ? ACCENT : MUTED);
            if (on) {
                DrawableHelper.fill(m, bx + 2, by + 2, bx + 7, by + 7, ACCENT);
            }
            String label = trim(t.label, cw - 22);
            text(m, label, cx + 18, ty + 5, sel ? ACCENT_TEXT : on ? TEXT : MUTED);
            if (hover) {
                hoverDocTitle = t.label;
                hoverDoc = t.doc != null ? t.doc : r.doc;
                hoverPreview = sectionPreview;
            }
            hit(cx, y, cx + 16, base, b -> {
                t.toggle.run();
                PracticeConfig.save();
            });
            hit(cx + 16, y, cx + cw, base, b -> t.select.run());
        }
        return tabH + 2;
    }

    /** タグを折り返して並べる。m が null なら高さだけ数える */
    /** 行の頭・タグの絵(mob の模型など)。描けなくても画面は出す */
    private static void paintIcon(MatrixStack m, UiModel.IconPainter p, int x, int y, int size) {
        try {
            p.paint(m, x, y, size);
        } catch (RuntimeException ignored) {
            // 描けなくても続ける
        }
    }

    private int chipLayout(List<Chip> chips, int x, int y, int w, MatrixStack m, Row shared) {
        int cx = x;
        int cy = y;
        int chipH = 14;
        for (final Chip c : chips) {
            int iconWidth = c.icon == null && c.painter == null ? 0 : 12;
            int cw = this.textRenderer.getWidth(c.label) + 14 + iconWidth;
            if (cx > x && (c.newLine || cx + cw > x + w)) {
                cx = x;
                cy += chipH + 4;
            }
            if (m != null) {
                boolean on = c.on.getAsBoolean();
                boolean fixed = c.toggle == null;
                int mx = lastMouseX;
                int my = lastMouseY;
                boolean hover = inside(mx, my, cx, cy, cx + cw, cy + chipH) && inClip(mx, my);
                if (fixed) {
                    outline(m, cx, cy, cx + cw, cy + chipH, OFF);
                    text(m, c.label, cx + 7 + iconWidth, cy + 3, MUTED);
                } else if (on) {
                    box(m, cx, cy, cx + cw, cy + chipH, ACCENT_DARK);
                    outline(m, cx, cy, cx + cw, cy + chipH, ACCENT);
                    text(m, c.label, cx + 7 + iconWidth, cy + 3, ACCENT_TEXT);
                } else {
                    if (hover) {
                        box(m, cx, cy, cx + cw, cy + chipH, 0xFF1B2129);
                    }
                    outline(m, cx, cy, cx + cw, cy + chipH, LINE2);
                    text(m, c.label, cx + 7 + iconWidth, cy + 3, MUTED);
                }
                if (c.painter != null) paintIcon(m, c.painter, cx + 4, cy + 2, 10);
                else if (c.icon != null) itemScaled(c.icon.get(), cx+4, cy+2, .625F);
                // 説明のないチップの並び(Arcsight・preemptive navigation の対象)は、乗せても説明欄を変えない
                if (hover && !(shared != null && shared.doc == null)) {
                    hoverDocTitle = shared == null ? c.label : shared.label;
                    hoverDoc = shared == null ? c.doc : shared.doc;
                    hoverPreview = chipRowPreview != null ? chipRowPreview : shared != null ? null : c.icon == null ? sectionPreview : null;
                }
                if (!fixed) {
                    hit(cx, cy, cx + cw, cy + chipH, b -> {
                        c.toggle.run();
                        PracticeConfig.save();
                    });
                }
            }
            cx += cw + 4;
        }
        return cy - y + chipH;
    }

    // ------------------------------------------------------------ 部品の描き方

    private void toggle(MatrixStack m, String key, boolean on, int x, int y) {
        Float a = anim.get(key);
        float target = on ? 1.0F : 0.0F;
        float v = a == null ? target : a + (target - a) * 0.35F;
        if (Math.abs(v - target) < 0.02F) {
            v = target;
        }
        anim.put(key, v);
        int track = lerpColor(OFF, ACCENT, v);
        box(m, x, y, x + 20, y + 10, track);
        int kx = x + 1 + Math.round(10 * v);
        box(m, kx, y + 1, kx + 8, y + 9, 0xFFF2F4F6);
    }

    private void text(MatrixStack m, String s, int x, int y, int c) {
        this.textRenderer.draw(m, s, x, y, c);
    }

    private void centered(MatrixStack m, String s, int cx, int y, int c) {
        this.textRenderer.draw(m, s, cx - this.textRenderer.getWidth(s) / 2.0F, y, c);
    }

    private void item(net.minecraft.item.ItemStack s, int x, int y) {
        try {
            this.client.getItemRenderer().renderGuiItemIcon(s, x, y);
        } catch (RuntimeException ignored) {
            // アイコンが描けなくても画面は出す
        }
    }

    /** アイテムを縮めて描く(行の高さに合わせる。0.75 で 12 ピクセル) */
    private void itemScaled(net.minecraft.item.ItemStack s, int x, int y, float scale) {
        com.mojang.blaze3d.systems.RenderSystem.pushMatrix();
        com.mojang.blaze3d.systems.RenderSystem.translatef(x, y, 0.0F);
        com.mojang.blaze3d.systems.RenderSystem.scalef(scale, scale, 1.0F);
        item(s, 0, 0);
        com.mojang.blaze3d.systems.RenderSystem.popMatrix();
    }

    private String trim(String s, int w) {
        if (w <= 0) {
            return "";
        }
        if (this.textRenderer.getWidth(s) <= w) {
            return s;
        }
        return this.textRenderer.trimToWidth(s, Math.max(0, w - this.textRenderer.getWidth("…"))) + "…";
    }

    /** 幅 w で折り返す(改行も守る。英数字の途中では、できるだけ空白で切る) */
    /** 行の頭に来てはいけない文字(句読点・閉じ括弧など) */
    private static final String NO_LINE_START = "。、，．）」』】！？…ー・％%):,.";

    private List<String> wrap(String s, int w) {
        List<String> out = new ArrayList<>();
        for (String para : s.split("\n", -1)) {
            StringBuilder line = new StringBuilder();
            for (int i = 0; i < para.length(); i++) {
                char ch = para.charAt(i);
                if (line.length() > 0 && this.textRenderer.getWidth(line.toString() + ch) > w) {
                    int sp = line.lastIndexOf(" ");
                    if (ch != ' ' && sp > line.length() / 2 && isAscii(line.charAt(line.length() - 1))) {
                        out.add(line.substring(0, sp));
                        line = new StringBuilder(line.substring(sp + 1));
                    } else if (NO_LINE_START.indexOf(ch) >= 0 && line.length() > 1) {
                        // 「。」などで行を始めない(前の 1 文字と一緒に次の行へ送る)
                        out.add(line.substring(0, line.length() - 1));
                        line = new StringBuilder(line.substring(line.length() - 1));
                    } else {
                        out.add(line.toString());
                        line = new StringBuilder();
                    }
                    if (ch == ' ') {
                        continue;
                    }
                }
                line.append(ch);
            }
            out.add(line.toString());
        }
        return out;
    }

    // ------------------------------------------------------------ 切り抜きとクリックの場所

    private void pushClip(MatrixStack m, int x1, int y1, int x2, int y2) {
        clip = new int[]{x1, y1, x2, y2};
        double s = this.client.getWindow().getScaleFactor();
        int fh = this.client.getWindow().getFramebufferHeight();
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor((int) Math.floor(x1 * s), (int) Math.floor(fh - y2 * s),
                Math.max(0, (int) Math.ceil((x2 - x1) * s)), Math.max(0, (int) Math.ceil((y2 - y1) * s)));
    }

    private void popClip() {
        clip = null;
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
    }

    private boolean inClip(int mx, int my) {
        return clip == null || inside(mx, my, clip[0], clip[1], clip[2], clip[3]);
    }

    private interface Click {
        void run(int button);
    }

    private static final class Hit {
        final int x1;
        final int y1;
        final int x2;
        final int y2;
        final Click click;

        Hit(int x1, int y1, int x2, int y2, Click click) {
            this.x1 = x1;
            this.y1 = y1;
            this.x2 = x2;
            this.y2 = y2;
            this.click = click;
        }
    }

    /** クリックできる場所を登録する(切り抜き中なら、その中だけ) */
    private void hit(int x1, int y1, int x2, int y2, Click click) {
        if (clip != null) {
            x1 = Math.max(x1, clip[0]);
            y1 = Math.max(y1, clip[1]);
            x2 = Math.min(x2, clip[2]);
            y2 = Math.min(y2, clip[3]);
            if (x2 <= x1 || y2 <= y1) {
                return;
            }
        }
        hits.add(new Hit(x1, y1, x2, y2, click));
    }

    // ------------------------------------------------------------ 入力

    private int lastMouseX;
    private int lastMouseY;

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        lastMouseX = (int) mx;
        lastMouseY = (int) my;
        if (waitingKey != null) {
            // マウスのボタンも割り当てられる(左クリックはキャンセル扱いにしない: 左は割り当てない)
            if (button != 0) {
                assignKey(InputUtil.Type.MOUSE.createFromCode(button));
                return true;
            }
            waitingKey = null;
        }
        searchFocus = inside(mx, my, searchX1, searchY1, searchX2, searchY2);
        if (searchFocus) {
            commitNumber();
            return true;
        }
        commitNumber(); // 打ち込み中の数は、どこを押しても先に決める(箱を押し直したら、また打ち込める)
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit h = hits.get(i);
            if (inside(mx, my, h.x1, h.y1, h.x2, h.y2)) {
                playClick();
                h.click.run(button);
                if (dragging != null) {
                    dragTo(mx);
                }
                return true;
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        lastMouseX = (int) mx;
        lastMouseY = (int) my;
        if (dragging != null) {
            dragTo(mx);
            return true;
        }
        if (barDragging) {
            scroll = barGrabScroll + (my - barGrabY) * barScale; // 範囲は描くときに収める
            return true;
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    private void dragTo(double mx) {
        Row r = dragging;
        double t = clamp((mx - dragX1) / Math.max(1, dragX2 - dragX1), 0, 1);
        int v = r.min + (int) Math.round((r.max - r.min) * t / r.step) * r.step;
        v = Math.max(r.min, Math.min(r.max, v));
        if (v != r.iget.getAsInt()) {
            r.iset.accept(v);
        }
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        if (barDragging) {
            barDragging = false;
            return true;
        }
        if (dragging != null) {
            finishDrag();
            return true;
        }
        return super.mouseReleased(mx, my, button);
    }

    /** スライダーを離したときの処理(水・溶岩の絵の作り直し、シードの条件の保存など)。ドラッグ中に閉じたときも走らせる */
    private void finishDrag() {
        Row r = dragging;
        dragging = null;
        if (r.after != null) {
            r.after.run();
        }
        PracticeConfig.save();
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double amount) {
        if (asideMax > 0 && asideRect != null && mx >= asideRect[0] && mx < asideRect[2] && my >= asideRect[1] && my < asideRect[3]) {
            asideScroll = (int) Math.max(0, Math.min(asideMax, asideScroll - amount * 10));
            return true;
        }
        scroll -= amount * 18;
        return true;
    }

    @Override
    public boolean charTyped(char chr, int modifiers) {
        caretFrom = net.minecraft.util.Util.getMeasuringTimeMs();
        if (numberKey != null) {
            if (chr >= '\uFF10' && chr <= '\uFF19') {
                chr = (char) ('0' + (chr - '\uFF10')); // 日本語入力の全角の数字も受ける
            }
            if (chr >= '0' && chr <= '9' && numberText.length() < 6) {
                numberText = numberText.equals("0") ? String.valueOf(chr) : numberText + chr;
            }
            return true;
        }
        if (searchFocus) {
            if (chr >= ' ' && chr != '§' && chr != 127) {
                query += chr;
                scroll = 0;
            }
            return true;
        }
        return super.charTyped(chr, modifiers);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        caretFrom = net.minecraft.util.Util.getMeasuringTimeMs();
        if (waitingKey != null) {
            assignKey(keyCode == 256 ? InputUtil.UNKNOWN_KEY : InputUtil.fromKeyCode(keyCode, scanCode));
            return true;
        }
        if (numberKey != null) {
            if (keyCode == 259) { // Backspace
                if (!numberText.isEmpty()) {
                    numberText = numberText.substring(0, numberText.length() - 1);
                }
            } else if (keyCode == 256 || keyCode == 257 || keyCode == 335 || keyCode == 258) { // Esc / Enter / Tab
                commitNumber();
            }
            return true;
        }
        if (searchFocus) {
            if (keyCode == 259) { // Backspace
                if (!query.isEmpty()) {
                    query = query.substring(0, query.length() - 1);
                }
                return true;
            }
            if (keyCode == 256 || keyCode == 257 || keyCode == 335) { // Esc / Enter
                searchFocus = false;
                if (keyCode == 256) {
                    query = "";
                }
                return true;
            }
            return true; // 文字は charTyped で受ける
        }
        if (keyCode == 256) { // Esc
            if (!query.isEmpty()) {
                query = "";
                return true;
            }
        }
        if (keyCode == 262 || keyCode == 263) { // → / ←: スライダーを1目盛り動かす
            Row r = hoverSlider != null ? hoverSlider : lastSlider;
            String rKey = hoverSlider != null ? hoverSliderKey : lastSliderKey;
            if (r != null && r.kind == Row.Kind.SLIDER && dragging == null) {
                int v = r.iget.getAsInt() + (keyCode == 262 ? r.step : -r.step);
                v = Math.max(r.min, Math.min(r.max, v));
                if (v != r.iget.getAsInt()) {
                    r.iset.accept(v);
                    if (r.after != null) {
                        r.after.run();
                    }
                    PracticeConfig.save();
                }
                lastSlider = r;
                lastSliderKey = rKey;
                return true;
            }
        }
        if (keyCode == 70 && hasControlDown()) { // Ctrl+F
            searchFocus = true;
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    /** バニラのボタンと同じ「カチッ」 */
    static void playClick() {
        try {
            MinecraftClient.getInstance().getSoundManager().play(PositionedSoundInstance.master(SoundEvents.UI_BUTTON_CLICK, 1.0F));
        } catch (RuntimeException ignored) {
            // 音が鳴らなくても操作は続ける
        }
    }

    private void assignKey(InputUtil.Key key) {
        playClick();
        this.client.options.setKeyCode(waitingKey, key);
        KeyBinding.updateKeysByCode();
        this.client.options.write();
        waitingKey = null;
    }

    private boolean conflicts(KeyBinding k) {
        if (k.isUnbound()) {
            return false;
        }
        for (KeyBinding o : this.client.options.keysAll) {
            if (o != k && !o.isUnbound() && k.equals(o)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void onClose() {
        if (dragging != null) {
            finishDrag();
        }
        PracticeConfig.save();
        MissionManager.INSTANCE.save();
        this.client.openScreen(this.parent);
    }
}
