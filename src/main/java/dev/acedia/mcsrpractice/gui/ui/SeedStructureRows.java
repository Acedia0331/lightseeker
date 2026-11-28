package dev.acedia.mcsrpractice.gui.ui;

import dev.acedia.mcsrpractice.Lang;
import static dev.acedia.mcsrpractice.gui.ui.SeedPickerUi.*;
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

/** シードで遊ぶ: 廃要塞(型ごとのタブ)・ネザー要塞・エンドの条件の行。 */
final class SeedStructureRows {
    private SeedStructureRows() {
    }

    // ---- 廃要塞(型ごとのタブ)

    static final String[] RAMPART = {"", "single", "triple"};
    static final String[] RAMPART_JA = {"ランダム", "シングル", "トリプル"};
    /** ステーブルの塁壁: チェスト1つ・2つ・3つ */
    static final String[] STABLE_RAMPART = {"", "single", "double", "triple"};
    static final String[] STABLE_RAMPART_JA = {"ランダム", "シングル", "ダブル", "トリプル"};
    /** ステーブルの下の段の壁: グッド = 金のある隙間 */
    static final String[] STABLE_GAP = {"", "good", "bad"};
    static final String[] STABLE_GAP_JA = {"ランダム", "グッド", "バッド"};
    static final String[] HOUSING_LEFT = {"", "none", "single", "triple"};
    static final String[] HOUSING_LEFT_JA = {"ランダム", "なし", "シングル", "トリプル"};

    /** 交易の最低保証の初期値。廃要塞を初めて ON にしたときに入れる。まだ一度も ON にしていなければ、この値を出す */
    static final String[][] BARTER_DEFAULTS = {
            {"min_obsidian_guaranteed", "20"},
            {"barter_ender_pearl", "24"},
            {"barter_string", "60"},
            {"barter_crying_obsidian", "12"},
            {"barter_glowstone_dust", "32"},
            {"barter_fire_resistance", "2"},
            {"barter_soul_sand", "64"},
            {"barter_gravel", "64"}};

    static int barterDefault(String key) {
        for (String[] d : BARTER_DEFAULTS) {
            if (d[0].equals(key)) {
                return Integer.parseInt(d[1]);
            }
        }
        return 0;
    }

    /** 新しく作った廃要塞の目当てに、交易の最低保証の初期値を入れる */
    static void barterDefaults(JsonObject goal) {
        JsonObject p = prefs(goal, "bastion", true);
        for (String[] d : BARTER_DEFAULTS) {
            p.addProperty(d[0], Integer.parseInt(d[1]));
        }
    }

    /** 画面に出す交易の最低保証の値 */
    static int barterValue(String key) {
        return viewGoal(Dim.NETHER, "bastion") == null ? barterDefault(key) : intOf(readPrefs(Dim.NETHER, "bastion"), key, 0);
    }

    static JsonObject bastionPrefs() {
        return prefs(editGoal(Dim.NETHER, "bastion"), "bastion", true);
    }

    /** 型ごとのこだわり(create = 無ければ作る) */
    static JsonObject bastionSub(String kind, boolean create) {
        JsonObject p = create ? bastionPrefs() : readPrefs(Dim.NETHER, "bastion");
        if (!p.has(kind) || !p.get(kind).isJsonObject()) {
            if (!create) {
                return new JsonObject();
            }
            p.add(kind, new JsonObject());
        }
        return p.getAsJsonObject(kind);
    }

    /** その型のこだわりを変えたら、その型にチェックを入れる。空になったものは消す */
    static void bastionChanged(String kind) {
        JsonObject p = bastionPrefs();
        if (kind != null) {
            List<String> kinds = SeedConditionUi.strings(p, "kinds");
            JsonObject sub = p.has(kind) && p.get(kind).isJsonObject() ? p.getAsJsonObject(kind) : null;
            if (sub != null && !sub.entrySet().isEmpty() && !kinds.contains(kind)) {
                kinds.add(kind);
                p.add("kinds", toArray(kinds));
            }
        }
        for (String k : new String[]{"housing", "stable", "bridge"}) {
            if (p.has(k) && p.get(k).isJsonObject() && p.getAsJsonObject(k).entrySet().isEmpty()) {
                p.remove(k);
            }
        }
        if (p.has("min_obsidian_guaranteed") && intOf(p, "min_obsidian_guaranteed", 0) <= 0) {
            p.remove("min_obsidian_guaranteed");
        }
        cleanPrefs(editGoal(Dim.NETHER, "bastion"), SeedConditionUi.structure("bastion"));
        save();
    }

    static JsonArray toArray(List<String> l) {
        JsonArray a = new JsonArray();
        for (String s : l) {
            a.add(s);
        }
        return a;
    }

    /** 廃要塞の型のアイコン(SeedConditionUi.BASTION の順。ステーブルとトレジャーは mob の模型) */
    static final Item[] KIND_ICONS = {Items.NETHER_WART, null, null, Items.LODESTONE};

    /**
     * 廃要塞(タブをやめ、オーバーワールドと同じ並びに): 廃要塞のスイッチ → 距離 → 型ごとのスイッチとその条件 → 交易の最低保証。
     * 型のスイッチが全部 OFF なら、型は問わない
     */

    static void bastionRows(List<Row> rs) {
        final Structure st = SeedConditionUi.structure("bastion");
        int start = rs.size();
        headRows(rs, Dim.NETHER, st, "廃要塞", "距離", "(0, 0)", false); // バニラも (0, 0) から
        for (int i = 0; i < SeedConditionUi.BASTION.length; i++) {
            final String v = SeedConditionUi.BASTION[i];
            rs.add(Row.toggle("  " + SeedConditionUi.BASTION_JA[i], () -> SeedConditionUi.strings(readPrefs(Dim.NETHER, "bastion"), "kinds").contains(v), on -> {
                JsonObject p = bastionPrefs();
                List<String> kinds = SeedConditionUi.strings(p, "kinds");
                kinds.remove(v);
                if (on) {
                    kinds.add(v);
                }
                if (kinds.isEmpty()) {
                    p.remove("kinds");
                } else {
                    p.add("kinds", toArray(kinds));
                }
                p.remove("kind");
                bastionChanged(null);
            }, v.equals("treasure") ? SettingDocs.SEED_BASTION_TREASURE : detailDoc(SeedConditionUi.BASTION_JA[i])).preview(StructurePreviews.kind("bastion", v)).rule());
            Row kindRow = rs.get(rs.size() - 1);
            if (i == 1) kindRow.painter(MobModels::hoglinIcon); // ステーブル = ホグリン(スポーンエッグでは見分けにくい)
            else if (i == 2) kindRow.painter(MobModels::magmaCubeIcon); // トレジャー = マグマキューブ
            else kindRow.icon(icon(KIND_ICONS[i]));
            int kindStart = rs.size();
            bastionKindRows(rs, v);
            dimFrom(rs, kindStart, () -> SeedConditionUi.strings(readPrefs(Dim.NETHER, "bastion"), "kinds").contains(v));
        }
        // バイオーム
        biomeRow(rs, st, () -> bastionChanged(null), true);
        // 交易の最低保証: 手に入る金を全部交易したとき、交易だけで出る数。黒曜石(チェスト + 交易)もここ
        rs.add(Row.subhead("  交易の最低保証", SettingDocs.SEED_BARTER).preview(StructurePreviews.plain("bastion")).rule());
        rs.add(Row.number("    黒曜石", () -> barterValue("min_obsidian_guaranteed"),
                v -> setOrRemove(bastionPrefs(), "min_obsidian_guaranteed", v), 0, 64,
                v -> v <= 0 ? "問わない" : "個以上", SettingDocs.SEED_BARTER).after(() -> bastionChanged(null)).preview(StructurePreviews.plain("bastion")));
        for (final String[] it : dev.acedia.mcsrpractice.seed.BarterRandom.ITEMS) {
            rs.add(Row.number("    " + it[2], () -> barterValue(it[0]),
                    v -> setOrRemove(bastionPrefs(), it[0], v), 0, 64,
                    v -> v <= 0 ? "問わない" : "個以上", SettingDocs.SEED_BARTER).after(() -> bastionChanged(null)).preview(StructurePreviews.plain("bastion")));
        }
        dimFrom(rs, start + 1, () -> goalFor(Dim.NETHER, "bastion", false) != null);
    }

    /** 型ごとの条件。「問わない」は「ランダム」と出す */
    static void bastionKindRows(List<Row> rs, String kind) {
        switch (kind) {
            case "housing":
                // レフトの塁壁
                rs.add(Row.choice("    レフト", HOUSING_LEFT_JA,
                        () -> Math.max(0, indexOf(HOUSING_LEFT, text(bastionSub("housing", false), "left", ""))), i -> {
                            if (i == 0) {
                                bastionSub("housing", true).remove("left");
                            } else {
                                bastionSub("housing", true).addProperty("left", HOUSING_LEFT[i]);
                            }
                        }, SettingDocs.SEED_HOUSING_LEFT).after(() -> bastionChanged("housing")).arrows().preview(StructurePreviews.kind("bastion", kind)));
                break;
            case "stable":
                // レフト・ミドル・ライトを1つずつ選ぶ。古い設定のトリプルの数は消す
                if (bastionSub("stable", false) != null && bastionSub("stable", false).has("min_triple")) {
                    bastionSub("stable", true).remove("min_triple");
                    bastionChanged("stable");
                }
                for (final String side : new String[]{"left", "middle", "right"}) {
                    rs.add(Row.choice(side.equals("left") ? "    レフト" : side.equals("middle") ? "    ミドル" : "    ライト", STABLE_RAMPART_JA,
                            () -> Math.max(0, indexOf(STABLE_RAMPART, text(bastionSub("stable", false), side, ""))), i -> {
                                if (i == 0) {
                                    bastionSub("stable", true).remove(side);
                                } else {
                                    bastionSub("stable", true).addProperty(side, STABLE_RAMPART[i]);
                                }
                            }, SettingDocs.stableRampart(side)).after(() -> bastionChanged("stable")).arrows().preview(StructurePreviews.kind("bastion", kind)));
                }
                // 下の段の左右を1つずつ選ぶ。古い設定の good gap の数は消す
                if (bastionSub("stable", false) != null && bastionSub("stable", false).has("min_good_gaps")) {
                    bastionSub("stable", true).remove("min_good_gaps");
                    bastionChanged("stable");
                }
                for (final String side : new String[]{"bottom_left", "bottom_right"}) {
                    rs.add(Row.choice(side.equals("bottom_left") ? "    ボトムレフト" : "    ボトムライト", STABLE_GAP_JA,
                            () -> Math.max(0, indexOf(STABLE_GAP, text(bastionSub("stable", false), side, ""))), i -> {
                                if (i == 0) {
                                    bastionSub("stable", true).remove(side);
                                } else {
                                    bastionSub("stable", true).addProperty(side, STABLE_GAP[i]);
                                }
                            }, SettingDocs.stableBottom(side)).after(() -> bastionChanged("stable")).arrows().preview(StructurePreviews.kind("bastion", kind)));
                }
                break;
            case "bridge":
                for (final String side : new String[]{"left", "right"}) {
                    rs.add(Row.choice(side.equals("left") ? "    レフト" : "    ライト", RAMPART_JA,
                            () -> Math.max(0, indexOf(RAMPART, text(bastionSub("bridge", false), side, ""))), i -> {
                                if (i == 0) {
                                    bastionSub("bridge", true).remove(side);
                                } else {
                                    bastionSub("bridge", true).addProperty(side, RAMPART[i]);
                                }
                            }, SettingDocs.bridge(side)).after(() -> bastionChanged("bridge")).arrows().preview(StructurePreviews.kind("bastion", kind)));
                }
                break;
            default:
                break; // トレジャーは選ぶものなし
        }
    }

    static void setOrRemove(JsonObject o, String key, int v) {
        if (v <= 0) {
            o.remove(key);
        } else {
            o.addProperty(key, v);
        }
    }

    // ---- ネザー要塞

    /** 「(0, 0) からの距離」の右端(1〜32 チャンクの次の目盛り)= 指定なし。廃要塞が ON のときだけ選べる */
    static final int SPAWN_ANY = SeedConditionUi.FORTRESS_MAX_DISTANCE + 1;

    /**
     * ネザー要塞: 「(0, 0) からの距離」(within_chunks)と「廃要塞からの距離」(bastion_within_chunks)をいつも出し、
     * 廃要塞が OFF の間は廃要塞からの距離をグレーアウトする。
     * 前の形(廃要塞が ON のとき within_chunks = 廃要塞から、spawn_within_chunks = (0, 0) から)は、開いたときに直す
     */
    static void fortressRows(List<Row> rs) {
        final Structure st = SeedConditionUi.structure("fortress");
        final java.util.function.BooleanSupplier bastionOn = () -> goalFor(Dim.NETHER, "bastion", false) != null;
        migrateFortress(bastionOn.getAsBoolean());
        int start = rs.size();
        headRows(rs, Dim.NETHER, st, "ネザー要塞", "距離", "(0, 0)");
        rs.remove(rs.size() - 1); // 距離の行は下で作り直す
        final boolean on = bastionOn.getAsBoolean();
        final int max = on ? SPAWN_ANY : SeedConditionUi.FORTRESS_MAX_DISTANCE;
        rs.add(Row.slider("  (0, 0) からの距離", () -> {
                    JsonObject g = viewGoal(Dim.NETHER, "fortress");
                    return Math.max(1, Math.min(max, g == null ? SeedConditionUi.MID : intOf(g, "within_chunks", SeedConditionUi.MID)));
                }, v -> editGoal(Dim.NETHER, "fortress").addProperty("within_chunks", v), 1, max, 1,
                v -> v >= SPAWN_ANY ? "指定なし" : SeedConditionUi.distanceText(v),
                distanceDoc(netherOrigin(), st.name) + (on ? "\n" + Lang.t("右端は指定なしです。") : ""))
                .after(SeedPickerUi::save)
                .preview(StructurePreviews.plain(st.id)));
        rs.add(Row.slider("  廃要塞からの距離", () -> {
                    JsonObject g = viewGoal(Dim.NETHER, "fortress");
                    return Math.max(1, Math.min(SeedConditionUi.FORTRESS_MAX_DISTANCE,
                            g == null ? SeedConditionUi.MID : intOf(g, "bastion_within_chunks", SeedConditionUi.MID)));
                }, v -> editGoal(Dim.NETHER, "fortress").addProperty("bastion_within_chunks", v), 1, SeedConditionUi.FORTRESS_MAX_DISTANCE, 1,
                SeedConditionUi::distanceText, distanceDoc(noun("廃要塞"), st.name))
                .after(SeedPickerUi::save)
                .preview(StructurePreviews.plain(st.id))
                .when(bastionOn));
        biomeRow(rs, st, () -> cleanPrefs(editGoal(Dim.NETHER, "fortress"), st), false);
        dimFrom(rs, start + 1, () -> goalFor(Dim.NETHER, "fortress", false) != null);
    }

    /** 前の形のネザー要塞の距離を、今の形(within_chunks = (0, 0) から、bastion_within_chunks = 廃要塞から)に直す */
    static void migrateFortress(boolean bastionOn) {
        JsonObject g = viewGoal(Dim.NETHER, "fortress");
        if (g == null || g.has("bastion_within_chunks")) {
            return;
        }
        if (bastionOn) {
            g.addProperty("bastion_within_chunks", intOf(g, "within_chunks", SeedConditionUi.MID));
            g.addProperty("within_chunks", intOf(g, "spawn_within_chunks", SPAWN_ANY));
        } else {
            g.addProperty("bastion_within_chunks", SeedConditionUi.MID);
        }
        g.remove("spawn_within_chunks");
        save();
    }

    /** 廃要塞・ネザー要塞のバイオーム。見出しの行と、選ぶチップの行 */
    static void biomeRow(List<Row> rs, final Structure st, Runnable clean, boolean rule) {
        for (Param q : st.prefs) {
            if (!q.key.equals("biomes")) continue;
            Row head = Row.subhead("  " + q.label, q.doc).preview(StructurePreviews.plain(st.id));
            rs.add(rule ? head.rule() : head);
            rs.add(paramRow(() -> readPrefs(Dim.NETHER, st.id), () -> prefs(editGoal(Dim.NETHER, st.id), st.id, true), q,
                    "    ", q.doc, clean).preview(StructurePreviews.plain(st.id)));
        }
    }

    // ---- エンド

    /** スポーンの埋まり: なし(51)・オーバーハング(50)・o54〜o59 */
    static final int[] TOPS = {51, 50, 54, 55, 56, 57, 58, 59};

    /** 塔の高さの呼び方: 76 = s、79・82 = c、85〜91 = m、94〜103 = t */
    static String towerName(int h) {
        String p = h <= 76 ? "s" : h <= 82 ? "c" : h <= 91 ? "m" : "t";
        return p + h;
    }

    static String topName(int t) {
        return t == 51 ? "なし" : t == 50 ? "オーバーハング" : "o" + t;
    }
    static final int[] TOWERS = {76, 79, 82, 85, 88, 91, 94, 97, 100, 103};

    /** エンドのそのほか(create = 無ければ作る) */
    static JsonObject endExtra(String type, boolean create) {
        JsonObject o = SeedConditionUi.find(json, Dim.END, type);
        if (o == null && create) {
            o = new JsonObject();
            o.addProperty("type", type);
            SeedConditionUi.list(json, Dim.END).add(o);
        }
        return o;
    }

    /** 数の並び(tops / zero_heights)を1つ入れ替える。ON の間は最後の1つは外せない(空だとどのシードも合わない) */
    static void toggleInt(String type, String key, int v) {
        JsonObject o = endExtra(type, true);
        JsonArray a = o.has(key) ? o.getAsJsonArray(key) : new JsonArray();
        JsonArray b = new JsonArray();
        boolean had = false;
        for (JsonElement e : a) {
            if (e.getAsInt() == v) {
                had = true;
            } else {
                b.add(e.getAsInt());
            }
        }
        if (!had) {
            b.add(v);
        }
        if (b.size() == 0) {
            return;
        }
        o.add(key, b);
        tidyEnd();
        save();
    }

    /** 塔の高さ・スポーンの地形の ON/OFF: ON = 並びがある */
    static boolean endListOn(String type, String key) {
        JsonObject o = endExtra(type, false);
        return o != null && o.has(key);
    }

    /** OFF にするときは選んだ並びを覚えて消し、ON に戻すときはそれで戻す(覚えがなければ全部選んだ状態) */
    static void setEndList(String type, String key, int[] all, boolean on) {
        String mem = offKey(Dim.END, type + "/" + key);
        JsonObject off = offGoals();
        if (on) {
            JsonArray a = new JsonArray();
            if (off.has(mem) && off.get(mem).isJsonArray() && off.getAsJsonArray(mem).size() > 0) {
                a = ints(off.getAsJsonArray(mem));
                off.remove(mem);
                writeOffGoals();
            } else {
                for (int v : all) a.add(v);
            }
            endExtra(type, true).add(key, a);
        } else {
            JsonObject o = endExtra(type, false);
            if (o != null && o.has(key)) {
                off.add(mem, ints(o.getAsJsonArray(key)));
                writeOffGoals();
                o.remove(key);
            }
        }
        tidyEnd();
        save();
    }

    static JsonArray ints(JsonArray a) {
        JsonArray b = new JsonArray();
        for (JsonElement e : a) b.add(e.getAsInt());
        return b;
    }

    /** OFF の間のチップの見た目: OFF にしたときに選んでいた並び(覚えがなければ全部) */
    static boolean showsInt(String type, String key, int v) {
        if (endListOn(type, key)) return hasInt(type, key, v);
        String mem = offKey(Dim.END, type + "/" + key);
        JsonObject off = offGoals();
        if (!off.has(mem) || !off.get(mem).isJsonArray() || off.getAsJsonArray(mem).size() == 0) return true;
        for (JsonElement e : off.getAsJsonArray(mem)) if (e.getAsInt() == v) return true;
        return false;
    }

    static boolean hasInt(String type, String key, int v) {
        JsonObject o = endExtra(type, false);
        if (o == null || !o.has(key)) {
            return false;
        }
        for (JsonElement e : o.getAsJsonArray(key)) {
            if (e.getAsInt() == v) {
                return true;
            }
        }
        return false;
    }

    /** 中身のないエンドの条件を消す */
    static void tidyEnd() {
        JsonObject b = endExtra("end_spawn_buried", false);
        if (b != null && !b.has("tops")) {
            SeedConditionUi.remove(json, Dim.END, "end_spawn_buried");
        }
        JsonObject dr = endExtra("end_dragon", false);
        if (dr != null && !dr.has("side") && !dr.has("zero_heights") && !dr.has("path")) {
            SeedConditionUi.remove(json, Dim.END, "end_dragon");
        }
    }

    /** エンド(の並び): ドラゴンの向き → zero cycle の塔の高さ → スポーンの地形 */
    static void endRows(List<Row> rs) {
        rs.add(Row.choice("ドラゴンの向き", new String[]{"ランダム", "フロント", "バック"}, () -> {
            JsonObject o = endExtra("end_dragon", false);
            String side = o == null ? "" : text(o, "side", "");
            return side.equals("front") ? 1 : side.equals("back") ? 2 : 0;
        }, i -> {
            JsonObject o = endExtra("end_dragon", true);
            if (i == 0) {
                o.remove("side");
            } else {
                o.addProperty("side", i == 1 ? "front" : "back");
            }
            tidyEnd();
        }, SettingDocs.SEED_DRAGON).icon(icon(Items.DRAGON_HEAD)).after(SeedPickerUi::save).arrows()
                // 旋回(ダイアグナル/ストレート)は同じ行の右に並べる
                .and(Row.choice("ドラゴンの旋回", new String[]{"ランダム", "ダイアグナル", "ストレート"}, () -> {
            JsonObject o = endExtra("end_dragon", false);
            String path = o == null ? "" : text(o, "path", "");
            return path.equals("diagonal") ? 1 : path.equals("straight") ? 2 : 0;
        }, i -> {
            JsonObject o = endExtra("end_dragon", true);
            if (i == 0) {
                o.remove("path");
            } else {
                o.addProperty("path", i == 1 ? "diagonal" : "straight");
            }
            tidyEnd();
        }, SettingDocs.SEED_DRAGON).after(SeedPickerUi::save)));
        // 塔の高さ・スポーンの地形は廃要塞などと同じく ON/OFF 付き。OFF の間はチップをグレーアウト。
        // チップは m91 の後ろ・オーバーハングの後ろで改行
        rs.add(Row.toggle("zero cycle の塔の高さ", () -> endListOn("end_dragon", "zero_heights"),
                on -> setEndList("end_dragon", "zero_heights", TOWERS, on), SettingDocs.SEED_ZERO_TOWER).icon(icon(Items.OBSIDIAN)).rule());
        List<Chip> towers = new ArrayList<>();
        for (final int h : TOWERS) {
            Chip c = new Chip(towerName(h), SettingDocs.SEED_ZERO_TOWER,
                    () -> showsInt("end_dragon", "zero_heights", h), () -> toggleInt("end_dragon", "zero_heights", h));
            towers.add(h == 94 ? c.newLine() : c);
        }
        int towerRow = rs.size();
        rs.add(Row.chips(towers));
        dimFrom(rs, towerRow, () -> endListOn("end_dragon", "zero_heights"));
        rs.add(Row.toggle("スポーンの地形", () -> endListOn("end_spawn_buried", "tops"),
                on -> setEndList("end_spawn_buried", "tops", TOPS, on), SettingDocs.SEED_END_BURIED).icon(icon(Items.END_STONE)).rule());
        List<Chip> tops = new ArrayList<>();
        for (final int t : TOPS) {
            Chip c = new Chip(topName(t), SettingDocs.SEED_END_BURIED,
                    () -> showsInt("end_spawn_buried", "tops", t), () -> toggleInt("end_spawn_buried", "tops", t));
            tops.add(t == 54 ? c.newLine() : c);
        }
        int topRow = rs.size();
        rs.add(Row.chips(tops));
        dimFrom(rs, topRow, () -> endListOn("end_spawn_buried", "tops"));
    }

    /** 「そのほか」1つ(ON/OFF と中身)。中身は最初から出し、OFF の間はグレーアウト */
    static void extraRows(List<Row> rs, Dim d, Extra x) {
        int start = rs.size();
        rs.add(Row.toggle(x.name, () -> SeedConditionUi.find(json, d, x.type) != null, on -> {
            if (on) {
                if (SeedConditionUi.find(json, d, x.type) == null) {
                    SeedConditionUi.list(json, d).add(SeedConditionUi.freshExtra(x));
                }
            } else {
                SeedConditionUi.remove(json, d, x.type);
            }
            save();
        }, x.doc).icon(icon(x.type.equals("divine_fossil") ? Items.BONE_BLOCK : x.type.equals("nether_biome_at") ? Items.CRIMSON_NYLIUM : Items.PAPER)));
        for (Param q : x.params) {
            rs.add(paramRow(() -> {
                JsonObject o = SeedConditionUi.find(json, d, x.type);
                return o != null ? o : SeedConditionUi.freshExtra(x);
            }, () -> {
                JsonObject o = SeedConditionUi.find(json, d, x.type);
                if (o == null) {
                    o = SeedConditionUi.freshExtra(x);
                    SeedConditionUi.list(json, d).add(o);
                }
                return o;
            }, q, "  ", q.doc != null ? q.doc : x.doc, () -> {
            }));
        }
        dimFrom(rs, start + 1, () -> SeedConditionUi.find(json, d, x.type) != null); // OFF の間はグレーアウト
    }

    /** 目当ての中の、ある構造物のこだわり(create = 無ければ作る) */
    static JsonObject prefs(JsonObject g, String id, boolean create) {
        if (!g.has("prefs") || !g.get("prefs").isJsonObject()) {
            if (!create) {
                return null;
            }
            g.add("prefs", new JsonObject());
        }
        JsonObject all = g.getAsJsonObject("prefs");
        if (!all.has(id) || !all.get(id).isJsonObject()) {
            if (!create) {
                return null;
            }
            all.add(id, new JsonObject());
        }
        return all.getAsJsonObject(id);
    }

    /** 問わない値(OFF・0)と、空のこだわりを消す */
    static void cleanPrefs(JsonObject g, Structure st) {
        JsonObject p = prefs(g, st.id, false);
        if (p == null) {
            return;
        }
        for (Param q : st.prefs) {
            if (q.key.equals("ravine_assist") || q.key.equals("fix_ramparts")) continue;
            if (q.kind == SeedConditionUi.Kind.BOOL && p.has(q.key) && p.get(q.key).isJsonPrimitive()
                    && !SeedConditionUi.boolOf(p, q.key, false)) {
                p.remove(q.key); // OFF は書かない(書かなければ問わない)
            }
            if (q.kind == SeedConditionUi.Kind.INT && q.key.startsWith("min_") && q.def <= 0 && p.has(q.key) && intOf(p, q.key, 0) <= 0) {
                // 0 = 問わない は書かない。ただし初期値が 0 でないもの(海溝・溶岩湖・鉄など)は 0 を残す。
                // 消すと、書かれていない値に初期値を入れる処理(fillPrefs)で初期値に戻り、問わないにできなかった
                p.remove(q.key);
            }
        }
        if (p.entrySet().isEmpty()) {
            g.getAsJsonObject("prefs").remove(st.id);
        }
        if (g.has("prefs") && g.getAsJsonObject("prefs").entrySet().isEmpty()) {
            g.remove("prefs");
        }
    }

    /**
     * こだわり・そのほかの値1つの行。read は読むときの JSON(無ければ空)、write は書くときの JSON(無ければ作る)。
     * clean は値を変えた後の片付け(保存の前)
     */
    static Row paramRow(final Supplier<JsonObject> read, final Supplier<JsonObject> write, final Param p, String indent,
                                String doc, final Runnable clean) {
        Row r = paramRow0(read, write, p, indent, doc, clean);
        return p.preview != null ? r.preview(p.preview) : r;
    }

    static Row paramRow0(final Supplier<JsonObject> read, final Supplier<JsonObject> write, final Param p, String indent,
                                 String doc, final Runnable clean) {
        final String label = indent + p.label;
        final Runnable done = () -> {
            clean.run();
            save();
        };
        switch (p.kind) {
            case INT: {
                Row r = Row.slider(label, () -> intOf(read.get(), p.key, p.def), v -> write.get().addProperty(p.key, v), p.min, p.max, p.step,
                        v -> p.key.startsWith("min_") && v <= 0 ? Lang.t("問わない") : Lang.t("%s" + p.unit, v), doc).after(done);
                return r; // バーの位置は SeedPicker 全体でそろえる
            }
            case PERCENT:
                return Row.slider(label, () -> (int) Math.round(doubleOf(read.get(), p.key, p.def / 100.0D) * 100),
                        v -> write.get().addProperty(p.key, v / 100.0D), p.min, p.max, p.step, v -> Lang.t("%s%%以上", v), doc).after(done);
            case BOOL:
                return Row.toggle(label, () -> boolOf(read.get(), p.key, p.def != 0), v -> {
                    write.get().addProperty(p.key, v);
                    done.run();
                }, doc);
            case TRI:
                return Row.choice(label, new String[]{"問わない", "あり", "なし"},
                        () -> !read.get().has(p.key) ? 0 : boolOf(read.get(), p.key, false) ? 1 : 2, i -> {
                            if (i == 0) {
                                write.get().remove(p.key);
                            } else {
                                write.get().addProperty(p.key, i == 1);
                            }
                        }, doc).after(done);
            case CHOICE: {
                final String[] opts = new String[p.values.length + 1];
                opts[0] = "問わない";
                System.arraycopy(p.names, 0, opts, 1, p.names.length);
                return Row.choice(label, opts, () -> {
                    int i = indexOf(p.values, text(read.get(), p.key, ""));
                    return i < 0 ? 0 : i + 1;
                }, i -> {
                    if (i == 0) {
                        write.get().remove(p.key);
                    } else {
                        write.get().addProperty(p.key, p.values[i - 1]);
                    }
                }, doc).after(done);
            }
            default: {
                // 複数選択: チップ。何も選ばない = 問わない(型・バイオームなど)
                List<Chip> chips = new ArrayList<>();
                for (int i = 0; i < p.values.length; i++) {
                    final String v = p.values[i];
                    chips.add(new Chip(p.names[i], doc, () -> multi(read.get(), p.key).contains(v), () -> {
                        toggleMulti(write.get(), p.key, v);
                        done.run();
                    }));
                }
                // 説明のないチップ(村の種類など)は、乗せても説明欄を変えない
                return doc == null || doc.isEmpty() ? Row.chips(chips, "", null) : Row.chips(chips);
            }
        }
    }

    /**
     * 複数選択の値を1つ切り替える。古い書き方(1つの文字列の kind / biome)も読む。
     * バイオームは1つ要るので、最後の1つを消すときは何もしない(古い biome もそのまま残す)。
     * 型(kinds)は何も選ばない = 型を問わない。
     */
    static void toggleMulti(JsonObject o, String key, String value) {
        List<String> cur = multi(o, key);
        if (cur.contains(value)) {
            cur.remove(value);
        } else {
            cur.add(value);
        }
        if (cur.isEmpty()) {
            if (key.equals("biomes") && o.has("type")) {
                return; // ネザーに入る位置のバイオームは1つは要る(構造物のバイオームは、何も選ばない = 問わない)
            }
            o.remove(key);
        } else {
            o.add(key, toArray(cur));
        }
        if (key.equals("kinds")) {
            o.remove("kind");
        } else if (key.equals("biomes")) {
            o.remove("biome");
        }
    }

    static String autoName(JsonObject j) {
        return SeedConditionUi.autoName(j);
    }
}
