package dev.acedia.mcsrpractice.prenav;

import dev.acedia.mcsrpractice.Lang;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.acedia.mcsrpractice.config.PracticeConfig;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.Util;

import javax.imageio.ImageIO;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 設定画面(Spawner ESP の「prenav基準値の自動測定」)が使う、測定の結果と画面の状態。
 *
 * <pre>
 * 結果: 最後に終わった測定の results.json(PrenavCalibration が終わったときに set、なければ最初に読むときに探す)
 * 画像: results.png を Java2D(AWT)で描いて、結果のフォルダに保存する。4つのモードを 2×2 に並べた一覧。
 *   OpenGL は使わないので、ゲームの描画にも円グラフにも影響しない。保存は別スレッド。
 * </pre>
 */
public final class PrenavResults {
    private PrenavResults() {
    }

    /** 次に測る内容(CalibrationCase.SUITE_SF / SUITE_ALL) */
    public static int suite;
    /** デバッグ用: 見えない豚の数を変えて全部測る */
    public static boolean pigSweep;
    /** 結果を表示するモード(0 = そのまま, 1 = 照準あり, 2 = F3+B, 3 = 照準＋F3+B) */
    public static int mode;
    /** 画像の保存の状態(行に出す。null = まだ押していない) */
    public static volatile String imageStatus;
    /** 1件も測れずに止まった理由(測定を始められなかったときも)。null = なし */
    public static String failure;

    private static JsonObject latest;
    private static boolean searched;

    public static void set(JsonObject report) {
        latest = report;
        searched = true;
        imageStatus = null;
        // 終わったら自動で画像も作っておく
        if (report != null && report.has("summary")) {
            saveImage(false);
        }
    }

    /** 測定が終わった。1件も測れていなければ前の結果を残し、エラーの理由だけを出す */
    static void finished(JsonObject report) {
        if (measuredCases(report) > 0) {
            set(report);
            return;
        }
        failure = report == null || "cancelled".equals(str(report, "status")) ? null : Lang.t("止まった理由: %s", error(report));
    }

    /** 測れた件数 */
    static int measuredCases(JsonObject report) {
        return report != null && report.has("cases") ? report.getAsJsonArray("cases").size() : 0;
    }

    /** 最後の結果(完了・中止・エラーのどれでも。中止やエラーは測れた分だけ) */
    public static JsonObject latest() {
        if (!searched) {
            searched = true;
            latest = CalibrationReport.latest();
        }
        return latest;
    }

    public static void start(int kind, boolean sweep) {
        failure = null;
        PrenavCalibration.INSTANCE.start(MinecraftClient.getInstance(), kind, sweep);
    }

    /**
     * 測る値がまだ決まっていなければ初期値を入れる: 描画距離 8・エンティティ表示距離 50%(preemptive navigation の定番)、
     * 視野角と最大フレームレートは今のビデオ設定の値
     */
    public static void ensureMeasureSettings() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (PracticeConfig.prenavRd <= 0) {
            PracticeConfig.prenavRd = 8;
        }
        if (PracticeConfig.prenavEd <= 0) {
            PracticeConfig.prenavEd = 50;
        }
        if (PracticeConfig.prenavFov <= 0) {
            PracticeConfig.prenavFov = (int) Math.round(mc.options.fov);
        }
        if (PracticeConfig.prenavFps <= 0) {
            PracticeConfig.prenavFps = mc.options.maxFps;
        }
    }

    public static boolean canStart() {
        MinecraftClient mc = MinecraftClient.getInstance();
        return mc.world == null && mc.getServer() == null && !PrenavCalibration.isActive();
    }

    // ------------------------------------------------------------ 表示用

    /** 1つの配置の1つのモード: blockentities(b)と unspecified(u)の {平均, 最小, 最大} */
    public static final class Line {
        public final String id;
        public final String label;
        public final String group;
        public final String item;
        public final double[] b;
        public final double[] u;
        /** 測れた回数。1 なら最小と最大は出さない */
        public final int rounds;

        Line(String id, String label, String group, String item, double[] b, double[] u, int rounds) {
            this.id = id;
            this.label = label;
            this.group = group;
            this.item = item;
            this.b = b;
            this.u = u;
            this.rounds = rounds;
        }
    }

    /** 指定したモードの行を、CalibrationCase.suite の順で返す。名前は今の名前に揃える(古い結果も同じ名前で出る) */
    public static List<Line> lines(JsonObject report, int mode) {
        Map<String, CalibrationCase> cases = new LinkedHashMap<>();
        for (CalibrationCase c : CalibrationCase.all()) {
            cases.putIfAbsent(c.id, c);
        }
        Map<String, JsonObject> byId = new HashMap<>();
        if (report != null && report.has("summary")) {
            for (JsonElement e : report.getAsJsonArray("summary")) {
                JsonObject r = e.getAsJsonObject();
                if (r.get("mode").getAsInt() == mode) {
                    byId.put(r.get("id").getAsString(), r);
                }
            }
        }
        List<Line> out = new ArrayList<>();
        Set<String> done = new HashSet<>();
        for (CalibrationCase c : cases.values()) {
            JsonObject r = byId.get(c.id);
            if (r != null) {
                out.add(new Line(c.id, c.label, c.group, c.item, triple(r, "B"), triple(r, "U"), rounds(r)));
                done.add(c.id);
            }
        }
        for (Map.Entry<String, JsonObject> e : byId.entrySet()) {
            if (!done.contains(e.getKey())) {
                String label = e.getValue().get("label").getAsString();
                out.add(new Line(e.getKey(), label, "そのほか", label, triple(e.getValue(), "B"), triple(e.getValue(), "U"), rounds(e.getValue())));
            }
        }
        return out;
    }

    /** 見出しの絵。豚の数を変えたときの見出し(もとの配置の名前)は、もとの配置の絵 */
    private static java.awt.image.BufferedImage groupIcon(Map<String, java.awt.image.BufferedImage> icons, String group) {
        java.awt.image.BufferedImage i = icons.get("group:" + group);
        if (i == null) {
            String base = CalibrationCase.baseIdOfGroup(group);
            if (base != null) {
                i = icons.get(base);
            }
        }
        return i;
    }

    private static double[] triple(JsonObject r, String key) {
        JsonObject v = r.getAsJsonObject(key);
        return new double[]{v.get("mean").getAsDouble(), v.get("min").getAsDouble(), v.get("max").getAsDouble()};
    }

    private static int rounds(JsonObject r) {
        return r.getAsJsonObject("B").get("repetitions").getAsInt();
    }

    /** 測れた周数(項目の中で一番多い回数) */
    static int rounds(List<Line> lines) {
        int n = 0;
        for (Line line : lines) {
            n = Math.max(n, line.rounds);
        }
        return n;
    }

    static List<Line> allLines(JsonObject report) {
        List<Line> out = new ArrayList<>();
        for (int m = 0; m < 4; m++) {
            out.addAll(lines(report, m));
        }
        return out;
    }

    /** 画像とブラウザに出す「11/29 13:22 に測定 ・ 3周」。最後まで測れなかったときは、周数の代わりにそのことを書く */
    static String measured(JsonObject r) {
        String inc = incomplete(r);
        return measuredAt(r) + SEPARATOR + (inc == null ? roundsText(rounds(allLines(r))) : inc);
    }

    /** 「3周」 */
    public static String roundsText(int n) {
        return n == 1 && !Lang.japanese() ? "1 round" : Lang.t("%s周", n);
    }

    /** 「10.0〜12.0」。英語では「10.0–12.0」 */
    static String range(double min, double max) {
        return Lang.f1(min) + (Lang.japanese() ? "〜" : "–") + Lang.f1(max);
    }

    static final String SEPARATOR = "  ・  ";

    /** いつ測ったか(「10/10 9:32 に測定」)。結果の一番下に小さく出す */
    public static String measuredAt(JsonObject r) {
        return Lang.t("%s に測定", date(str(r, "created_at")));
    }

    /** 最後まで測れなかったときの一言(最後まで測れたら null) */
    public static String incomplete(JsonObject r) {
        String status = str(r, "status");
        if ("completed".equals(status)) {
            return null;
        }
        int done = r.has("cases") ? r.getAsJsonArray("cases").size() : 0;
        int expected = Math.max(0, r.has("expected_cases") ? r.get("expected_cases").getAsInt() : done);
        return Lang.t("cancelled".equals(status) ? "途中で止めたため、測定済みの%s件を表示しています。" : "途中で止まったため、測定済みの%s件を表示しています。", CalibrationProgress.completed(done,expected));
    }

    /** エラーの文から「java.lang.IllegalStateException: 」などを外す */
    public static String error(JsonObject r) {
        String e = str(r, "error");
        int i = e.indexOf("Exception: ");
        return i >= 0 ? e.substring(i + "Exception: ".length()) : e;
    }

    /** 20261010-081500-abcd1234 → 10/10 08:15 */
    static String date(String token) {
        if (token.length() < 13) {
            return token;
        }
        return Integer.parseInt(token.substring(4, 6)) + "/" + Integer.parseInt(token.substring(6, 8))
                + " " + token.substring(9, 11) + ":" + token.substring(11, 13);
    }

    static String str(JsonObject o, String key) {
        return o != null && o.has(key) && !o.get(key).isJsonNull() ? o.get(key).getAsString() : "";
    }

    // ------------------------------------------------------------ フォルダ・ブラウザ

    public static void openFolder() {
        try {
            Path dir = folderOf(latest());
            Files.createDirectories(dir);
            Util.getOperatingSystem().open(dir.toFile());
        } catch (Exception e) {
            imageStatus = Lang.t("フォルダを開けなかった");
        }
    }

    public static void openReport() {
        JsonObject r = latest();
        if (r != null) {
            Path dir = folderOf(r);
            try {
                CalibrationReport.writeHtml(dir, r); // 前の版で測った結果も、今の並びと文章で出す
            } catch (Exception e) {
                dev.acedia.mcsrpractice.McsrPracticeClient.LOGGER.warn("Prenav report", e);
            }
            Util.getOperatingSystem().open(dir.resolve("report.html").toFile());
        }
    }

    private static Path folderOf(JsonObject r) {
        String d = str(r, "result_directory");
        return d.isEmpty() ? CalibrationReport.root() : Paths.get(d);
    }

    // ------------------------------------------------------------ 画像

    /** results.png を作る。open = 作ったあと開く */
    public static void saveImage(boolean open) {
        final JsonObject r = latest();
        if (r == null) {
            return;
        }
        imageStatus = Lang.t("画像を作っています…");
        // アイコンの絵はゲームのリソースから読むので、ここ(描画スレッド)で読んでおく
        final Map<String, BufferedImage> icons = PrenavIcons.load();
        Thread t = new Thread(() -> {
            try {
                File f = folderOf(r).resolve("results.png").toFile();
                ImageIO.write(draw(r, icons), "png", f);
                imageStatus = Lang.t("保存しました(results.png)");
                if (open) {
                    Util.getOperatingSystem().open(f);
                }
            } catch (Throwable e) {
                imageStatus = Lang.t("画像を保存できなかった: %s", e.getMessage());
                dev.acedia.mcsrpractice.McsrPracticeClient.LOGGER.warn("Prenav image", e);
            }
        }, "Prenav image");
        t.setDaemon(true);
        t.start();
    }

    // 色(設定画面と同じ)
    private static final Color BG = new Color(0x111418);
    private static final Color PANEL = new Color(0x171B21);
    private static final Color LINE = new Color(0x2A3038);
    private static final Color TEXT = new Color(0xE8EAED);
    private static final Color MUTED = new Color(0x9AA3AE);
    private static final Color DIM = new Color(0x6B7480);
    private static final Color TRACK = new Color(0x1F252D);
    private static final Color B_COLOR = new Color(0x3FC8D8);
    private static final Color U_COLOR = new Color(0xE8B33A);

    /** 4つの画面の状態を 2×2 に並べた画像 */
    static BufferedImage draw(JsonObject r) {
        return draw(r, new HashMap<>());
    }

    static BufferedImage draw(JsonObject r, Map<String, BufferedImage> icons) {
        final int pad = 40;
        final int colW = 900;
        final int gap = 32;
        final int rowH = 34;
        final int groupH = 40;
        int bodyMax = 0;
        for (int m = 0; m < 4; m++) {
            int hgt = 0;
            String last = null;
            for (Line line : lines(r, m)) {
                if (!line.group.equals(last)) {
                    hgt += groupH;
                    last = line.group;
                }
                hgt += rowH;
            }
            bodyMax = Math.max(bodyMax, hgt);
        }
        int panelH = 100 + bodyMax + 16;
        int headH = 150;
        int w = pad * 2 + colW * 2 + gap;
        int h = headH + panelH * 2 + gap + pad;
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        String family = family();
        Font big = new Font(family, Font.BOLD, 34);
        Font mid = new Font(family, Font.BOLD, 24);
        Font small = new Font(family, Font.PLAIN, 20);

        g.setColor(BG);
        g.fillRect(0, 0, w, h);

        // 見出し: 題 → 測った PC と設定 → いつ(薄く)。説明の文は入れない(凡例と見出しで読めるようにする)
        g.setFont(big);
        g.setColor(TEXT);
        g.drawString(Lang.t("prenav基準値"), pad, pad + 30);
        g.setFont(small);
        g.setColor(MUTED);
        g.drawString(environment(r), pad, pad + 66);
        g.setColor(DIM);
        g.drawString(measured(r), pad, pad + 94);

        // 凡例(右上)
        int lx = w - pad - 470;
        legend(g, lx, pad + 24, B_COLOR, "blockentities");
        legend(g, lx + 230, pad + 24, U_COLOR, "unspecified");
        g.setColor(DIM);
        g.drawString(Lang.t(rounds(allLines(r)) > 1 ? "棒は平均(%)、濃い部分は最小〜最大です。" : "棒は割合(%)です。"), lx, pad + 66);

        for (int m = 0; m < 4; m++) {
            int px = pad + (m % 2) * (colW + gap);
            int py = headH + (m / 2) * (panelH + gap);
            g.setColor(PANEL);
            g.fillRoundRect(px, py, colW, panelH, 12, 12);
            g.setColor(LINE);
            g.setStroke(new BasicStroke(2));
            g.drawRoundRect(px, py, colW, panelH, 12, 12);

            modeGlyph(g, m, px + 20, py + 16, 28);
            g.setFont(mid);
            g.setColor(TEXT);
            g.drawString(Lang.t("画面の状態: %s", Lang.t(CalibrationCase.modeLabel(m))), px + 58, py + 40);
            g.setFont(small);
            g.setColor(DIM);
            int labelW = 270;
            int col = (colW - 40 - labelW) / 2;
            g.drawString("blockentities", px + 20 + labelW, py + 80);
            g.drawString("unspecified", px + 20 + labelW + col, py + 80);

            int y = py + 94;
            String last = null;
            for (Line line : lines(r, m)) {
                if (!line.group.equals(last)) {
                    last = line.group;
                    icon(g, groupIcon(icons, line.group), null, px + 20, y + 8, 24);
                    g.setFont(small);
                    g.setColor(B_COLOR);
                    g.drawString(Lang.t(line.group), px + 52, y + 28);
                    y += groupH;
                }
                g.setFont(small);
                g.setColor(TEXT);
                icon(g, icons.get(CalibrationCase.baseId(line.id)), line.id, px + 36, y + 3, 24);
                g.drawString(fit(g, Lang.t(line.item), labelW - 52), px + 66, y + 24);
                bar(g, px + 20 + labelW, y + 8, col - 16, line.b, line.rounds, B_COLOR);
                bar(g, px + 20 + labelW + col, y + 8, col - 16, line.u, line.rounds, U_COLOR);
                y += rowH;
            }
        }

        g.dispose();
        return img;
    }

    /** アイコン1つ(ゲームの絵を拡大。チェストは絵が1枚ではないので形で描く) */
    private static void icon(Graphics2D g, BufferedImage img, String id, int x, int y, int size) {
        if (img != null) {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            // 縦横の比を保って、size×size の枠の真ん中に描く(横から見たシルバーフィッシュは横長)
            int w = size;
            int h = size;
            if (img.getWidth() > img.getHeight()) {
                h = Math.max(1, size * img.getHeight() / img.getWidth());
            } else if (img.getHeight() > img.getWidth()) {
                w = Math.max(1, size * img.getWidth() / img.getHeight());
            }
            g.drawImage(img, x + (size - w) / 2, y + (size - h) / 2, w, h, null);
            return;
        }
        if (id != null && PrenavIcons.imageKey(id) == null) {
            // チェスト: 茶色の箱・ふたの線・留め金
            int m = size / 8;
            g.setColor(new Color(0x5A3A1C));
            g.fillRect(x + m, y + m * 2, size - m * 2, size - m * 3);
            g.setColor(new Color(0xA8743A));
            g.fillRect(x + m + 2, y + m * 2 + 2, size - m * 2 - 4, size - m * 3 - 4);
            g.setColor(new Color(0x5A3A1C));
            g.fillRect(x + m, y + m * 2 + (size - m * 3) / 3, size - m * 2, 2);
            g.setColor(new Color(0xD8D8D8));
            g.fillRect(x + size / 2 - 2, y + m * 2 + (size - m * 3) / 3 - 2, 4, 6);
        }
    }

    /** 画面の状態の印: 何もしない = 空の枠 / 照準 = 十字 / F3+B = 白い四角の線 / 両方 */
    private static void modeGlyph(Graphics2D g, int mode, int x, int y, int s) {
        g.setStroke(new BasicStroke(2));
        g.setColor(LINE);
        g.drawRoundRect(x, y, s, s, 6, 6);
        int c = s / 2;
        if ((mode & 2) != 0) {
            g.setColor(Color.WHITE);
            g.drawRect(x + 6, y + 6, s - 12, s - 12);
        }
        if ((mode & 1) != 0) {
            g.setColor(new Color(0xE8EAED));
            g.fillRect(x + c - 1, y + c - 7, 2, 14);
            g.fillRect(x + c - 7, y + c - 1, 14, 2);
        }
        if (mode == 0) {
            g.setColor(DIM);
            g.fillOval(x + c - 2, y + c - 2, 4, 4);
        }
    }

    /** 棒(0〜100%)と、右に「平均  最小〜最大」。1回だけなら平均の数字だけ */
    private static void bar(Graphics2D g, int x, int y, int w, double[] v, int rounds, Color c) {
        FontMetrics fm = g.getFontMetrics();
        int numW = fm.stringWidth("00.0") + 10 + fm.stringWidth("00.0〜00.0") + 8;
        int bw = Math.max(60, w - numW);
        g.setColor(TRACK);
        g.fillRect(x, y, bw, 14);
        int mean = x + (int) Math.round(bw * clamp(v[0] / 100.0));
        int r1 = x + (int) Math.round(bw * clamp(v[1] / 100.0));
        int r2 = x + (int) Math.round(bw * clamp(v[2] / 100.0));
        g.setColor(new Color(c.getRed(), c.getGreen(), c.getBlue(), 90));
        g.fillRect(x, y + 3, mean - x, 8);
        g.setColor(c);
        g.fillRect(r1, y, Math.max(2, r2 - r1), 14);
        g.setColor(Color.WHITE);
        g.fillRect(mean - 1, y - 3, 3, 20);
        g.setColor(TEXT);
        String meanText = String.format(Locale.ROOT, "%.1f", v[0]);
        g.drawString(meanText, x + bw + 10, y + 14);
        if (rounds < 2) {
            return;
        }
        g.setColor(DIM);
        g.drawString(range(v[1], v[2]), x + bw + 10 + fm.stringWidth("00.0") + 10, y + 14);
    }

    private static void legend(Graphics2D g, int x, int y, Color c, String s) {
        g.setColor(c);
        g.fillRect(x, y - 14, 24, 14);
        g.setColor(MUTED);
        g.drawString(s, x + 32, y);
    }

    /** 測った環境の一行(PC と描画設定) */
    static String environment(JsonObject r) {
        JsonObject e = r.has("environment") ? r.getAsJsonObject("environment") : new JsonObject();
        List<String> parts = new ArrayList<>();
        if (e.has("gpu")) {
            // 「NVIDIA GeForce RTX 3060/PCIe/SSE2」→「GeForce RTX 3060」
            parts.add(str(e, "gpu").split("/")[0].replace("NVIDIA ", "").trim());
        }
        if (e.has("fov")) {
            parts.add(Lang.t("視野角 %s", Math.round(e.get("fov").getAsDouble())));
        }
        if (e.has("render_distance")) {
            parts.add(Lang.t("描画距離 %s", str(e, "render_distance")));
        }
        if (e.has("entity_distance")) {
            parts.add(Lang.t("エンティティ表示距離 %s%%", Math.round(e.get("entity_distance").getAsDouble() * 100)));
        }
        if (e.has("fps_limit")) {
            int fps = e.get("fps_limit").getAsInt();
            parts.add(Lang.t("最大フレームレート %s", fps >= 260 ? Lang.t("無制限") : String.valueOf(fps)));
        }
        JsonObject request = e.has("measurement_request") ? e.getAsJsonObject("measurement_request") : new JsonObject();
        if (request.has("mob_total") && request.get("mob_total").getAsInt() > 0) {
            parts.add(Lang.t("mobの総数 %s", request.get("mob_total").getAsInt()));
        }
        return String.join(SEPARATOR, parts);
    }

    private static String fit(Graphics2D g, String s, int w) {
        FontMetrics fm = g.getFontMetrics();
        if (fm.stringWidth(s) <= w) {
            return s;
        }
        String t = s;
        while (t.length() > 1 && fm.stringWidth(t + "…") > w) {
            t = t.substring(0, t.length() - 1);
        }
        return t + "…";
    }

    /** 日本語が出るフォント(Windows なら Yu Gothic UI / Meiryo、なければ Java の標準) */
    private static String family() {
        try {
            Set<String> have = new HashSet<>(Arrays.asList(GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames()));
            for (String f : new String[]{"Yu Gothic UI", "Meiryo UI", "Meiryo", "Noto Sans CJK JP", "MS Gothic"}) {
                if (have.contains(f)) {
                    return f;
                }
            }
        } catch (Throwable ignored) {
            // フォント一覧が取れなくても標準で描く
        }
        return Font.SANS_SERIF;
    }

    private static double clamp(double v) {
        return Math.max(0.0D, Math.min(1.0D, v));
    }
}
