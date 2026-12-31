package dev.acedia.mcsrpractice.gui.ui;

import dev.acedia.mcsrpractice.Lang;
import static dev.acedia.mcsrpractice.gui.ui.SeedStructureRows.*;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.acedia.mcsrpractice.KeyBinds;
import dev.acedia.mcsrpractice.config.PracticeConfig;
import dev.acedia.mcsrpractice.gui.SettingDocs;
import dev.acedia.mcsrpractice.gui.ui.SeedConditionUi.Dim;
import dev.acedia.mcsrpractice.gui.ui.SeedConditionUi.Param;
import dev.acedia.mcsrpractice.gui.ui.SeedConditionUi.Extra;
import dev.acedia.mcsrpractice.gui.ui.SeedConditionUi.Structure;
import dev.acedia.mcsrpractice.gui.ui.UiModel.Card;
import dev.acedia.mcsrpractice.gui.ui.UiModel.Chip;
import dev.acedia.mcsrpractice.gui.ui.UiModel.Group;
import dev.acedia.mcsrpractice.gui.ui.UiModel.Row;
import dev.acedia.mcsrpractice.seed.FilterSet;
import dev.acedia.mcsrpractice.seed.SeedDimension;
import dev.acedia.mcsrpractice.seed.SeedPicker;
import dev.acedia.mcsrpractice.seed.world.SeedClientLifecycle;
import dev.acedia.mcsrpractice.seed.world.SeedPlay;
import dev.acedia.mcsrpractice.seed.verify.BackgroundVerifier;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

/**
 * 設定画面の「SeedPicker」。
 *
 * <pre>
 * 基本は1枚目だけで済むようにする:
 *   シードで遊ぶ      … 「探して遊ぶ」ボタンと進み具合 → 今の条件(その場で足す・変える・消す) → ワールドの設定
 * 2枚目・3枚目は補助:
 *   保存した条件      … よく使う条件の保存と呼び出し(最初から入っている4つもここ)
 *   シードをためておく … 今の条件のシードを先に探しておく(探して遊ぶがすぐ始まる)
 * </pre>
 * バックエンドへの入口は SeedPicker と SeedPlay。ファイルを読む数え上げは 1 秒に 1 回だけ。
 * 条件は変えるとすぐ保存する(今の条件 = filters/current.json)。
 */
final class SeedPickerUi {
    private SeedPickerUi() {
    }

    static final long REFRESH_NS = 1_000_000_000L;

    // ---- 画面の間だけ持つ状態
    static JsonObject json;
    static FilterSet filter;
    static String loadError;
    static long countsAt;
    /** まだ遊んでいないシード {すぐ遊べる, ワールドを作って確かめるもの}(次元ごとの条件は一番少ない次元) */
    static int[] counts = new int[2];
    static List<String> savedIds = new ArrayList<>();
    static List<String> savedNames = new ArrayList<>();
    static long savedAt;
    static String message;
    static long messageAt;

    static Group group() {
        // シードを探す / オーバーワールド / 廃要塞 / ネザー要塞 / エンド を中項目に。
        // シードをためておくは「シードを探す」の中へ。保存した条件は画面に出さない(savedRows は残してある)
        // スライダーのバーの位置を、SeedPicker のすべてのカードでそろえる
        return new Group("SeedPicker", "シードを探して遊ぶ", icon(Items.WHEAT_SEEDS))
                .alignSliders(new String[]{"  スポーン地点からの距離", "  廃要塞からの距離", "  (0, 0) からの距離"},
                        new String[]{SeedConditionUi.distanceText(SeedConditionUi.FORTRESS_MAX_DISTANCE), "指定なし"})
                .add(new Card("seedplay", "シードを探す", "条件に合うシードを探し、そのワールドで遊びます。", icon(Items.WHEAT_SEEDS))
                        .doc(SettingDocs.SEED_PLAY)
                        .rows(SeedPickerUi::playRows))
                .add(new Card("seedow", "オーバーワールド", "", icon(Items.GRASS_BLOCK))
                        .preview(StructurePreviews.overworld())
                        .active(() -> {
                            com.google.gson.JsonArray goals = json == null ? null : SeedConditionUi.goals(json, Dim.OVERWORLD, false);
                            return goals != null && goals.size() > 0;
                        })
                        .doc(SettingDocs.SEED_OW_EDIT)
                        .rows(() -> conditionRows(Dim.OVERWORLD)))
                // 中項目の見出しにも構造物の絵。構造物を OFF にしているときは、見出しの名前も灰色
                .add(new Card("seedbastion", "廃要塞", "", icon(Items.GOLD_BLOCK))
                        .preview(StructurePreviews.bastionGrid())
                        .active(() -> goalFor(Dim.NETHER, "bastion", false) != null)
                        .doc(SettingDocs.SEED_BASTION)
                        .rows(() -> conditionRows(null)))
                .add(new Card("seedfortress", "ネザー要塞", "", icon(Items.NETHER_BRICKS))
                        .preview(StructurePreviews.plain("fortress"))
                        .active(() -> goalFor(Dim.NETHER, "fortress", false) != null)
                        .doc(detailDoc("ネザー要塞"))
                        .rows(() -> conditionRows(Dim.NETHER)))
                // エンドは条件が1つもないとき(向き・旋回がランダムで、塔の高さ・スポーンの地形が OFF)に名前を灰色
                .add(new Card("seedend", "エンド", "", icon(Items.END_STONE))
                        .active(() -> SeedConditionUi.find(json, Dim.END, "end_dragon") != null
                                || SeedConditionUi.find(json, Dim.END, "end_spawn_buried") != null)
                        .doc(detailDoc("エンド"))
                        .rows(() -> conditionRows(Dim.END)));
    }

    // ------------------------------------------------------------ シードで遊ぶ

    static List<Row> playRows() {
        refresh();
        List<Row> rs = new ArrayList<>();
        if (loadError != null) {
            rs.add(Row.info(() -> "§c" + loadError, null));
            return rs;
        }
        // 「ワールド」の見出し・難易度・次のシードで遊ぶ(キー)の行はなくし、シードの決め方だけここに置く
        // (難易度は設定の値のまま使う。キーはキー設定のカードで変えられる)
        final boolean split = isSplit();
        rs.add(Row.choice("シードの決め方", new String[]{"バニラ", "カスタム"}, () -> split ? 1 : 0, i -> {
            json.addProperty("mode", i == 1 ? "split" : "single");
            save(); // ネザーの起点は save の中で直す(SeedConditionUi.normalize)
        }, SettingDocs.SEED_MODE).arrows()); // 左右の矢印で切り替え
        // シードをためておく・探し方はなくし、CPUスレッド数だけ残す(stockBody は使わずに残す)
        int cores = Math.max(1, Runtime.getRuntime().availableProcessors());
        rs.add(Row.slider("CPUスレッド数", () -> Math.min(PracticeConfig.seedPickerThreads, cores), v -> PracticeConfig.seedPickerThreads = v,
                1, cores, 1, v -> v + " / " + cores, SettingDocs.SEED_THREADS));
        // CPUスレッド数より多くはできない。CPUスレッド数を下げている間も選んだ数は残し、右端のままなら書き換えない
        final int worlds = Math.min(PracticeConfig.SEED_WORLDS_MAX, PracticeConfig.seedThreads());
        rs.add(Row.slider("ワールド同時生成数", PracticeConfig::seedWorlds, v -> {
                    if (v < worlds || PracticeConfig.seedPickerWorlds < worlds) {
                        PracticeConfig.seedPickerWorlds = v;
                    }
                }, 1, worlds, 1, v -> v + " / " + worlds, SettingDocs.SEED_WORLDS));
        addMessage(rs);
        // CPUスレッド数と「探索を開始する」の間に、いつも PROGRESS_LINES 行(2 行)ぶんの場所を空けて、探索の進み具合を出す
        // (カーソルを合わせても説明は出さない)
        for (int i = 0; i < PROGRESS_LINES; i++) {
            final int line = i;
            rs.add(Row.info(() -> {
                List<String> ls = progressLines();
                return line < ls.size() ? ls.get(line) : "";
            }, null));
        }
        // 「探索を開始する」は中項目の一番下の真ん中に。ワールドの中ではグレーアウトして押せなくし、理由は説明欄に出す
        Row play = Row.action(() -> SeedPlay.active() ? "探索をやめる" : "探索を開始する", () -> {
            if (SeedPlay.active()) {
                SeedPlay.cancel();
            } else if (!inWorld()) {
                SeedPlay.start(MinecraftClient.getInstance());
            }
        }, inWorld() && !SeedPlay.active() ? SettingDocs.SEED_IN_WORLD : SettingDocs.SEED_PLAY);
        play.enabled = () -> SeedPlay.active() || !inWorld();
        play.docTitle("探索を開始する"); // 探している間、ボタンは「探索をやめる」になるが、説明欄の見出しは変えない
        rs.add(play);
        return rs;
    }

    /** 探索の進み具合に空けておく行の数 */
    /** 1 行に(ボタンを 1 行ぶん上へ)。探している間は「〜を探索中」の後ろに合わなかった数を付ける */
    static final int PROGRESS_LINES = 1;

    /**
     * 探索の進み具合。探しているとき: 「〜を探索中...」/「ワールドを作っています」、
     * 条件に合わなかったワールドの数。止まっているとき: 前に止まった理由と、すぐに遊べるシードの数
     */
    static List<String> progressLines() {
        List<String> ls = new ArrayList<>();
        SeedPlay.Step step = SeedPlay.step();
        String head = step == SeedPlay.Step.SEARCHING ? searchingText() : step == SeedPlay.Step.JOINING ? Lang.t("ワールドを作っています") : null;
        if (SeedPlay.active()) {
            if (head != null) {
                ls.add(SeedPlay.misses() > 0 ? head + "  " + Lang.t("§7合わなかったワールド %s個", SeedPlay.misses()) : head);
            } else if (SeedPlay.misses() > 0) {
                ls.add(Lang.t("§7合わなかったワールド %s個", SeedPlay.misses()));
            }
        } else {
            if (SeedPlay.note() != null) {
                ls.add((SeedPlay.timedOut() ? "" : "§e") + SeedPlay.note());
            }
            if (counts[0] > 0 && !dev.acedia.mcsrpractice.seed.SeedPlayOptions.hasChoices(filter)) {
                ls.add(Lang.t("§7すぐに遊べるシード %s個", counts[0]));
            }
        }
        return ls;
    }

    /** 「ワールドを探索中…」(カスタムは今探している次元)。点は 0.4 秒ごとに 1〜3 個で、動いていることを見せる */
    static String searchingText() {
        SeedDimension d = SeedPlay.searchingDimension();
        String what = d == null ? Lang.t("ワールド") : dimensionName(d);
        int dots = 1 + (int) (System.currentTimeMillis() / 400L % 3L);
        return Lang.t("%sを探索中", what) + "...".substring(0, dots);
    }

    static String dimensionName(SeedDimension d) {
        return Lang.t(d == SeedDimension.OVERWORLD ? "オーバーワールド" : d == SeedDimension.NETHER ? "ネザー" : "エンド");
    }

    // ------------------------------------------------------------ 今の条件

    /**
     * オーバーワールド(構造物5つ)→ 廃要塞 → ネザー要塞(と、ネザーのそのほか)→ エンド。
     * 選べるものは最初から全部出す。構造物は名前のスイッチで ON/OFF し、OFF のまま値を変えると ON になる。
     * 保存の形は今まで通り(目当ての並び = ON の構造物だけ)
     */
    /** 条件の中項目1つ分(d = null は廃要塞)。ネザーは廃要塞とネザー要塞に分ける */
    static List<Row> conditionRows(Dim d) {
        refresh();
        List<Row> rs = new ArrayList<>();
        if (loadError != null) {
            rs.add(Row.info(() -> "§c" + loadError, null));
            return rs;
        }
        Dim dim = d == null ? Dim.NETHER : d;
        if (!SeedConditionUi.editable(json, dim)) {
            fileOnly(rs);
            return rs;
        }
        if (d == null) {
            bastionRows(rs);
        } else if (d == Dim.OVERWORLD) {
            for (Structure st : SeedConditionUi.structures(Dim.OVERWORLD)) {
                structureRows(rs, Dim.OVERWORLD, st);
            }
        } else if (d == Dim.NETHER) {
            fortressRows(rs);
            for (Extra x : SeedConditionUi.extras(Dim.NETHER)) {
                extraRows(rs, Dim.NETHER, x);
            }
        } else {
            endRows(rs);
        }
        return rs;
    }

    /** rs の from 番目から後ろの行を、cond が false の間グレーアウトする(前からの条件とも合わせる) */
    static void dimFrom(List<Row> rs, int from, final java.util.function.BooleanSupplier cond) {
        for (int i = from; i < rs.size(); i++) {
            Row r = rs.get(i);
            final java.util.function.BooleanSupplier before = r.enabled;
            r.when(before == null ? cond : () -> cond.getAsBoolean() && before.getAsBoolean());
        }
    }

    static void fileOnly(List<Row> rs) {
        rs.add(Row.info(() -> "§7ファイルから読み込んだ条件です。画面では編集できません。", null)); // フォルダを開くボタンはもうないので説明なし
    }

    /** その構造物の目当て(create = 無ければ作る。表の順に入れる) */
    static JsonObject goalFor(Dim d, String id, boolean create) {
        JsonArray goals = SeedConditionUi.goals(json, d, create);
        if (goals != null) {
            for (JsonElement e : goals) {
                JsonObject g = e.getAsJsonObject();
                if (SeedConditionUi.strings(g, "structures").contains(id)) {
                    return g;
                }
            }
        }
        if (!create) {
            return null;
        }
        JsonObject g = SeedConditionUi.freshGoal(d);
        SeedConditionUi.setStructure(g, id);
        if (id.equals("fortress")) {
            g.addProperty("from_bastion", true);
        }
        if (id.equals("bastion")) {
            g.addProperty("from_spawn", true); // バニラでもネザーの (0, 0) からの距離
            SeedStructureRows.barterDefaults(g); // 交易の最低保証の初期値
        }
        goals.add(g);
        SeedConditionUi.sortGoals(goals);
        return g;
    }

    // ---- OFF にした構造物の設定を覚えておく(ON に戻したら元の設定で戻す。ゲームを閉じても残す)

    static JsonObject offGoals;

    static Path offGoalsPath() {
        return net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir().resolve("mcsrpractice").resolve("seedpicker_off_goals.json");
    }

    static JsonObject offGoals() {
        if (offGoals == null) {
            offGoals = new JsonObject();
            try {
                Path p = offGoalsPath();
                if (Files.exists(p)) {
                    offGoals = new com.google.gson.JsonParser().parse(new String(Files.readAllBytes(p), java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
                    migrateOffKeys(offGoals);
                }
            } catch (Exception e) {
                offGoals = new JsonObject();
            }
        }
        return offGoals;
    }

    static void writeOffGoals() {
        try {
            Path p = offGoalsPath();
            Files.createDirectories(p.getParent());
            Files.write(p, offGoals().toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
        } catch (Exception ignored) {
            // 覚えられなくても、OFF にはできる
        }
    }

    /** シードの決め方(バニラ/カスタム)を切り替えても同じ設定を出すよう、決め方で分けない */
    static String offKey(Dim d, String id) {
        return d.name() + "/" + id;
    }

    /** 決め方で分けていた覚えを1つにまとめる(両方あれば今の決め方の方) */
    static void migrateOffKeys(JsonObject o) {
        String mine = isSplit() ? "split/" : "single/";
        List<String> keys = new ArrayList<>();
        for (java.util.Map.Entry<String, com.google.gson.JsonElement> e : o.entrySet()) {
            keys.add(e.getKey());
        }
        boolean changed = false;
        for (String k : keys) {
            String rest = k.startsWith("split/") ? k.substring(6) : k.startsWith("single/") ? k.substring(7) : null;
            if (rest == null) {
                continue;
            }
            com.google.gson.JsonElement v = o.remove(k);
            if (!o.has(rest) || k.startsWith(mine)) {
                o.add(rest, v);
            }
            changed = true;
        }
        if (changed) {
            offGoals = o;
            writeOffGoals();
        }
    }

    static void stashGoal(Dim d, String id) {
        JsonObject g = goalFor(d, id, false);
        if (g != null) {
            offGoals().add(offKey(d, id), dev.acedia.mcsrpractice.seed.SeedFiles.copy(g));
            writeOffGoals();
        }
    }

    /** ON にする。前に OFF にしたときの設定があれば、それで戻す */
    static void restoreGoal(Dim d, String id) {
        String key = offKey(d, id);
        JsonObject o = offGoals();
        if (o.has(key) && o.get(key).isJsonObject() && goalFor(d, id, false) == null) {
            JsonArray goals = SeedConditionUi.goals(json, d, true);
            goals.add(dev.acedia.mcsrpractice.seed.SeedFiles.copy(o.getAsJsonObject(key)));
            SeedConditionUi.sortGoals(goals);
            o.remove(key);
            writeOffGoals();
            return;
        }
        goalFor(d, id, true);
    }

    /** 表示用の目当て: ON ならその目当て、OFF なら OFF にしたときに覚えた設定(どちらもなければ null) */
    static JsonObject viewGoal(Dim d, String id) {
        JsonObject g = goalFor(d, id, false);
        if (g != null) {
            return g;
        }
        JsonObject o = offGoals();
        String key = offKey(d, id);
        return o.has(key) && o.get(key).isJsonObject() ? o.getAsJsonObject(key) : null;
    }

    /** 書き換える目当て: OFF なら、覚えた設定で ON に戻してから返す */
    static JsonObject editGoal(Dim d, String id) {
        if (goalFor(d, id, false) == null) {
            restoreGoal(d, id);
        }
        return goalFor(d, id, true);
    }

    static void removeGoal(Dim d, String id) {
        JsonArray goals = SeedConditionUi.goals(json, d, false);
        if (goals == null) {
            return;
        }
        for (int i = goals.size() - 1; i >= 0; i--) {
            if (SeedConditionUi.strings(goals.get(i).getAsJsonObject(), "structures").contains(id)) {
                goals.remove(i);
            }
        }
    }

    /** 読むときのこだわり(無ければ空。作らない) */
    static JsonObject readPrefs(Dim d, String id) {
        JsonObject g = viewGoal(d, id);
        JsonObject p = g == null ? null : prefs(g, id, false);
        return p == null ? new JsonObject() : p;
    }

    /** 構造物の名前のスイッチと、距離 */
    static void headRows(List<Row> rs, Dim d, Structure st, String label, String distLabel, String origin) {
        headRows(rs, d, st, label, distLabel, origin, true);
    }

    static void headRows(List<Row> rs, Dim d, Structure st, String label, String distLabel, String origin, boolean withIcon) {
        Row head = Row.toggle(label, () -> goalFor(d, st.id, false) != null, on -> {
            if (on) {
                restoreGoal(d, st.id);
            } else {
                stashGoal(d, st.id);
                removeGoal(d, st.id);
            }
            save();
        }, st.id.equals("bastion") ? SettingDocs.SEED_BASTION : detailDoc(st.name)).preview(StructurePreviews.plain(st.id));
        head.rule(); // 構造物の間に区切りの線
        rs.add(withIcon ? head.icon(icon(st.icon)) : head);
        rs.add(Row.slider("  " + distLabel, () -> {
                    JsonObject g = viewGoal(d, st.id);
                    return g == null ? ("fortress".equals(st.id) ? SeedConditionUi.MID : SeedConditionUi.NEAR) : SeedConditionUi.distance(g);
                }, v -> editGoal(d, st.id).addProperty("within_chunks", v),
                1, SeedConditionUi.maxDistance(st.id), 1, v -> SeedConditionUi.distanceText(v), structureDistanceDoc(d, st.id))
                .after(SeedPickerUi::save)
                .preview(st.id.equals("bastion") ? StructurePreviews.bastionGrid() : StructurePreviews.plain(st.id))); // 距離を変えても構造物の絵を出したままにする。廃要塞は4つの型を田の字に
    }

    /** 構造物のスイッチ・中項目の説明 */
    static String detailDoc(String name) {
        return Lang.t("%sの詳細な条件を設定します。", noun(name));
    }

    /**
     * 文の中に入れる構造物などの名前。日本語ではそのまま。英語では見出しの形("Village")ではなく、
     * 文の中の形("the village")にする。エンドは "the End"
     */
    static String noun(String name) {
        String t = Lang.t(name);
        if (Lang.japanese() || t.isEmpty() || !Character.isUpperCase(t.charAt(0))) {
            return t;
        }
        return "エンド".equals(name) ? "the " + t : "the " + t.toLowerCase(java.util.Locale.ROOT);
    }

    /** ネザーの距離の起点(「〜から、〜までの距離を設定します。」の前半。バニラも (0, 0)) */
    static String netherOrigin() {
        return Lang.t("ネザーの(0, 0)");
    }

    static String distanceDoc(String origin, String name) {
        return Lang.t("%sから、%sまでの距離を設定します。", origin, noun(name));
    }

    static String structureDistanceDoc(Dim d, String id) {
        String name = SeedConditionUi.structure(id).name;
        if (d == Dim.OVERWORLD) return distanceDoc(Lang.t("オーバーワールドのスポーン地点"), name);
        if ("fortress".equals(id) && goalFor(Dim.NETHER, "bastion", false) != null) return distanceDoc(noun("廃要塞"), name);
        return distanceDoc(netherOrigin(), name);
    }

    /** オーバーワールドの構造物1つ */
    static void structureRows(List<Row> rs, Dim d, Structure st) {
        int start = rs.size();
        headRows(rs, d, st, st.name, "距離", "スポーン");
        // 村の種類は距離の上に
        Row distance = null;
        for (Param q : st.prefs) {
            if (q.key.equals("kinds")) {
                distance = rs.remove(rs.size() - 1);
            }
        }
        for (final Param q : st.prefs) {
            if (q.key.equals("ravine_assist") || q.key.equals("fix_ramparts")) continue;
            Row r = paramRow(() -> readPrefs(d, st.id), () -> prefs(editGoal(d, st.id), st.id, true), q,
                    q.parent != null ? "    " : "  ", q.doc != null ? q.doc : st.doc, () -> cleanPrefs(editGoal(d, st.id), st));
            // 構造物の項目の行は、自分の見本がなければその構造物の絵
            rs.add(r.preview != null ? r : r.preview(StructurePreviews.of(st.id)));
            if (q.key.equals("kinds") && distance != null) {
                rs.add(distance);
            }
        }
        // 構造物のスイッチが OFF の間、その下は全部グレーアウト
        dimFrom(rs, start + 1, () -> goalFor(d, st.id, false) != null);
    }

    // ------------------------------------------------------------ 共通

    /** 今の条件・保存した条件の一覧・ためた数を、1 秒に 1 回だけ読み直す */
    static void refresh() {
        long now = System.nanoTime();
        try {
            if (json == null && loadError == null) {
                reloadCurrent();
            }
            if (now - savedAt > REFRESH_NS) {
                savedAt = now;
                List<String> ids = picker().listFilters();
                List<String> names = new ArrayList<>();
                for (String id : ids) {
                    String n;
                    try {
                        n = picker().load(id).name;
                    } catch (Exception e) {
                        n = Lang.t("%s(読めない)", id);
                    }
                    names.add(n);
                }
                savedIds = ids;
                savedNames = names;
            }
            if (filter != null && now - countsAt > REFRESH_NS) {
                countsAt = now;
                counts = countAvailable();
            }
        } catch (Exception e) {
            loadError = Lang.t("シードの保存先を開けませんでした: %s", e.getMessage());
        }
    }

    static void reloadCurrent() {
        try {
            filter = picker().current();
            String beforeNormalize = filter.json.toString();
            SeedConditionUi.normalize(filter.json);
            if (!beforeNormalize.equals(filter.json.toString())) {
                picker().saveCurrent(filter.json);
                filter = picker().current();
            }
            json = filter.json;
            loadError = null;
        } catch (Exception e) {
            json = null;
            filter = null;
            loadError = Lang.t("今の条件を読み込めませんでした: %s", e.getMessage());
        }
        countsAt = 0L;
    }

    static int[] countAvailable() {
        try {
            if (!"split".equals(filter.mode)) {
                return picker().provider.available(filter, null);
            }
            int[] best = null;
            for (SeedDimension d : SeedDimension.values()) {
                int[] c = picker().provider.available(filter, d);
                if (best == null || c[0] + c[1] < best[0] + best[1]) {
                    best = c;
                }
            }
            return best;
        } catch (Exception e) {
            return new int[2];
        }
    }

    static void save() {
        if (json == null) {
            return;
        }
        if (SeedPlay.active()) {
            say("§e探索中に変更した条件は、次の探索から使います。");
        }
        SeedConditionUi.normalize(json);
        try {
            picker().saveCurrent(json);
            filter = picker().current();
            json = filter.json;
            countsAt = 0L;
        } catch (Exception e) {
            say(Lang.t("§c保存できませんでした: %s", e.getMessage()));
            json = null; // 読み直して元に戻す
            loadError = null;
        }
    }

    static boolean isSplit() {
        return json != null && "split".equals(text(json, "mode", "single"));
    }

    static boolean inWorld() {
        MinecraftClient mc = MinecraftClient.getInstance();
        return mc != null && (mc.world != null || mc.getServer() != null);
    }

    static void openFolder() {
        try {
            Path p = picker().directory.resolve("filters");
            Files.createDirectories(p);
            net.minecraft.util.Util.getOperatingSystem().open(p.toFile());
        } catch (Exception ignored) {
            // 開けなくても続ける
        }
    }

    static void say(String s) {
        message = s;
        messageAt = System.currentTimeMillis();
    }

    static void addMessage(List<Row> rs) {
        if (message != null && System.currentTimeMillis() - messageAt < 6000L) {
            final String m = message;
            rs.add(Row.info(() -> m, null));
        }
    }

    static SeedPicker picker() {
        return SeedPicker.game();
    }

    // ---- JSON の小道具

    static String text(JsonObject o, String key, String def) {
        return o != null && o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsString() : def;
    }

    static int intOf(JsonObject o, String key, int def) {
        try {
            return o.has(key) ? o.get(key).getAsInt() : def;
        } catch (RuntimeException e) {
            return def;
        }
    }

    static double doubleOf(JsonObject o, String key, double def) {
        try {
            return o.has(key) ? o.get(key).getAsDouble() : def;
        } catch (RuntimeException e) {
            return def;
        }
    }

    static boolean boolOf(JsonObject o, String key, boolean def) {
        try {
            return o.has(key) ? o.get(key).getAsBoolean() : def;
        } catch (RuntimeException e) {
            return def;
        }
    }

    /** 複数選択の値(kinds / biomes は、単数の kind / biome で書かれていても読む) */
    static List<String> multi(JsonObject o, String key) {
        List<String> l = new ArrayList<>();
        JsonElement e = o.get(key);
        if (e == null && key.equals("kinds")) {
            e = o.get("kind");
        }
        if (e == null && key.equals("biomes")) {
            e = o.get("biome");
        }
        if (e == null) {
            return l;
        }
        if (e.isJsonArray()) {
            for (JsonElement x : e.getAsJsonArray()) {
                l.add(x.getAsString());
            }
        } else {
            l.add(e.getAsString());
        }
        return l;
    }

    static int indexOf(String[] a, String v) {
        for (int i = 0; i < a.length; i++) {
            if (a[i].equals(v)) {
                return i;
            }
        }
        return -1;
    }

    static Supplier<ItemStack> icon(Item item) {
        final ItemStack[] cache = new ItemStack[1];
        return () -> {
            if (cache[0] == null) {
                cache[0] = new ItemStack(item);
            }
            return cache[0];
        };
    }
}

