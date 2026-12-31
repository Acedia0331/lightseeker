package dev.acedia.mcsrpractice.gui.ui;

import dev.acedia.mcsrpractice.Lang;
import com.google.gson.JsonObject;
import dev.acedia.mcsrpractice.config.PracticeConfig;
import dev.acedia.mcsrpractice.gui.SettingDocs;
import dev.acedia.mcsrpractice.gui.ui.UiModel.Card;
import dev.acedia.mcsrpractice.gui.ui.UiModel.Row;
import dev.acedia.mcsrpractice.prenav.CalibrationCase;
import dev.acedia.mcsrpractice.prenav.PrenavIcons;
import dev.acedia.mcsrpractice.prenav.PrenavResults;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Spawner ESP の「prenav基準値の自動測定」カード。
 *
 * <pre>
 * 見る人が知りたい順に並べる:
 *   結果(あれば) … 画面の状態を選ぶ → シルバーフィッシュ / ほかのスポナー / チェストのみ ごとに棒
 *                   → 画像で保存・全部の数字・フォルダ → いつ測ったか(薄い字で一番下)
 *   測る         … スポナーの種類(かかる時間)・測るときの視野角などの値(測っている間だけ使う)・開始
 * 結果がまだないときは「測る」だけ。
 * 略語は画面に出さない(SF・B・U は使わない。円グラフに出る英語の名前 blockentities / unspecified はそのまま)。
 * 測る処理は prenav/PrenavCalibration、結果と画像は prenav/PrenavResults。
 * </pre>
 */
final class PrenavUi {
    private PrenavUi() {
    }

    private static final String[] SUITES = {"シルバーフィッシュ", "全種類"};

    static Card card() {
        return new Card("prenav", "基準値の自動測定", "preemptive navigationの基準値を測定する。",
                () -> new ItemStack(Items.MAP))
                .doc(SettingDocs.PRENAV)
                .rows(PrenavUi::rows);
    }

    private static List<Row> rows() {
        List<Row> out = new ArrayList<>();
        JsonObject r = PrenavResults.latest();
        // 測る(再測定)を結果より上に
        measure(out, r == null);
        if (r != null) {
            results(out, r);
        }
        return out;
    }

    // ---- 結果

    private static void results(List<Row> out, JsonObject r) {
        out.add(Row.header("結果"));
        String inc = PrenavResults.incomplete(r);
        if (inc != null) {
            out.add(Row.info(() -> inc, reasonDoc(r)));
        }
        String[] modes = new String[4];
        for (int i = 0; i < 4; i++) {
            modes[i] = CalibrationCase.modeLabel(i);
        }
        out.add(Row.choice("画面の状態", modes, () -> PrenavResults.mode, i -> PrenavResults.mode = i, SettingDocs.PRENAV_MODE));
        out.add(Row.meter("", null, null, null));
        String group = null;
        for (PrenavResults.Line line : PrenavResults.lines(r, PrenavResults.mode)) {
            if (!line.group.equals(group)) {
                group = line.group;
                final String g = group;
                Row head = Row.subhead(group, groupDoc(group)).icon(() -> PrenavIcons.groupStack(g));
                // mob はスポーンエッグではなく模型
                String gt = CalibrationCase.typeOfGroup(g);
                String gm = gt != null ? gt : CalibrationCase.baseIdOfGroup(g);
                UiModel.IconPainter gp = gm == null ? null : MobModels.mobPainter(gm);
                if (gp != null) {
                    head.painter(gp);
                }
                out.add(head);
            }
            final String id = line.id;
            Row row = Row.meter(line.item, line.b, line.u, detail(line)).icon(() -> PrenavIcons.stack(id));
            // スポナーの見出しの下の行はアイテム(スポナー・チェスト・弓)。前の版の「ほかのスポナー」の行だけ mob の模型
            UiModel.IconPainter p = CalibrationCase.GROUP_OTHER.equals(line.group) ? MobModels.mobPainter(CalibrationCase.baseId(id)) : null;
            if (p != null) {
                row.painter(p);
            }
            out.add(row);
        }
        out.add(Row.button("画像で保存", "保存して開く", () -> PrenavResults.saveImage(true), SettingDocs.PRENAV_IMAGE));
        out.add(Row.button("数字を全部見る", "ブラウザで開く", PrenavResults::openReport, SettingDocs.PRENAV_REPORT));
        out.add(Row.button("保存したフォルダ", "開く", PrenavResults::openFolder, SettingDocs.PRENAV_FOLDER));
        if (PrenavResults.imageStatus != null) {
            out.add(Row.note(() -> PrenavResults.imageStatus == null ? "" : PrenavResults.imageStatus, null));
        }
        out.add(Row.note(() -> PrenavResults.measuredAt(r), null));
    }

    private static String reasonDoc(JsonObject r) {
        String e = PrenavResults.error(r);
        return e.isEmpty() ? Lang.t("Esc で止めたときは、そこまでに測れた分だけが残る。") : Lang.t("止まった理由: %s", e);
    }

    private static String groupDoc(String group) {
        // シルバーフィッシュ・チェストのみ・ほかのスポナーの見出しは説明なし
        if (CalibrationCase.baseIdOfGroup(group) != null) {
            return SettingDocs.PRENAV_GROUP_PIGS;
        }
        return null;
    }

    // ---- 測る

    private static void measure(List<Row> out, boolean first) {
        out.add(Row.header(first ? "測る" : "再測定"));
        out.add(Row.choice("スポナーの種類", SUITES, () -> PrenavResults.suite,
                i -> PrenavResults.suite = i, suiteDoc()).arrows()); // 左右の矢印で切り替え
        PrenavResults.ensureMeasureSettings();
        out.add(Row.slider("視野角", () -> PracticeConfig.prenavFov, v -> PracticeConfig.prenavFov = v,
                30, 110, 1, v -> v == 70 ? "70(普通)" : String.valueOf(v), SettingDocs.PRENAV_SETTINGS));
        out.add(Row.slider("描画距離", () -> PracticeConfig.prenavRd, v -> PracticeConfig.prenavRd = v,
                2, 32, 1, v -> Lang.t("%sチャンク", v), SettingDocs.PRENAV_SETTINGS));
        out.add(Row.slider("エンティティ表示距離", () -> PracticeConfig.prenavEd, v -> PracticeConfig.prenavEd = v,
                50, 500, 25, v -> v + "%", SettingDocs.PRENAV_SETTINGS));
        out.add(Row.slider("最大フレームレート", () -> PracticeConfig.prenavFps, v -> PracticeConfig.prenavFps = v,
                10, 260, 10, v -> v >= 260 ? Lang.t("無制限") : v + " fps", SettingDocs.PRENAV_SETTINGS));
        // 見えない豚の数を変えて全部測る(デバッグ)の代わりに、mob の総数(F3 の E: の右の数)を決める
        out.add(Row.slider("mobの総数", () -> PracticeConfig.prenavMobTotal, v -> PracticeConfig.prenavMobTotal = v,
                0, 200, 1, v -> String.valueOf(v), SettingDocs.PRENAV_SETTINGS));
        out.add(Row.slider("測定する周数", () -> PracticeConfig.prenavRounds, v -> PracticeConfig.prenavRounds = v,
                1, 10, 1, PrenavResults::roundsText, SettingDocs.PRENAV_ROUNDS));
        // 探索を開始する・目標を設定する と同じく、真ん中の「測定を開始する」ボタン。ワールドの中ではグレーアウト
        out.add(Row.action(() -> "測定を開始する", () -> {
            if (PrenavResults.canStart()) {
                try {
                    PrenavResults.start(PrenavResults.suite, false);
                } catch (RuntimeException e) {
                    PrenavResults.failure = e.getMessage();
                }
            }
        }, SettingDocs.PRENAV_START)
                .docFn(() -> PrenavResults.canStart() ? SettingDocs.PRENAV_START : SettingDocs.PRENAV_IN_WORLD)
                .when(PrenavResults::canStart));
        if (PrenavResults.failure != null) {
            Row why = Row.info(() -> "§c" + PrenavResults.failure, null);
            why.wide = true;
            out.add(why);
        }
    }

    /** スポナーの種類の説明(測る項目の数) */
    private static String suiteDoc() {
        return Lang.t("§fシルバーフィッシュ§r  %s項目\n§f全種類§r  %s項目。ほかの種類のスポナーもまとめて測定します。",
                dev.acedia.mcsrpractice.prenav.CalibrationCase.suite(false).size(), dev.acedia.mcsrpractice.prenav.CalibrationCase.suite(true).size());
    }

    /** 棒の行にマウスを乗せたときの説明(細かい数字) */
    private static String detail(PrenavResults.Line line) {
        return Lang.t("%s\n画面の状態: %s", Lang.t(line.label), Lang.t(CalibrationCase.modeLabel(PrenavResults.mode))) + "\n\n"
                + value("blockentities", line.b, line.rounds) + "\n\n"
                + value("unspecified", line.u, line.rounds) + "\n\n"
                + Lang.t("合計  %s%%", Lang.f1(line.b[0] + line.u[0]));
    }

    private static String value(String name, double[] v, int rounds) {
        String mean = name + "  " + Lang.f1(v[0]) + "%";
        return rounds < 2 ? mean : mean + "\n" + Lang.t("(最小%s〜最大%s)", Lang.f1(v[1]), Lang.f1(v[2]));
    }
}
