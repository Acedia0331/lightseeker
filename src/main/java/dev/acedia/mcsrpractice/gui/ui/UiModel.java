package dev.acedia.mcsrpractice.gui.ui;

import dev.acedia.mcsrpractice.Lang;
import net.minecraft.client.options.KeyBinding;
import net.minecraft.item.ItemStack;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

/**
 * 設定画面(PracticeUi)の中身の定義。
 * 大項目(Group)→ 機能カード(Card)→ 設定の行(Row)。画面はこの定義から自動で組み立てる。
 * 値の読み書きはラムダで PracticeConfig などに直接つなぐ(保存は画面側でまとめて行う)。
 * 名前・説明・選択肢・ボタンの字は、ここで作るときに Lang.t で訳す(呼ぶ側は日本語のまま書く)。
 */
public final class UiModel {
    private UiModel() {
    }

    /** 説明の上に出す「実際の表示」の見本。描いた高さを返す */
    public interface Preview {
        int draw(net.minecraft.client.gui.DrawableHelper dh, net.minecraft.client.util.math.MatrixStack m, int x, int y, int w);
    }

    /** 押せる所・右の欄の中身を登録する(Panel・Aside から) */
    interface Sink {
        void click(int x1, int y1, int x2, int y2, Runnable r);

        /** この四角にマウスが乗っている間、右の欄に aside を出す(離れても次に別の所に乗るまで残る) */
        void aside(int x1, int y1, int x2, int y2, Aside aside);

        boolean hover(int x1, int y1, int x2, int y2);
    }

    /** 中項目の中に自由に描く行(練習の記録の表など) */
    interface Panel {
        int height(int w);

        void draw(net.minecraft.client.util.math.MatrixStack m, int x, int y, int w, Sink s);
    }

    /** 右の欄に自由に描く中身(押せる所あり) */
    interface Aside {
        void draw(net.minecraft.client.util.math.MatrixStack m, int x, int y, int w, int h, Sink s);
    }

    /** 大項目(左のサイドバー) */
    public static final class Group {
        final String name;
        final String sub;
        final Supplier<ItemStack> icon;
        final List<Card> cards = new ArrayList<>();

        Group(String name, String sub, Supplier<ItemStack> icon) {
            this.name = Lang.t(name);
            this.sub = Lang.t(sub);
            this.icon = icon;
        }

        /** スライダーのバーの左端・右端を、グループ内のすべてのカードでそろえる(SeedPicker) */
        boolean alignSliders;
        /** 今は出ていない行も含めて、いちばん長くなりうる名前と値(切り替えでバーの位置が動かないように) */
        String[] alignLabels = new String[0];
        String[] alignValues = new String[0];

        Group alignSliders(String[] labels, String[] values) {
            this.alignSliders = true;
            this.alignLabels = Lang.t(labels);
            this.alignValues = Lang.t(values);
            return this;
        }

        Group add(Card c) {
            cards.add(c);
            c.group = this;
            return this;
        }
    }

    /** 機能カード(中央のグリッド)。押すと詳細(行の一覧)を開く */
    public static final class Card {
        final String id;
        final String name;
        final String desc;
        final Supplier<ItemStack> icon;
        Group group;
        /** カード右上のスイッチ(null = スイッチなし) */
        BooleanSupplier master;
        Consumer<Boolean> setMaster;
        /** 行の一覧(毎フレーム作り直してよい。null = 行なし) */
        Supplier<List<Row>> rows = Collections::emptyList;
        /** 説明の初期値(どの行にも乗っていないとき) */
        String doc;
        /** ミッションのカード(右側に進み具合を出す) */
        boolean mission;
        /** 実際の表示の見本(null = なし) */
        Preview preview;

        Card(String id, String name, String desc, Supplier<ItemStack> icon) {
            this.id = id;
            this.name = Lang.t(name);
            this.desc = Lang.t(desc);
            this.icon = icon;
            this.doc = this.desc;
        }

        /** 使えるときだけ true(null = いつも使える)。使えないときは項目ごと灰色にして押せなくする */
        BooleanSupplier available;

        /** ON のときだけ true(null = いつも ON)。OFF のときは見出しの名前を灰色にする(行は押せるまま) */
        BooleanSupplier active;

        Card active(BooleanSupplier a) {
            this.active = a;
            return this;
        }

        Card when(BooleanSupplier a) {
            this.available = a;
            return this;
        }

        Card master(BooleanSupplier get, Consumer<Boolean> set) {
            this.master = get;
            this.setMaster = set;
            return this;
        }

        Card rows(Row... rs) {
            final List<Row> list = new ArrayList<>();
            Collections.addAll(list, rs);
            this.rows = () -> list;
            return this;
        }

        Card rows(Supplier<List<Row>> rs) {
            this.rows = rs;
            return this;
        }

        Card doc(String d) {
            this.doc = Lang.t(d);
            return this;
        }

        Card preview(Preview p) {
            this.preview = p;
            return this;
        }
    }

    /** 行の頭の絵 */
    interface IconPainter {
        void paint(net.minecraft.client.util.math.MatrixStack m, int x, int y, int size);
    }

    /** 設定の行 */
    public static final class Row {
        enum Kind { HEADER, INFO, NOTE, SUBHEAD, TOGGLE, SLIDER, CHOICE, KEY, BUTTON, CHIPS, METER, NUMBER, TABS, ACTION, PANEL }

        boolean sharedChipDoc;
        /** Global settings within a feature card remain usable when its master is off. */
        boolean independent;
        Row independent() { independent=true; return this; }
        final Kind kind;
        final String label;
        final String doc;
        /** INFO の中身 / BUTTON の字 */
        Supplier<String> text;
        BooleanSupplier get;
        Consumer<Boolean> set;
        IntSupplier iget;
        IntConsumer iset;
        int min;
        int max;
        int step;
        IntFunction<String> fmt;
        /** CHOICE の選択肢の表示名 */
        String[] options;
        KeyBinding key;
        Runnable action;
        List<Chip> chips;
        List<Tab> tabs;
        /** 値を変えた後(スライダーは離したとき) */
        Runnable after;
        /** この行だけの見本(null ならカードの見本) */
        Preview preview;
        /** METER の値: {平均, 最小, 最大} を2つ(左 = B、右 = U)。両方 null なら列の見出し */
        double[] meterA;
        double[] meterB;
        /** SLIDER の目印(白い細い線。バニラの値など)。MIN_VALUE = なし */
        int mark = Integer.MIN_VALUE;
        /** 操作部品を広くする(wide) */
        boolean wide;
        /** 見出しを青ではなく白で出す */
        boolean plain;

        Row plain() {
            this.plain = true;
            return this;
        }
        /** 行の上に区切りの線を引く(カードの最初の行には引かない) */
        boolean rule;

        Row rule() {
            this.rule = true;
            return this;
        }
        /** false の間はグレーアウトして押せなくする(構造物のスイッチが OFF のときの、その下の行) */
        java.util.function.BooleanSupplier enabled;
        /** 行の頭に出すアイコン(METER / SUBHEAD。null = なし) */
        Supplier<ItemStack> icon;
        /** アイテムの代わりに行の頭に描く絵(mob の模型など)。(x, y) から size px の枠に描く */
        IconPainter painter;

        Row painter(IconPainter p) {
            this.painter = p;
            this.icon = () -> ItemStack.EMPTY;
            return this;
        }

        private Row(Kind kind, String label, String doc) {
            this.kind = kind;
            this.label = Lang.t(label);
            this.doc = Lang.t(doc);
        }

        static Row header(String label) {
            return new Row(Kind.HEADER, label, null);
        }

        static Row info(Supplier<String> text, String doc) {
            Row r = new Row(Kind.INFO, "", doc);
            r.text = () -> Lang.t(text.get());
            return r;
        }

        Panel panel;

        /** 自由に描く行 */
        static Row panel(Panel p) {
            Row r = new Row(Kind.PANEL, "", null);
            r.panel = p;
            return r;
        }

        /** 薄い字の補足(いつ測ったか など、目立たせなくていいもの) */
        static Row note(Supplier<String> text, String doc) {
            Row r = new Row(Kind.NOTE, "", doc);
            r.text = () -> Lang.t(text.get());
            return r;
        }

        /** 行の中の小見出し(HEADER より小さい。棒の行をまとめる) */
        static Row subhead(String label, String doc) {
            return new Row(Kind.SUBHEAD, label, doc);
        }

        static Row toggle(String label, BooleanSupplier get, Consumer<Boolean> set, String doc) {
            Row r = new Row(Kind.TOGGLE, label, doc);
            r.get = get;
            r.set = set;
            return r;
        }

        static Row slider(String label, IntSupplier get, IntConsumer set, int min, int max, int step, IntFunction<String> fmt, String doc) {
            Row r = new Row(Kind.SLIDER, label, doc);
            r.iget = get;
            r.iset = set;
            r.min = min;
            r.max = max;
            r.step = Math.max(1, step);
            r.fmt = fmt == null ? null : v -> Lang.t(fmt.apply(v));
            return r;
        }

        /** 選択肢。index が -1 なら「—」 */
        static Row choice(String label, String[] options, IntSupplier index, IntConsumer set, String doc) {
            Row r = new Row(Kind.CHOICE, label, doc);
            r.options = Lang.t(options);
            r.iget = index;
            r.iset = set;
            return r;
        }

        static <E extends Enum<E>> Row choice(String label, E[] values, Function<E, String> name, Supplier<E> get, Consumer<E> set, String doc) {
            String[] opts = new String[values.length];
            for (int i = 0; i < values.length; i++) {
                opts[i] = name.apply(values[i]);
            }
            return choice(label, opts, () -> get.get().ordinal(), i -> set.accept(values[i]), doc);
        }

        static Row key(KeyBinding k, String label, String doc) {
            Row r = new Row(Kind.KEY, label, doc);
            r.key = k;
            return r;
        }

        static Row button(String label, String text, Runnable action, String doc) {
            Row r = new Row(Kind.BUTTON, label, doc);
            final String shown = Lang.t(text);
            r.text = () -> shown;
            r.action = action;
            return r;
        }

        /** 中項目の一番下の真ん中に置く大きなボタン(探索を開始する・目標を設定する など) */
        /** 説明を毎回作り直す(null なら doc) */
        Supplier<String> docFn;

        Row docFn(Supplier<String> f) {
            this.docFn = f == null ? null : () -> Lang.t(f.get());
            return this;
        }

        /** ACTION のボタンを青く目立たせる間 true */
        BooleanSupplier highlight;

        Row highlight(BooleanSupplier h) {
            this.highlight = h;
            return this;
        }

        /** CHOICE を、入りきっても左右の矢印で切り替える形で出す */
        boolean arrows;
        /** 前に描いたとき左右の矢印の形で出した(入りきらなかったときも。説明の <> に使う) */
        boolean drawnArrows;

        Row arrows() {
            this.arrows = true;
            return this;
        }

        /** 同じ項目の2段目に出す、もう1つの選択肢(左右の矢印。 のドラゴンの向き。 2段に) */
        Row second;
        /** 2段目の選択肢である */
        boolean paired;

        Row and(Row other) {
            this.second = other;
            other.arrows = true;
            other.paired = true;
            return this;
        }

        /** ACTION の説明欄の見出し(ボタンの字が変わっても見出しは変えないとき) */
        String docTitle;

        Row docTitle(String t) {
            this.docTitle = t;
            return this;
        }

        static Row action(Supplier<String> text, Runnable action, String doc) {
            Row r = new Row(Kind.ACTION, "", doc);
            r.text = () -> Lang.t(text.get());
            r.action = action;
            return r;
        }

        /** ボタンの字が変わるとき */
        static Row button(String label, Supplier<String> text, Runnable action, String doc) {
            Row r = new Row(Kind.BUTTON, label, doc);
            r.text = () -> Lang.t(text.get());
            r.action = action;
            return r;
        }

        /**
         * 2つの値を棒で並べる行(prenav基準値の自動測定の結果)。棒は 0〜100%。
         * 薄い棒 = 平均まで、濃い帯 = 最小〜最大、白い線 = 平均。a と b が null なら列の見出し(labelA / labelB)
         */
        static Row meter(String label, double[] a, double[] b, String doc) {
            Row r = new Row(Kind.METER, label, doc);
            r.meterA = a;
            r.meterB = b;
            return r;
        }

        /** 数を打ち込む箱と ▲▼。fmt は箱の右に添える字(単位など) */
        static Row number(String label, IntSupplier get, IntConsumer set, int min, int max, IntFunction<String> fmt, String doc) {
            Row r = new Row(Kind.NUMBER, label, doc);
            r.iget = get;
            r.iset = set;
            r.min = min;
            r.max = max;
            r.step = 1;
            r.fmt = fmt == null ? null : v -> Lang.t(fmt.apply(v));
            return r;
        }

        static Row chips(List<Chip> chips, String title, String doc) {
            Row r = new Row(Kind.CHIPS, title, doc);
            r.chips = chips;
            r.sharedChipDoc = true;
            return r;
        }

        static Row chips(List<Chip> chips) {
            Row r = new Row(Kind.CHIPS, "", null);
            r.chips = chips;
            return r;
        }

        Row icon(Supplier<ItemStack> i) {
            this.icon = i;
            return this;
        }

        /** 条件が false の間はグレーアウト */
        Row when(java.util.function.BooleanSupplier e) {
            this.enabled = e;
            return this;
        }

        /** スライダーに白い細い線で目印を付ける(初期値・バニラの値が分かるように) */
        Row mark(int v) {
            this.mark = v;
            return this;
        }

        Row after(Runnable a) {
            this.after = a;
            return this;
        }

        Row preview(Preview p) {
            this.preview = p;
            return this;
        }
    }

    /** チェックボックス付きのタブ1つ */
    public static final class Tab {
        final String label;
        final String doc;
        final BooleanSupplier checked;
        final Runnable toggle;
        final BooleanSupplier selected;
        final Runnable select;

        Tab(String label, String doc, BooleanSupplier checked, Runnable toggle, BooleanSupplier selected, Runnable select) {
            this.label = Lang.t(label);
            this.doc = Lang.t(doc);
            this.checked = checked;
            this.toggle = toggle;
            this.selected = selected;
            this.select = select;
        }
    }

    /** 押して ON/OFF するタグ(目標の失敗条件など)。toggle が null なら飾り(押せない) */
    public static final class Chip {
        Supplier<ItemStack> icon;
        Chip icon(Supplier<ItemStack> value) { this.icon=value; return this; }
        /** アイテムの代わりに描く絵(mob の模型) */
        IconPainter painter;
        Chip painter(IconPainter p) { this.painter=p; return this; }
        /** このチップから次の段に並べる */
        boolean newLine;
        Chip newLine() { this.newLine = true; return this; }
        final String label;
        final String doc;
        final BooleanSupplier on;
        final Runnable toggle;

        Chip(String label, String doc, BooleanSupplier on, Runnable toggle) {
            this.label = Lang.t(label);
            this.doc = Lang.t(doc);
            this.on = on;
            this.toggle = toggle;
        }
    }

}
