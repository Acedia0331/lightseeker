package dev.acedia.mcsrpractice.gui.ui;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.acedia.mcsrpractice.Lang;
import dev.acedia.mcsrpractice.record.Run;
import dev.acedia.mcsrpractice.record.RunSections;
import dev.acedia.mcsrpractice.record.RunStore;
import dev.acedia.mcsrpractice.seed.SeedFiles;
import dev.acedia.mcsrpractice.seed.SeedValues;
import dev.acedia.mcsrpractice.seed.world.SeedPlay;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawableHelper;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;

import java.nio.file.Files;
import java.nio.file.Path;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static dev.acedia.mcsrpractice.gui.ui.UiStyle.*;

/**
 * Pacemaker の「練習の記録」。
 * 真ん中: ランごとに同じ長さのバー(区間の比率。その間いた所の模様)と、右端にタイム(完走 = 白、リセット = 薄い白)。
 * 右の欄: 1ランの詳細(区切りごとの IGT と区間タイム、数えた値、シード、もう一度プレイする・区間の練習)。
 * 区間 = その地点に着くまで(ネザーイン/廃要塞に入った/ネザー要塞/ブラインド/エンド要塞/エンドイン/クレジット)。
 */
final class PracticeLog {
    private PracticeLog() {
    }

    static final String[] KEYS = {"nether", "bastion", "fortress", "blind", "stronghold", "end", "credits"};
    static final String[] NAMES = {"ネザーイン", "廃要塞", "ネザー要塞", "ブラインド", "エンド要塞", "エンドイン", "クレジット"};
    /** 詳細の区切りの表に出す英語の名前(表の幅に収まるよう短く。ほかの所は NAMES の訳) */
    private static final String[] TABLE_EN = {"Nether", "Bastion", "Fortress", "Blind", "Stronghold", "End", "Credits"};

    private static String tableName(int k) {
        String t = Lang.t(NAMES[k]);
        return t.equals(NAMES[k]) ? t : TABLE_EN[k]; // 訳があるとき(英語)だけ短い名前
    }
    /** 区間のアイコン(着いた所) */
    private static final net.minecraft.item.Item[] ICONS = {Items.FLINT_AND_STEEL, Items.GOLD_BLOCK, Items.BLAZE_ROD, Items.ENDER_EYE,
            Items.END_PORTAL_FRAME, Items.END_STONE, Items.DRAGON_HEAD};
    /** バーの模様(その区間にいた所) */
    private static final String[] PATTERNS = {"block/grass_block_top", "block/netherrack", "block/blackstone", "block/nether_bricks",
            "block/grass_block_top", "block/stone_bricks", "block/end_stone"};
    private static final int GRASS = 0x91BD59;
    /** バーの上に重ねて彩度を下げる色 */
    private static final int MUTE = 0x5C7A8088;
    private static final int DONE_TIME = 0xFFFFFFFF;
    private static final int RESET_TIME = 0xFF8E949C;
    private static final int N = KEYS.length;

    /** ラン1つ(完走・リセット) */
    static final class Entry {
        final Run run;
        /** 区切りに着いた tick(-1 = 通っていない) */
        final int[] at = new int[N];
        /** 区間タイム(前に着いた区切りから。-1 = なし) */
        final int[] seg = new int[N];
        final boolean done;
        /** 完走ならクレジットのタイム、リセットなら終わったときのタイム */
        final int total;
        /** リセットしたときの途中の区間(-1 = なし)と、その長さ */
        final int partialK;
        final int partial;
        Facts facts;
        boolean seedsRead;
        JsonObject seeds;
        List<String> sections;
        long sectionsAt;
        /** バーに重ねる出来事(別のスレッドで読む) */
        volatile List<Mark> marks;
        boolean marksRequested;

        Entry(Run r) {
            this.run = r;
            for (int k = 0; k < N; k++) {
                Integer t = r.splits.get(KEYS[k]);
                at[k] = t == null ? -1 : t;
                seg[k] = -1;
            }
            // 着いた順に並べて、前の区切りからの時間を区間タイムにする(廃要塞とネザー要塞の順が逆でも合う)
            List<Integer> order = new ArrayList<>();
            int maxK = -1;
            for (int k = 0; k < N; k++) {
                if (at[k] >= 0) {
                    order.add(k);
                    maxK = k;
                }
            }
            order.sort((a, b) -> Integer.compare(at[a], at[b]));
            int prev = 0;
            for (int k : order) {
                seg[k] = at[k] - prev;
                prev = at[k];
            }
            this.done = at[N - 1] >= 0;
            this.total = done ? at[N - 1] : Math.max(r.ticks, prev);
            if (!done && total > prev) {
                partialK = maxK + 1;
                partial = total - prev;
            } else {
                partialK = -1;
                partial = 0;
            }
        }
    }

    /** ランの中身から数えた値(初めて右の欄に出すときに読む) */
    static final class Facts {
        int mined;
        double damage;
        /** 2回以上交易したピグリンの数(-1 = 古い記録で分からない) */
        int piglins;
        int barters;
        int blazes;
        int pearls;
        int quickloads;
        /** 死んだ回数 */
        int deaths;
        /** 直前の区切りから廃要塞・ネザー要塞・エンド要塞までの直線距離(上下は除く。-1 = なし) */
        int toBastion = -1;
        int toFortress = -1;
        int toStronghold = -1;
        final List<String> ow = new ArrayList<>();
        String bastion;
    }

    private static List<Entry> cache = new ArrayList<>();
    private static long loadedAt;
    private static String selectedId;
    /** 切り替え: 区間練習(false = 通し)・リセット含む(false = 完走のみ)・速い順(false = 新しい順) */
    private static boolean practice;
    private static boolean withResets;
    private static boolean fastest;
    /** 区間の練習で選んでいる区切り(右の欄のランごと) */
    private static final Map<String, Integer> sectionPick = new HashMap<>();

    /** 新しいワールドで始めたランか。 より前の記録は、ネザーインが30秒未満(ネザーインがなく、ほかの区切りがある)なら途中から */
    private static boolean full(Entry e) {
        if (e.run.fresh != null) {
            return e.run.fresh;
        }
        if (e.at[0] >= 0) {
            return e.at[0] >= 600;
        }
        for (int k = 1; k < N; k++) {
            if (e.at[k] >= 0) {
                return false;
            }
        }
        return true;
    }

    static List<Entry> entries() {
        long now = System.currentTimeMillis();
        if (now - loadedAt > 3000L) {
            loadedAt = now;
            Map<String, Entry> old = new HashMap<>();
            for (Entry e : cache) {
                old.put(e.run.id, e);
            }
            List<Entry> out = new ArrayList<>();
            for (Run r : RunStore.list()) {
                if (r.imported) {
                    continue;
                }
                Entry keep = old.get(r.id);
                Entry e = keep != null && keep.run.ticks == r.ticks && keep.run.splits.equals(r.splits) ? keep : new Entry(r);
                if (e.total >= 20) {
                    out.add(e);
                }
            }
            cache = out;
        }
        List<Entry> list = new ArrayList<>();
        for (Entry e : cache) {
            if (full(e) != practice && (withResets || e.done)) {
                list.add(e);
            }
        }
        if (fastest) {
            // 完走が先(タイム順)、リセットはその後(長く続いた順)
            list.sort((a, b) -> a.done != b.done ? (a.done ? -1 : 1)
                    : a.done ? Integer.compare(a.total, b.total) : Integer.compare(b.total, a.total));
        } else {
            list.sort((a, b) -> Long.compare(b.run.startMs, a.run.startMs));
        }
        return list;
    }

    // ------------------------------------------------------------ 中項目の中

    private static final int LINE_H = 14;
    private static final int GAP = 6;
    private static final int ROW = 14;
    private static final int BAR = 10;
    /** バーに重ねるアイコンの大きさ */
    private static final int MARK = 8;
    private static final int DATE_W = 46;
    private static final int TIME_W = 34;
    /** 日付・タイムの字の大きさ */
    private static final float SMALL = 0.75F;

    static UiModel.Row row() {
        return UiModel.Row.panel(new UiModel.Panel() {
            @Override
            public int height(int w) {
                List<Entry> list = entries();
                int head = LINE_H * 2 + GAP;
                if (list.isEmpty()) {
                    return head + 12;
                }
                return head + Math.min(list.size(), shown) * ROW + (list.size() > shown ? ROW : 0) + 4;
            }

            @Override
            public void draw(MatrixStack m, int x, int y, int w, UiModel.Sink s) {
                drawPanel(m, x, y, w, s);
            }
        });
    }

    private static void drawPanel(MatrixStack m, int x0, int y0, int w0, UiModel.Sink s) {
        List<Entry> list = entries();
        TextRenderer tr = tr();
        int x = x0 + 4;
        int w = w0 - 8;
        int y = y0 + 2;

        // まとめ
        int done = 0;
        int pb = Integer.MAX_VALUE;
        long sum = 0;
        for (Entry e : list) {
            if (e.done) {
                done++;
                pb = Math.min(pb, e.total);
                sum += e.total;
            }
        }
        int cx = stat(m, x, y + 2, Lang.t("完走"), Lang.t("%s回", done), TEXT);
        if (withResets) {
            cx = stat(m, cx + 10, y + 2, Lang.t("リセット"), Lang.t("%s回", list.size() - done), TEXT);
        }
        if (done > 0) {
            cx = stat(m, cx + 10, y + 2, Lang.t("自己ベスト"), Run.time(pb), GOLD);
            stat(m, cx + 10, y + 2, Lang.t("平均"), Run.time((int) Math.round(sum / (double) done)), TEXT);
        }

        // 切り替え(左右の矢印)
        y += LINE_H;
        int bx = x;
        // 切り替えたら、出す数は最初の20回に戻す
        bx = cycler(m, s, bx, y, Lang.t("通し"), Lang.t("区間練習"), practice, () -> { practice = !practice; shown = PAGE; }) + 4;
        bx = cycler(m, s, bx, y, Lang.t("完走のみ"), Lang.t("リセット含む"), withResets, () -> { withResets = !withResets; shown = PAGE; }) + 4;
        cycler(m, s, bx, y, Lang.t("新しい順"), Lang.t("速い順"), fastest, () -> { fastest = !fastest; shown = PAGE; });
        y += LINE_H + GAP;

        if (list.isEmpty()) {
            tr.draw(m, Lang.t("記録はありません"), x, y + 2, DIM);
            return;
        }
        Entry sel = null;
        for (Entry e : list) {
            if (e.run.id.equals(selectedId)) {
                sel = e;
            }
        }
        if (sel == null) {
            sel = list.get(0);
            selectedId = sel.run.id;
        }
        final int fpb = pb;
        List<Entry> visible = list.subList(0, Math.min(list.size(), shown));
        // 右の欄は選んだラン(押して選ぶ。ほかの行の上を通っても切り替えない)
        s.aside(x0, y0, x0 + w0, y + visible.size() * ROW + (list.size() > shown ? ROW : 0), aside(sel, fpb));

        SimpleDateFormat df = new SimpleDateFormat("MM/dd HH:mm", Locale.ROOT);
        int barX1 = x + DATE_W;
        int barX2 = x + w - TIME_W - 4;
        int cap = scaleCap(visible);
        String tip = null;
        int tipX = 0;
        int tipY = 0;
        for (Entry e : visible) {
            boolean on = e == sel;
            boolean hover = s.hover(x0, y, x0 + w0, y + ROW);
            if (on) {
                DrawableHelper.fill(m, x0, y, x0 + w0, y + ROW, ACCENT_DARK);
                outline(m, x0, y, x0 + w0, y + ROW, ACCENT);
            } else if (hover) {
                DrawableHelper.fill(m, x0, y, x0 + w0, y + ROW, ROW_HOVER);
            }
            int by = y + (ROW - BAR) / 2;
            float ty = by + (BAR - 7 * SMALL) / 2.0F;
            text(m, df.format(new Date(e.run.startMs)), x, ty, SMALL, MUTED);

            // バー(長さはタイムに合わせる。長すぎるランは右の端の手前で縮めて、切れ目を入れる)
            List<int[]> parts = new ArrayList<>();
            List<Integer> order = new ArrayList<>();
            for (int k = 0; k < N; k++) {
                if (e.seg[k] > 0) {
                    order.add(k);
                }
            }
            final Entry fe = e;
            order.sort((a, b) -> Integer.compare(fe.at[a], fe.at[b]));
            for (int k : order) {
                parts.add(new int[]{k, e.at[k], e.at[k]});
            }
            if (e.partialK >= 0 && e.partialK < N && e.partial > 0) {
                parts.add(new int[]{e.partialK, e.total, -1});
            }
            int prevTick = 0;
            String from = Lang.t(full(e) ? "ワールド開始" : "開始") + " " + Run.time(0);
            for (int i = 0; i < parts.size(); i++) {
                int[] p = parts.get(i);
                int px = xOf(prevTick, e.total, cap, barX1, barX2) + (i == 0 ? 0 : 1);
                int end = xOf(p[1], e.total, cap, barX1, barX2);
                String to = p[2] >= 0 ? Lang.t(NAMES[p[0]]) + " " + Run.time(p[2])
                        : Lang.t(e.run.id.equals(dev.acedia.mcsrpractice.record.RunRecorder.playingId()) ? "プレイ中" : "リセット") + " " + Run.time(e.total);
                if (end > px) {
                    pattern(m, p[0], px, by, end, by + BAR);
                    DrawableHelper.fill(m, px, by, end, by + BAR, MUTE);
                    if (s.hover(px, by, end, by + BAR)) {
                        tip = from + " ～ " + to;
                        tipX = (px + end) / 2;
                        tipY = by;
                    }
                }
                from = to;
                prevTick = p[1];
            }
            if (e.total > cap) {
                // 切れ目(縮めたところ)
                int cut = barX1 + (int) Math.round((barX2 - barX1) * CUT);
                DrawableHelper.fill(m, cut, by - 1, cut + 1, by + BAR + 1, on ? ACCENT_DARK : 0xFF151A20);
                DrawableHelper.fill(m, cut + 3, by - 1, cut + 4, by + BAR + 1, on ? ACCENT_DARK : 0xFF151A20);
            }
            // 出来事のアイコン(バーに重ねる)
            List<Mark> marks = marks(e);
            if (marks != null && e.total > 0) {
                int iy = by + (BAR - MARK) / 2;
                for (Mark mk : marks) {
                    int cxm = xOf(Math.min(mk.tick, e.total), e.total, cap, barX1, barX2);
                    int mx = Math.max(barX1, Math.min(barX2 - MARK, cxm - MARK / 2));
                    mark(m, mk.kind, mx, iy);
                    if (s.hover(mx, iy, mx + MARK, iy + MARK)) {
                        tip = mk.label + " " + Run.time(mk.tick);
                        tipX = mx + MARK / 2;
                        tipY = by;
                    }
                }
            }
            String t = Run.time(e.total);
            text(m, t, x + w - tr.getWidth(t) * SMALL, ty, SMALL, e.done ? DONE_TIME : RESET_TIME);
            final String id = e.run.id;
            s.click(x0, y, x0 + w0, y + ROW, () -> selectedId = id);
            y += ROW;
        }
        if (list.size() > shown) {
            // もっと見る(20回ずつ)
            String more = Lang.t("もっと見る");
            int mw = tr.getWidth(more) + 16;
            int mx = x0 + (w0 - mw) / 2;
            int my = y + 1;
            if (s.hover(mx, my, mx + mw, my + ROW - 2)) {
                box(m, mx, my, mx + mw, my + ROW - 2, ROW_HOVER);
            }
            outline(m, mx, my, mx + mw, my + ROW - 2, OFF);
            tr.draw(m, more, mx + 8, my + (ROW - 2 - 8) / 2 + 1, MUTED);
            s.click(mx, my, mx + mw, my + ROW - 2, () -> shown += PAGE);
        }
        if (tip != null) {
            // 半透明の小さな札(バーの上に)
            int tw = tr.getWidth(tip) + 6;
            int lx = Math.max(x0, Math.min(x0 + w0 - tw, tipX - tw / 2));
            int ly = tipY - 12;
            m.push();
            m.translate(0, 0, 300);
            DrawableHelper.fill(m, lx, ly, lx + tw, ly + 11, 0xA00D1014);
            tr.draw(m, tip, lx + 3, ly + 2, 0xD0E8EAED);
            m.pop();
        }
    }

    /** 一度に出すランの数と、「もっと見る」で増やす数 */
    private static final int PAGE = 20;
    private static int shown = PAGE;
    /** 長すぎるランを縮め始める位置(バーの幅に対して) */
    private static final double CUT = 0.9D;

    /**
     * バーの右端に当たるタイム。出しているランの一番長いタイムに合わせるが、
     * 完走したランの中央値(なければ全部の中央値)の2倍で切る(1時間のランが1つあっても、ほかのバーが短くなりすぎないように)
     */
    private static int scaleCap(List<Entry> visible) {
        List<Integer> done = new ArrayList<>();
        List<Integer> all = new ArrayList<>();
        int max = 1;
        for (Entry e : visible) {
            all.add(e.total);
            if (e.done) {
                done.add(e.total);
            }
            max = Math.max(max, e.total);
        }
        List<Integer> base = done.isEmpty() ? all : done;
        if (base.isEmpty()) {
            return max;
        }
        base.sort(Integer::compare);
        int median = base.get(base.size() / 2);
        return Math.max(1, Math.min(max, median * 2));
    }

    /** バーの中の位置。cap を超えるランは CUT までを cap に合わせ、残りを右端までに縮める */
    private static int xOf(int tick, int total, int cap, int x1, int x2) {
        double wdt = x2 - x1;
        if (total <= cap) {
            return x1 + (int) Math.round(wdt * tick / (double) cap);
        }
        double knee = cap * CUT;
        if (tick <= knee) {
            return x1 + (int) Math.round(wdt * tick / (double) cap);
        }
        return x1 + (int) Math.round(wdt * CUT + wdt * (1 - CUT) * (tick - knee) / (total - knee));
    }

    // ------------------------------------------------------------ バーに重ねる出来事

    private static final int M_IRON = 0;
    private static final int M_PORTAL = 1;
    private static final int M_BARTER = 2;
    private static final int M_ROD = 3;
    private static final int M_EYE = 4;
    private static final int M_DEATH = 5;
    private static final int M_CREDITS = 6;
    private static final java.util.concurrent.ExecutorService LOADER = java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "lightseeker-practicelog");
        t.setDaemon(true);
        return t;
    });

    static final class Mark {
        final int tick;
        final int kind;
        final String label;

        Mark(int tick, int kind, String label) {
            this.tick = tick;
            this.kind = kind;
            this.label = label;
        }
    }

    /** 出来事。まだ読んでいなければ読み始めて null */
    private static List<Mark> marks(Entry e) {
        if (e.marks == null && !e.marksRequested) {
            e.marksRequested = true;
            final Entry fe = e;
            LOADER.execute(() -> fe.marks = loadMarks(fe));
        }
        return e.marks;
    }

    private static List<Mark> loadMarks(Entry e) {
        Run tmp = new Run();
        tmp.id = e.run.id;
        RunStore.loadEvents(tmp);
        int stronghold = e.at[4];
        // ゲートの行き来(死んで戻った・クイックロードで戻ったときは除く)と、エンダーアイを投げた tick
        List<int[]> crossings = new ArrayList<>();
        List<Integer> eyes = new ArrayList<>();
        int lastDeath = -100000;
        int lastLoad = -1000;
        boolean respawn = false;
        for (Run.Event ev : tmp.events) {
            int t = (int) ev.tick;
            if ("stat".equals(ev.type) && "custom:deaths".equals(ev.key)) {
                lastDeath = t;
                respawn = true;
            } else if ("quickload".equals(ev.type)) {
                lastLoad = t;
            } else if ("dimension".equals(ev.type) && respawn && t - lastDeath < 1200) {
                respawn = false; // 死んだ後の最初のディメンションの変化はリスポーン(死亡画面で待っていても1分以内)
            } else if ("dimension".equals(ev.type) && t - lastLoad > 10) {
                if ("0".equals(ev.key) && "1".equals(ev.value)) {
                    crossings.add(new int[]{t, 1});
                } else if ("1".equals(ev.key) && "0".equals(ev.value)) {
                    crossings.add(new int[]{t, 0});
                }
            } else if ("stat".equals(ev.type) && "used:ender_eye".equals(ev.key) && (stronghold < 0 || t < stronghold)) {
                eyes.add(t); // エンド要塞に着いた後はエンドポータルにはめた分
            }
        }
        List<Mark> out = new ArrayList<>();
        int enters = 0;
        int exits = 0;
        for (int i = 0; i < crossings.size(); i++) {
            int[] c = crossings.get(i);
            String label;
            if (c[1] == 1) {
                label = enters++ == 0 ? Lang.t("ネザーイン") : Lang.t("ブラインド帰還");
            } else {
                exits++;
                if (exits == 1) {
                    label = Lang.t("ブラインド");
                } else if (direct(c[0], i, crossings, eyes, stronghold)) {
                    label = Lang.t("エンド要塞");
                } else {
                    label = Lang.t("ブラインド%s回目", exits);
                }
            }
            out.add(new Mark(c[0], M_PORTAL, label));
        }
        for (int i = 0; i < eyes.size(); i++) {
            out.add(new Mark(eyes.get(i), M_EYE, Lang.t("測量(%s投目)", i + 1)));
        }
        boolean iron = false;
        boolean barter = false;
        for (Run.Event ev : tmp.events) {
            int t = (int) ev.tick;
            if (!iron && "advancement".equals(ev.type) && "minecraft:story/smelt_iron".equals(ev.key)) {
                iron = true;
                out.add(new Mark(t, M_IRON, Lang.t("鉄入手")));
            } else if (!barter && "barter".equals(ev.type)) {
                barter = true;
                out.add(new Mark(t, M_BARTER, Lang.t("交易開始")));
            } else if ("split".equals(ev.type) && "blaze_rod".equals(ev.key)) {
                out.add(new Mark(t, M_ROD, Lang.t("ブレイズロッド入手")));
            } else if ("stat".equals(ev.type) && "custom:deaths".equals(ev.key)) {
                out.add(new Mark(t, M_DEATH, Lang.t("死亡")));
            }
        }
        if (e.at[N - 1] >= 0) {
            out.add(new Mark(e.at[N - 1], M_CREDITS, Lang.t("クレジット")));
        }
        out.sort((a, b) -> Integer.compare(a.tick, b.tick));
        return out;
    }

    /** ネザーから出たゲートがエンド要塞への直通か(そのあとゲートを通らず、アイも投げずにエンド要塞に着いた) */
    private static boolean direct(int t, int i, List<int[]> crossings, List<Integer> eyes, int stronghold) {
        if (stronghold < 0 || stronghold < t) {
            return false;
        }
        if (i + 1 < crossings.size() && crossings.get(i + 1)[0] < stronghold) {
            return false;
        }
        for (int eye : eyes) {
            if (eye > t && eye < stronghold) {
                return false;
            }
        }
        return true;
    }

    private static final ItemStack[] MARK_ITEMS = {new ItemStack(Items.IRON_INGOT), null, new ItemStack(Items.GOLD_INGOT),
            new ItemStack(Items.BLAZE_ROD), new ItemStack(Items.ENDER_EYE), new ItemStack(Items.WITHER_ROSE), new ItemStack(Items.NETHER_STAR)};

    private static void mark(MatrixStack m, int kind, int x, int y) {
        if (kind == M_PORTAL) {
            pattern(m, "block/nether_portal", x, y, x + MARK, y + MARK, 0xFFFFFF);
        } else {
            item(MARK_ITEMS[kind], x, y, MARK / 16.0F);
        }
    }

    /** 「‹ 通し ›」の切り替え。押すともう一方になる。次に描ける x を返す */
    private static int cycler(MatrixStack m, UiModel.Sink s, int x, int y, String a, String b, boolean second, Runnable flip) {
        TextRenderer tr = tr();
        int tw = Math.max(tr.getWidth(a), tr.getWidth(b));
        int w = tw + 24;
        int h = 12;
        if (s.hover(x, y, x + w, y + h)) {
            box(m, x, y, x + w, y + h, ROW_HOVER);
        }
        outline(m, x, y, x + w, y + h, OFF);
        tr.draw(m, "‹", x + 4, y + 2, MUTED);
        tr.draw(m, "›", x + w - 4 - tr.getWidth("›"), y + 2, MUTED);
        String v = second ? b : a;
        tr.draw(m, v, x + (w - tr.getWidth(v)) / 2, y + 2, ACCENT_TEXT);
        s.click(x, y, x + w, y + h, flip);
        return x + w;
    }

    /** 「完走 12回」のような1かたまり(名前と値を同じ大きさで)。次に描ける x を返す */
    private static int stat(MatrixStack m, int x, int y, String label, String value, int color) {
        TextRenderer tr = tr();
        tr.draw(m, label, x, y, MUTED);
        x += tr.getWidth(label) + 4;
        tr.draw(m, value, x, y, color);
        return x + tr.getWidth(value);
    }

    // ------------------------------------------------------------ 右の欄

    private static UiModel.Aside aside(Entry e, int pb) {
        return (m, x, y, w, h, s) -> drawAside(m, e, pb, x, y, w, h, s);
    }

    private static void drawAside(MatrixStack m, Entry e, int pb, int x, int y, int w, int h, UiModel.Sink s) {
        TextRenderer tr = tr();
        Facts f = facts(e);
        int y0 = y;
        // 日付と、通し・区間練習(完走・リセット)。横に入らなければ次の行に
        String date = new SimpleDateFormat("MM/dd HH:mm", Locale.ROOT).format(new Date(e.run.startMs));
        tr.draw(m, date, x, y, ACCENT_TEXT);
        boolean playing = e.run.id.equals(dev.acedia.mcsrpractice.record.RunRecorder.playingId());
        String kind = Lang.t(full(e) ? "通し" : "区間練習") + (Lang.t("通し").equals("通し") ? "(" : " (") + Lang.t(e.done ? "完走" : playing ? "プレイ中" : "リセット") + ")";
        if (tr.getWidth(date) + 6 + tr.getWidth(kind) <= w) {
            tr.draw(m, kind, x + tr.getWidth(date) + 6, y, MUTED);
        } else {
            y += 10;
            tr.draw(m, kind, x, y, MUTED);
        }

        // 合計タイム(大きく)と、OW の構造物・廃要塞の種類のアイコン(下の辺をタイムの字の下にそろえる)
        y += 14;
        boolean isPb = e.done && e.total == pb;
        String t = Run.time(e.total);
        text(m, t, x, y, 1.5F, isPb ? GOLD : e.done ? TEXT : RESET_TIME);
        if (isPb) {
            text(m, Lang.t("自己ベスト"), x + tr.getWidth(t) * 1.5F + 4, y + 7 * 1.5F - 8 * 0.75F, 0.75F, GOLD);
        }
        int bottom = y + Math.round(7 * 1.5F);
        int ix = x + w;
        int size = 12;
        if (f.bastion != null) {
            ix -= size;
            bastionIcon(m, f.bastion, ix, bottom - size, size);
            ix -= 3;
        }
        for (int i = f.ow.size() - 1; i >= 0; i--) {
            ix -= size;
            item(owIcon(f.ow.get(i)), ix, bottom - size, size / 16.0F);
            ix -= 3;
        }

        // 区切りごと: 左 = IGT、右 = 区間タイム。字の大きさはそろえて、間の空きで幅を合わせる
        y += 20;
        int[] rows = rowOrder(e);
        int nameW = 0;
        int atW = 0;
        int segW = 0;
        for (int k = 0; k < N; k++) {
            nameW = Math.max(nameW, tr.getWidth(tableName(k)));
            atW = Math.max(atW, tr.getWidth(e.at[k] < 0 ? "-" : Run.time(e.at[k])));
            segW = Math.max(segW, tr.getWidth(e.seg[k] < 0 ? "-" : Run.time(e.seg[k])));
        }
        int gap = Math.max(2, Math.min(8, (w - 10 - nameW - atW - segW) / 2));
        // 名前は、その行の IGT の手前まで使える(IGT が短い行は広い)。それでも入らない名前があれば、時間の間を最小にして名前に回す
        for (int k : rows) {
            String a = e.at[k] < 0 ? "-" : Run.time(e.at[k]);
            if (tr.getWidth(tableName(k)) > w - 10 - segW - gap - tr.getWidth(a) - 3) {
                gap = 2;
            }
        }
        for (int k : rows) {
            item(icon(k), x, y, 8 / 16.0F);
            String a = e.at[k] < 0 ? "-" : Run.time(e.at[k]);
            String g = e.seg[k] < 0 ? "-" : Run.time(e.seg[k]);
            fit(m, tableName(k), x + 10, y, w - 10 - segW - gap - tr.getWidth(a) - 3, TEXT); // 入らないときだけ字の間を詰める
            tr.draw(m, a, x + w - segW - gap - tr.getWidth(a), y, e.at[k] < 0 ? DIM : TEXT);
            tr.draw(m, g, x + w - tr.getWidth(g), y, e.seg[k] < 0 ? DIM : MUTED);
            y += 11;
        }

        // 数えた値
        y += 2;
        DrawableHelper.fill(m, x, y, x + w, y + 1, LINE);
        y += 5;
        String blocks = "%sブロック";
        String[] dist = {"廃要塞の距離", f.toBastion < 0 ? "-" : Lang.t(blocks, f.toBastion)};
        String[] distF = {"ネザー要塞の距離", f.toFortress < 0 ? "-" : Lang.t(blocks, f.toFortress)};
        boolean fortressFirst = fortressFirst(e);
        String[][] facts = {
                {"交易回数", Lang.t("%s回", f.barters)},
                {"倒したブレイズ", Lang.t("%s体", f.blazes)},
                fortressFirst ? distF : dist,
                fortressFirst ? dist : distF,
                {"エンド要塞の距離", f.toStronghold < 0 ? "-" : Lang.t(blocks, f.toStronghold)},
                {"死亡回数", f.deaths < 0 ? "-" : Lang.t("%s回", f.deaths)},
                {"クイックロード", Lang.t("%s回", f.quickloads)}};
        for (String[] fa : facts) {
            y += fact(m, x, y, w, Lang.t(fa[0]), fa[1]);
        }

        // シードと「もう一度プレイする」・区間の練習(下にそろえる)。シードの名前はアイコン(1行に収める)
        JsonObject record = seeds(e);
        List<Object[]> lines = new ArrayList<>();
        SeedValues sv = null;
        if (record != null) {
            try {
                sv = SeedValues.read(record.getAsJsonObject("seeds"));
            } catch (RuntimeException ignored) {
                record = null;
            }
        }
        if (sv != null && !(sv.overworld == sv.nether && sv.nether == sv.end)) {
            lines.add(new Object[]{Items.GRASS_BLOCK, String.valueOf(sv.overworld)});
            lines.add(new Object[]{Items.NETHERRACK, String.valueOf(sv.nether)});
            lines.add(new Object[]{Items.END_STONE, String.valueOf(sv.end)});
        } else {
            lines.add(new Object[]{Items.WHEAT_SEEDS, String.valueOf(sv != null ? sv.overworld : e.run.seed)});
        }
        int lineH = 10;
        int bh = 15;
        String replay = Lang.t("もう一度プレイする");
        int rw = tr.getWidth(replay) + 12;
        List<String> secs = sections(e);
        String secText = null;
        int pick = 0;
        int cw = 0;
        if (!secs.isEmpty()) {
            pick = Math.floorMod(sectionPick.getOrDefault(e.run.id, secs.size() - 1), secs.size());
            int widest = 0;
            for (String k : secs) {
                widest = Math.max(widest, tr.getWidth(Lang.t("%sから練習", Lang.t(NAMES[RunSections.KEYS.indexOf(k)]))));
            }
            secText = Lang.t("%sから練習", Lang.t(NAMES[RunSections.KEYS.indexOf(secs.get(pick))]));
            cw = widest + 24;
            rw = Math.max(rw, cw);
            cw = rw;
        }
        boolean side = secText != null && rw * 2 + 4 <= w;
        int buttonsH = secText == null || side ? bh : bh * 2 + 4;
        int blockH = lines.size() * lineH + 4 + buttonsH;
        int by = Math.max(y + 6, y0 + h - blockH);
        for (Object[] l : lines) {
            item(new ItemStack((net.minecraft.item.Item) l[0]), x, by, 8 / 16.0F);
            tr.draw(m, (String) l[1], x + 11, by, MUTED);
            by += lineH;
        }
        by += 4;
        final JsonObject rec = record;
        final long seed = e.run.seed;
        int rowW = side ? rw * 2 + 4 : rw;
        int rx = x + (w - rowW) / 2;
        button(m, s, rx, by, rw, bh, replay, () -> SeedPlay.replay(MinecraftClient.getInstance(), seed, rec));
        if (secText != null) {
            int sx = side ? rx + rw + 4 : rx;
            int sy = side ? by : by + bh + 4;
            final String id = e.run.id;
            final int fp = pick;
            final int n = secs.size();
            final String key = secs.get(pick);
            final String name = Lang.t(NAMES[RunSections.KEYS.indexOf(key)]);
            if (s.hover(sx, sy, sx + cw, sy + bh)) {
                box(m, sx, sy, sx + cw, sy + bh, ACCENT_DARK);
            }
            outline(m, sx, sy, sx + cw, sy + bh, ACCENT);
            final int az = 20; // 左右の矢印の押せる幅(12 → 20。ボタンの幅は変えないので、長い名前の端と重なる)
            boolean hl = s.hover(sx, sy, sx + az, sy + bh);
            boolean hr = s.hover(sx + cw - az, sy, sx + cw, sy + bh);
            if (hl) {
                box(m, sx + 1, sy + 1, sx + az, sy + bh - 1, 0x26FFFFFF);
            }
            if (hr) {
                box(m, sx + cw - az, sy + 1, sx + cw - 1, sy + bh - 1, 0x26FFFFFF);
            }
            tr.draw(m, "‹", sx + 4, sy + 4, hl ? TEXT : MUTED);
            tr.draw(m, "›", sx + cw - 4 - tr.getWidth("›"), sy + 4, hr ? TEXT : MUTED);
            tr.draw(m, secText, sx + (cw - tr.getWidth(secText)) / 2, sy + 4, ACCENT_TEXT);
            s.click(sx + az, sy, sx + cw - az, sy + bh,
                    () -> SeedPlay.practiceSection(MinecraftClient.getInstance(), seed, rec, id, key, name));
            s.click(sx, sy, sx + az, sy + bh, () -> sectionPick.put(id, Math.floorMod(fp - 1, n)));
            s.click(sx + cw - az, sy, sx + cw, sy + bh, () -> sectionPick.put(id, Math.floorMod(fp + 1, n)));
        }
    }

    /** ネザー要塞に廃要塞より先に着いたか */
    private static boolean fortressFirst(Entry e) {
        return e.at[2] >= 0 && (e.at[1] < 0 || e.at[2] < e.at[1]);
    }

    /** 右の欄の区切りの並び(ネザー要塞に先に着いていれば、ネザー要塞を廃要塞の上に) */
    private static int[] rowOrder(Entry e) {
        int[] o = new int[N];
        for (int k = 0; k < N; k++) {
            o[k] = k;
        }
        if (fortressFirst(e)) {
            o[1] = 2;
            o[2] = 1;
        }
        return o;
    }

    private static void button(MatrixStack m, UiModel.Sink s, int x, int y, int w, int h, String label, Runnable r) {
        if (s.hover(x, y, x + w, y + h)) {
            box(m, x, y, x + w, y + h, ACCENT_DARK);
        }
        outline(m, x, y, x + w, y + h, ACCENT);
        tr().draw(m, label, x + (w - tr().getWidth(label)) / 2, y + 4, ACCENT_TEXT);
        s.click(x, y, x + w, y + h, r);
    }

    /** 練習できる区切り(ファイルは書き足されるので 2 秒ごとに見直す) */
    private static List<String> sections(Entry e) {
        long now = System.currentTimeMillis();
        if (e.sections == null || now - e.sectionsAt > 2000L) {
            e.sectionsAt = now;
            e.sections = RunSections.available(e.run.id);
        }
        return e.sections;
    }

    /** 名前と値を1行に(入らなければ名前の字間を 1 ピクセルずつ詰める。字の大きさは変えない)。使った高さを返す */
    private static int fact(MatrixStack m, int x, int y, int w, String label, String value) {
        TextRenderer tr = tr();
        int vw = tr.getWidth(value);
        fit(m, label, x, y, w - 6 - vw, MUTED);
        tr.draw(m, value, x + w - vw, y, TEXT);
        return 10;
    }

    /** max に収まらなければ字の間を 1 詰めて書く(字の大きさは変えない) */
    private static void fit(MatrixStack m, String text, int x, int y, int max, int color) {
        TextRenderer tr = tr();
        if (tr.getWidth(text) <= max) {
            tr.draw(m, text, x, y, color);
            return;
        }
        int cx = x;
        for (int i = 0; i < text.length(); ) {
            int cp = text.codePointAt(i);
            String ch = new String(Character.toChars(cp));
            tr.draw(m, ch, cx, y, color);
            cx += tr.getWidth(ch) - 1;
            i += Character.charCount(cp);
        }
    }

    private static Facts facts(Entry e) {
        if (e.facts != null) {
            return e.facts;
        }
        Facts f = new Facts();
        RunStore.loadEvents(e.run);
        int nether = e.at[0] < 0 ? Integer.MAX_VALUE : e.at[0];
        Map<String, Integer> traded = new HashMap<>();
        boolean uuids = false;
        for (Run.Event ev : e.run.events) {
            switch (ev.type) {
                case "stat":
                    if (ev.key.startsWith("mined:")) {
                        f.mined += (int) ev.num();
                    } else if ("killed:blaze".equals(ev.key)) {
                        f.blazes += (int) ev.num();
                    } else if ("used:ender_pearl".equals(ev.key)) {
                        f.pearls += (int) ev.num();
                    } else if ("custom:deaths".equals(ev.key)) {
                        f.deaths += (int) ev.num();
                    }
                    break;
                case "damage":
                    f.damage += ev.num();
                    break;
                case "barter":
                    f.barters++;
                    if (!ev.value.isEmpty()) {
                        uuids = true;
                        traded.merge(ev.value, 1, Integer::sum);
                    }
                    break;
                case "quickload":
                    f.quickloads++;
                    break;
                case "loot":
                    if (ev.tick < nether) {
                        addOw(f, owKind(ev.key));
                    }
                    break;
                case "structure":
                    if ("village".equals(ev.key)) {
                        addOw(f, "village");
                    } else if (ev.key.startsWith("bastion:") && f.bastion == null) {
                        f.bastion = ev.key.substring(8);
                    }
                    break;
                default:
                    break;
            }
        }
        if (uuids || f.barters == 0) {
            for (int n : traded.values()) {
                if (n >= 2) {
                    f.piglins++;
                }
            }
        } else {
            f.piglins = -1;
        }
        // 直前の区切りから、廃要塞・ネザー要塞・エンド要塞に着いた所までの直線距離(上下は除く)
        RunStore.loadTrack(e.run);
        f.toBastion = distance(e, 1);
        f.toFortress = distance(e, 2);
        f.toStronghold = distance(e, 4);
        e.run.events = new ArrayList<>(); // 数えたら持たない
        e.run.track = new ArrayList<>();
        e.facts = f;
        return f;
    }

    private static int distance(Entry e, int k) {
        if (e.at[k] < 0) {
            return -1;
        }
        int prev = -1;
        for (int j = 0; j < N; j++) {
            if (j != k && e.at[j] >= 0 && e.at[j] < e.at[k] && (prev < 0 || e.at[j] > e.at[prev])) {
                prev = j;
            }
        }
        if (prev < 0) {
            return -1;
        }
        Run.Sample b = sampleAt(e.run.track, e.at[k]);
        Run.Sample a = b == null ? null : settledAt(e.run.track, e.at[prev], b.dim);
        if (a == null || a.dim != b.dim) {
            return -1;
        }
        double dx = b.x - a.x;
        double dz = b.z - a.z;
        return (int) Math.round(Math.sqrt(dx * dx + dz * dz));
    }

    /**
     * その tick の後で、dim に入ってから 5 tick 落ち着いた位置。
     * ディメンションが変わった直後のクライアントの位置は (8.5, 8.5) のままのことがある(ブラインドからの距離が数千になっていた)
     */
    private static Run.Sample settledAt(List<Run.Sample> track, int tick, int dim) {
        int since = -1;
        for (Run.Sample s : track) {
            if (s.tick < tick) {
                continue;
            }
            if (s.dim != dim) {
                since = -1;
                continue;
            }
            if (since < 0) {
                since = s.tick;
            }
            if (s.tick - since >= 5) {
                return s;
            }
        }
        return null;
    }

    /** その tick の後で最初の位置 */
    private static Run.Sample sampleAt(List<Run.Sample> track, int tick) {
        for (Run.Sample s : track) {
            if (s.tick >= tick) {
                return s;
            }
        }
        return null;
    }

    private static void addOw(Facts f, String kind) {
        if (kind != null && !f.ow.contains(kind) && f.ow.size() < 2) {
            f.ow.add(kind);
        }
    }

    private static String owKind(String loot) {
        if (loot.contains("shipwreck")) {
            return "shipwreck";
        }
        if (loot.contains("buried_treasure")) {
            return "buried_treasure";
        }
        if (loot.contains("village")) {
            return "village";
        }
        if (loot.contains("desert_pyramid")) {
            return "desert_pyramid";
        }
        if (loot.contains("ruined_portal")) {
            return "ruined_portal";
        }
        return null;
    }

    private static ItemStack owIcon(String kind) {
        switch (kind) {
            case "village":
                return new ItemStack(Items.BELL);
            case "buried_treasure":
                return new ItemStack(Items.HEART_OF_THE_SEA);
            case "shipwreck":
                return new ItemStack(Items.OAK_LOG);
            case "desert_pyramid":
                return new ItemStack(Items.CHISELED_SANDSTONE);
            default:
                return new ItemStack(Items.CRYING_OBSIDIAN);
        }
    }

    private static void bastionIcon(MatrixStack m, String kind, int x, int y, int size) {
        switch (kind) {
            case "stable":
                MobModels.hoglinIcon(m, x, y, size);
                break;
            case "treasure":
                MobModels.magmaCubeIcon(m, x, y, size);
                break;
            case "bridge":
                item(new ItemStack(Items.LODESTONE), x, y, size / 16.0F);
                break;
            default:
                item(new ItemStack(Items.NETHER_WART), x, y, size / 16.0F);
                break;
        }
    }

    private static JsonObject seeds(Entry e) {
        if (!e.seedsRead) {
            e.seedsRead = true;
            Path p = RunStore.dir(e.run.id).resolve(RunStore.SEEDS_FILE);
            if (Files.exists(p)) {
                try {
                    e.seeds = SeedFiles.read(p);
                } catch (Exception ignored) {
                    e.seeds = null;
                }
            }
        }
        return e.seeds;
    }

    // ------------------------------------------------------------ 描く部品

    private static ItemStack icon(int k) {
        return new ItemStack(ICONS[k]);
    }

    /** バーの1区間を、ブロックのテクスチャを並べて描く(1ピクセル = テクスチャの1ピクセル) */
    private static void pattern(MatrixStack m, int k, int x1, int y1, int x2, int y2) {
        pattern(m, PATTERNS[k], x1, y1, x2, y2, PATTERNS[k].startsWith("block/grass") ? GRASS : 0xFFFFFF);
    }

    private static void pattern(MatrixStack m, String tex, int x1, int y1, int x2, int y2, int tint) {
        MinecraftClient mc = MinecraftClient.getInstance();
        net.minecraft.client.texture.Sprite sp = mc.getSpriteAtlas(net.minecraft.client.texture.SpriteAtlasTexture.BLOCK_ATLAS_TEX)
                .apply(new net.minecraft.util.Identifier(tex));
        int r = tint >> 16 & 0xFF;
        int g = tint >> 8 & 0xFF;
        int b = tint & 0xFF;
        mc.getTextureManager().bindTexture(net.minecraft.client.texture.SpriteAtlasTexture.BLOCK_ATLAS_TEX);
        RenderSystem.enableTexture();
        net.minecraft.util.math.Matrix4f mat = m.peek().getModel();
        net.minecraft.client.render.BufferBuilder bb = net.minecraft.client.render.Tessellator.getInstance().getBuffer();
        bb.begin(org.lwjgl.opengl.GL11.GL_QUADS, net.minecraft.client.render.VertexFormats.POSITION_COLOR_TEXTURE);
        float u0 = sp.getMinU();
        float du = sp.getMaxU() - u0;
        float v0 = sp.getMinV();
        float v1 = v0 + (sp.getMaxV() - v0) * Math.min(1.0F, (y2 - y1) / 16.0F);
        for (int tx = x1; tx < x2; tx += 16) {
            int ex = Math.min(x2, tx + 16);
            float u1 = u0 + du * ((ex - tx) / 16.0F);
            bb.vertex(mat, tx, y2, 0).color(r, g, b, 255).texture(u0, v1).next();
            bb.vertex(mat, ex, y2, 0).color(r, g, b, 255).texture(u1, v1).next();
            bb.vertex(mat, ex, y1, 0).color(r, g, b, 255).texture(u1, v0).next();
            bb.vertex(mat, tx, y1, 0).color(r, g, b, 255).texture(u0, v0).next();
        }
        bb.end();
        net.minecraft.client.render.BufferRenderer.draw(bb);
    }

    private static TextRenderer tr() {
        return MinecraftClient.getInstance().textRenderer;
    }

    private static void text(MatrixStack m, String s, float x, float y, float scale, int c) {
        m.push();
        m.translate(x, y, 0);
        m.scale(scale, scale, 1.0F);
        tr().draw(m, s, 0, 0, c);
        m.pop();
    }

    private static void item(ItemStack stack, int x, int y, float scale) {
        RenderSystem.pushMatrix();
        RenderSystem.translatef(x, y, 0.0F);
        RenderSystem.scalef(scale, scale, 1.0F);
        try {
            MinecraftClient.getInstance().getItemRenderer().renderGuiItemIcon(stack, 0, 0);
        } catch (RuntimeException ignored) {
            // アイコンが描けなくても画面は出す
        }
        RenderSystem.popMatrix();
    }
}
