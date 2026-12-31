package dev.acedia.mcsrpractice.gui.ui;

import dev.acedia.mcsrpractice.Lang;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import net.minecraft.item.Item;
import net.minecraft.item.Items;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 「シードで遊ぶ」の条件の形。
 *
 * <pre>
 * 画面の形:
 *   次元ごとに「目当て」を並べる。目当て1つ = 構造物(並べたうちのどれか1つ)と、それについてのこだわり全部。
 *   目当てが2つ以上 = 全部満たす(目当てごとに別の構造物)。ほかに、次元ごとの「そのほか」(スポーンのバイオーム・divine など)。
 *   目当て1つに構造物1種類だけ、同じ構造物の目当ては1つの次元に1つだけ(オーバーワールド。fixGoals)。
 *   距離は 1〜16 チャンクの数だけで決める。表にないこだわり(のベッド・沈没船の向き・チェストの中身など)は読むときに消す
 * 保存の形(バックエンドの JSON):
 *   各次元 {"all": [ {"type": "goals_overworld" / "goals_nether", "goals": [...]}, そのほかの条件... ]}
 * </pre>
 *
 * こだわりは、構造物ごとの表(STRUCTURES)から画面を作る。新しいこだわりは表に1つ足す。
 * 画面で直せない形の条件(手で書いた JSON など)は表示だけ。
 */
final class SeedConditionUi {
    private SeedConditionUi() {
    }

    enum Dim {
        OVERWORLD("overworld", "オーバーワールド"), NETHER("nether", "ネザー"), END("end", "エンド");
        final String id;
        final String label;

        Dim(String id, String label) {
            this.id = id;
            this.label = label;
        }

        String goalsType() {
            return this == OVERWORLD ? "goals_overworld" : this == NETHER ? "goals_nether" : null;
        }
    }

    /** こだわりの型。「チェストに入っているもの」は別の行で扱う */
    enum Kind { INT, PERCENT, TRI, BOOL, CHOICE, MULTI }

    /** こだわり・そのほかの条件の値1つ */
    static final class Param {
        final String key;
        final String label;
        final Kind kind;
        int min;
        int max;
        int step = 1;
        int def;
        String unit = "";
        String[] values;
        String[] names;
        /** 廃要塞の型がこれ1つのときだけ出す(null = いつも) */
        String onlyKind;
        /** これが ON のときだけ出す(親のキー。null = いつも) */
        String parent;
        /** 説明の上に出す動く見本 */
        UiModel.Preview preview;
        /** この値だけの説明(null なら構造物の説明) */
        String doc;

        Param(String key, String label, Kind kind) {
            this.key = key;
            this.label = label;
            this.kind = kind;
        }

        static Param num(String key, String label, int min, int max, int step, int def, String unit) {
            Param p = new Param(key, label, Kind.INT);
            p.min = min;
            p.max = max;
            p.step = step;
            p.def = def;
            p.unit = unit;
            return p;
        }

        static Param pct(String key, String label, int min, int max, int def) {
            Param p = new Param(key, label, Kind.PERCENT);
            p.min = min;
            p.max = max;
            p.step = 5;
            p.def = def;
            return p;
        }

        static Param tri(String key, String label) {
            return new Param(key, label, Kind.TRI);
        }

        static Param bool(String key, String label, boolean def) {
            Param p = new Param(key, label, Kind.BOOL);
            p.def = def ? 1 : 0;
            return p;
        }

        static Param choice(String key, String label, String[] values, String[] names) {
            Param p = new Param(key, label, Kind.CHOICE);
            p.values = values;
            p.names = names;
            return p;
        }

        static Param multi(String key, String label, String[] values, String[] names) {
            Param p = new Param(key, label, Kind.MULTI);
            p.values = values;
            p.names = names;
            return p;
        }

        Param doc(String d) {
            doc = d;
            return this;
        }

        Param preview(UiModel.Preview p) {
            preview = p;
            return this;
        }

        Param under(String parentKey) {
            parent = parentKey;
            return this;
        }
    }

    // ------------------------------------------------------------ 構造物(目当てに置けるもの)

    static final class Structure {
        final String id;
        final Dim dim;
        final String name;
        final Item icon;
        final String doc;
        final List<Param> prefs = new ArrayList<>();
        /** 「チェストに入っているもの」の数え方の注記(村 = 鍛冶屋だけ) */
        String chestNote = "";

        Structure(String id, Dim dim, String name, Item icon, String doc) {
            this.id = id;
            this.dim = dim;
            this.name = name;
            this.icon = icon;
            this.doc = doc;
        }

        Structure add(Param p) {
            prefs.add(p);
            return this;
        }

    }

    static final String[] VILLAGE = {"plains", "desert", "savanna", "taiga", "snowy"};
    static final String[] VILLAGE_JA = {"平原", "砂漠", "サバンナ", "タイガ", "雪原"};
    static final String[] BASTION = {"housing", "stable", "treasure", "bridge"};
    static final String[] BASTION_JA = {"ハウジング", "ステーブル", "トレジャー", "ブリッジ"};
    static final String[] NETHER_BIOME = {"nether_wastes", "soul_sand_valley", "crimson_forest", "warped_forest", "basalt_deltas"};
    static final String[] NETHER_BIOME_JA = {"荒地", "ソウルサンドの谷", "真紅の森", "歪んだ森", "玄武岩デルタ"};
    /** 廃要塞のできるバイオーム(玄武岩デルタにはできない) */
    static final String[] BASTION_BIOME = {"nether_wastes", "soul_sand_valley", "crimson_forest", "warped_forest"};
    static final String[] BASTION_BIOME_JA = {"荒地", "ソウルサンドの谷", "真紅の森", "歪んだ森"};

    /** 手に入る食料の説明 */
    static final String FOOD_DOC = "チェスト内の食べ物の数を設定します。\n腐肉や効果付きのシチューなども1個として数えます。";

    static final List<Structure> STRUCTURES = Arrays.asList(
            // オーバーワールド
            new Structure("village", Dim.OVERWORLD, "村", Items.BELL, "")
                    .add(Param.multi("kinds", "村の種類", VILLAGE, VILLAGE_JA).preview(StructurePreviews.of("village")))
                    .add(Param.num("min_iron_total", "手に入る鉄の数", 0, 16, 1, 4, "個以上").doc("チェスト内の鉄インゴットの数を設定します。\nアイアンゴーレムの鉄の数は含みません。"))
                    .add(Param.num("min_hay", "俵の数", 0, 16, 1, 0, "個以上").doc("村にある干し草の俵の数を設定します。"))
                    .add(Param.num("min_lava_lakes", "近くの溶岩湖の数", 0, 8, 1, 2, "個以上").doc("地表にある溶岩湖の数です。\n近いものはまとめて1つと数えます。"))
                    .add(Param.num("lava_within", "範囲", 1, 16, 1, 8, "チャンク以内").under("min_lava_lakes").doc("構造物からの距離です。\n広げるほど確認に時間がかかります。")),
            new Structure("buried_treasure", Dim.OVERWORLD, "埋もれた宝", Items.HEART_OF_THE_SEA, "")
                    .add(Param.num("min_iron_total", "手に入る鉄の数", 0, 16, 1, 7, "個以上").doc("チェスト内の鉄インゴットの数を設定します。"))
                    .add(Param.num("min_food", "手に入る食料", 4, 8, 1, 6, "個以上").doc("チェスト内の食べ物の数を設定します。"))
                    .add(Param.num("min_ravines", "近くの海溝の数", 0, 8, 1, 2, "個以上").doc("溶岩のある海底渓谷の数です。\n近いものはまとめて1つと数えます。"))
                    .add(Param.bool("ravine_assist", "海溝を足す", false).under("min_ravines").doc(dev.acedia.mcsrpractice.gui.SettingDocs.SEED_RAVINE_ASSIST))
                    .add(Param.num("ravine_within", "範囲", 1, 16, 1, 8, "チャンク以内").under("min_ravines").doc("構造物からの距離です。\n広げるほど確認に時間がかかります。")),
            new Structure("shipwreck", Dim.OVERWORLD, "沈没船", Items.OAK_LOG, "")
                    .add(Param.num("min_iron_total", "手に入る鉄の数", 0, 16, 1, 7, "個以上").doc("チェスト内の鉄インゴットの数を設定します。\n鉄塊9個を鉄1個として数えます。"))
                    .add(Param.num("min_food", "手に入る食料", 0, 32, 1, 16, "個以上").doc(FOOD_DOC))
                    .add(Param.num("min_ravines", "近くの海溝の数", 0, 8, 1, 2, "個以上").doc("溶岩のある海底渓谷の数です。\n近いものはまとめて1つと数えます。"))
                    .add(Param.bool("ravine_assist", "海溝を足す", false).under("min_ravines").doc(dev.acedia.mcsrpractice.gui.SettingDocs.SEED_RAVINE_ASSIST))
                    .add(Param.num("ravine_within", "範囲", 1, 16, 1, 8, "チャンク以内").under("min_ravines").doc("構造物からの距離です。\n広げるほど確認に時間がかかります。")),
            new Structure("desert_pyramid", Dim.OVERWORLD, "ピラミッド", Items.CHISELED_SANDSTONE, "")
                    .add(Param.num("min_iron_total", "手に入る鉄の数", 0, 16, 1, 7, "個以上").doc("チェスト内の鉄インゴットの数を設定します。"))
                    .add(Param.num("min_food", "手に入る食料", 0, 32, 1, 16, "個以上").doc(FOOD_DOC))
                    .add(Param.num("min_lava_lakes", "近くの溶岩湖の数", 0, 8, 1, 2, "個以上").doc("地表にある溶岩湖の数です。\n近いものはまとめて1つと数えます。"))
                    .add(Param.num("lava_within", "範囲", 1, 16, 1, 8, "チャンク以内").under("min_lava_lakes").doc("構造物からの距離です。\n広げるほど確認に時間がかかります。")),
            new Structure("ruined_portal", Dim.OVERWORLD, "廃ポータル", Items.CRYING_OBSIDIAN, "")
                    .add(Param.num("min_iron_total", "手に入る鉄の数", 0, 16, 1, 3, "個以上").doc("チェスト内の鉄インゴットの数を設定します。\n鉄塊9個を鉄1個として数えます。"))
                    .add(Param.bool("completable", "すぐに完成可能", false)
                            .doc("チェストの黒曜石や溶岩とバケツで枠を完成でき、火打石と打ち金かファイヤーチャージが用意できる廃ポータルに限ります。"))
                    .add(Param.bool("looting_sword", "ドロップ増加の剣", false).doc("チェストにドロップ増加の付いた剣があるものに限ります。")),
            // ネザー: 廃要塞の型ごとのこだわりは画面で別に作る(SeedStructureRows.bastionRows)。ここは残すキーの一覧
            new Structure("bastion", Dim.NETHER, "廃要塞", Items.GOLD_BLOCK, "")
                    .add(Param.multi("kinds", "型", BASTION, BASTION_JA))
                    .add(Param.multi("biomes", "バイオーム", BASTION_BIOME, BASTION_BIOME_JA).doc("複数選択した場合はランダムで一つ選ばれます。\n何も選ばない場合は、バイオームを指定しません。"))
                    .add(Param.bool("fix_ramparts", "塁壁を固定", false).doc(dev.acedia.mcsrpractice.gui.SettingDocs.SEED_FIX_RAMPARTS))
                    .add(Param.bool("housing", "ハウジング", false))
                    .add(Param.bool("stable", "ステーブル", false))
                    .add(Param.bool("bridge", "ブリッジ", false))
                    .add(Param.num("min_obsidian_guaranteed", "黒曜石", 0, 64, 1, 0, "個以上"))
                    .add(Param.num("barter_ender_pearl", "エンダーパール", 0, 64, 1, 0, "個以上"))
                    .add(Param.num("barter_string", "糸", 0, 64, 1, 0, "個以上"))
                    .add(Param.num("barter_crying_obsidian", "泣く黒曜石", 0, 64, 1, 0, "個以上"))
                    .add(Param.num("barter_glowstone_dust", "グロウストーンダスト", 0, 64, 1, 0, "個以上"))
                    .add(Param.num("barter_fire_resistance", "耐火ポーション", 0, 64, 1, 0, "個以上"))
                    .add(Param.num("barter_soul_sand", "ソウルサンド", 0, 64, 1, 0, "個以上"))
                    .add(Param.num("barter_gravel", "砂利", 0, 64, 1, 0, "個以上")),
            new Structure("fortress", Dim.NETHER, "ネザー要塞", Items.NETHER_BRICKS, "")
                    .add(Param.multi("biomes", "バイオーム", NETHER_BIOME, NETHER_BIOME_JA).doc("複数選択した場合はランダムで一つ選ばれます。\n何も選ばない場合は、バイオームを指定しません。")));

    static Structure structure(String id) {
        for (Structure s : STRUCTURES) {
            if (s.id.equals(id)) {
                return s;
            }
        }
        return null;
    }

    static List<Structure> structures(Dim d) {
        List<Structure> l = new ArrayList<>();
        for (Structure s : STRUCTURES) {
            if (s.dim == d) {
                l.add(s);
            }
        }
        return l;
    }

    // ------------------------------------------------------------ チェストに入っているもの

    /** 選べるアイテム(練習で使うものだけ。足すときはここに1行) */
    static final String[][] ITEMS = {
            {"minecraft:obsidian", "黒曜石"},
            {"minecraft:iron_ingot", "鉄インゴット"},
            {"minecraft:iron_nugget", "鉄塊"},
            {"minecraft:flint_and_steel", "火打石と打ち金"},
            {"minecraft:fire_charge", "ファイヤーチャージ"},
            {"minecraft:tnt", "TNT"},
            {"minecraft:gold_ingot", "金インゴット"},
            {"minecraft:golden_apple", "金のリンゴ"},
            {"minecraft:golden_sword", "金の剣"},
            {"minecraft:golden_axe", "金の斧"},
            {"minecraft:golden_pickaxe", "金のツルハシ"},
            {"minecraft:filled_map", "宝の地図"},
    };

    // ------------------------------------------------------------ そのほか(構造物ではない条件)

    static final class Extra {
        final String type;
        final Dim dim;
        final String name;
        final String doc;
        final List<Param> params = new ArrayList<>();
        /** ワールドを作ってから確かめるか */
        boolean world;

        Extra(String type, Dim dim, String name, String doc) {
            this.type = type;
            this.dim = dim;
            this.name = name;
            this.doc = doc;
        }

        Extra world() {
            world = true;
            return this;
        }

        Extra add(Param p) {
            params.add(p);
            return this;
        }
    }

    static final List<Extra> EXTRAS = Arrays.asList(
            // エンド: 画面は SeedStructureRows.endRows で作る
            new Extra("end_spawn_buried", Dim.END, "スポーンの地形", "").world(),
            new Extra("end_dragon", Dim.END, "ドラゴン", "").world());

    static Extra extra(String type) {
        for (Extra e : EXTRAS) {
            if (e.type.equals(type)) {
                return e;
            }
        }
        return null;
    }

    static List<Extra> extras(Dim d) {
        List<Extra> l = new ArrayList<>();
        for (Extra e : EXTRAS) {
            if (e.dim == d) {
                l.add(e);
            }
        }
        return l;
    }

    // ------------------------------------------------------------ 距離

    /** 距離(チャンク)。1〜16 の数で決める */
    static final int MID = 8;
    /** オーバーワールドの構造物・廃要塞の距離の既定値 */
    static final int NEAR = 5;
    static final int MAX_DISTANCE = 16;
    /** ネザー要塞は 32 チャンクまで(廃要塞からも、スポーン地点からも) */
    static final int FORTRESS_MAX_DISTANCE = 32;

    static int maxDistance(String id) {
        return "fortress".equals(id) ? FORTRESS_MAX_DISTANCE : MAX_DISTANCE;
    }

    static int distance(JsonObject g) {
        return distance(g, false);
    }

    /** any = ネザー要塞で「指定なし」(SeedStructureRows.SPAWN_ANY)も選べるか(廃要塞が ON のとき) */
    private static int distance(JsonObject g, boolean any) {
        boolean fortress = strings(g, "structures").contains("fortress");
        int max = !fortress ? MAX_DISTANCE : any ? SeedStructureRows.SPAWN_ANY : FORTRESS_MAX_DISTANCE;
        return Math.max(1, Math.min(max, intOf(g, "within_chunks", fortress ? MID : NEAR)));
    }

    static String distanceText(int within) {
        return Lang.t("%sチャンク以内", within);
    }

    /** 親のこだわりが効いているか(ON か、0 より大きい数) */
    static boolean active(JsonObject p, String key) {
        if (p == null || !p.has(key) || !p.get(key).isJsonPrimitive()) {
            return false;
        }
        JsonPrimitive v = p.getAsJsonPrimitive(key);
        if (v.isBoolean()) {
            return v.getAsBoolean();
        }
        try {
            return v.getAsDouble() > 0;
        } catch (RuntimeException e) {
            return false;
        }
    }

    // ------------------------------------------------------------ JSON の形

    /** その次元の all の配列(無ければ作る) */
    static JsonArray list(JsonObject filter, Dim d) {
        if (!filter.has(d.id) || !filter.get(d.id).isJsonObject()) {
            JsonObject n = new JsonObject();
            n.add("all", new JsonArray());
            filter.add(d.id, n);
        }
        JsonObject n = filter.getAsJsonObject(d.id);
        if (!n.has("all")) {
            n.add("all", new JsonArray());
        }
        return n.getAsJsonArray("all");
    }

    /** 画面で直せる形か: 各次元が {"all": [...]} で、中は目当ての並び(1つ)と、そのほか(種類ごとに1つ)だけ */
    static boolean editable(JsonObject filter, Dim d) {
        if (!filter.has(d.id)) {
            return true;
        }
        JsonElement e = filter.get(d.id);
        if (!e.isJsonObject()) {
            return false;
        }
        JsonObject n = e.getAsJsonObject();
        if (n.entrySet().size() != 1 || !n.has("all") || !n.get("all").isJsonArray()) {
            return false;
        }
        List<String> seen = new ArrayList<>();
        for (JsonElement c : n.getAsJsonArray("all")) {
            if (!c.isJsonObject() || !c.getAsJsonObject().has("type")) {
                return false;
            }
            String type = c.getAsJsonObject().get("type").getAsString();
            if (seen.contains(type)) {
                return false;
            }
            seen.add(type);
            if (type.equals(d.goalsType())) {
                if (!goalsEditable(c.getAsJsonObject(), d)) {
                    return false;
                }
                continue;
            }
            Extra x = extra(type);
            if (x == null || x.dim != d) {
                return false;
            }
        }
        return true;
    }

    private static boolean goalsEditable(JsonObject g, Dim d) {
        if (!g.has("goals") || !g.get("goals").isJsonArray()) {
            return false;
        }
        for (JsonElement e : g.getAsJsonArray("goals")) {
            if (!e.isJsonObject()) {
                return false;
            }
            List<String> s = strings(e.getAsJsonObject(), "structures");
            if (s.isEmpty()) {
                return false;
            }
            for (String id : s) {
                Structure st = structure(id);
                if (st == null || st.dim != d) {
                    return false;
                }
            }
        }
        return true;
    }

    /** その次元の目当ての並び(add = 無ければ作る。作らないときは無ければ null) */
    static JsonArray goals(JsonObject filter, Dim d, boolean add) {
        if (d.goalsType() == null) {
            return null;
        }
        JsonObject g = find(filter, d, d.goalsType());
        if (g == null) {
            if (!add) {
                return null;
            }
            g = new JsonObject();
            g.addProperty("type", d.goalsType());
            g.add("goals", new JsonArray());
            list(filter, d).add(g);
        }
        return g.getAsJsonArray("goals");
    }

    /** all の中から種類で探す(無ければ null) */
    static JsonObject find(JsonObject filter, Dim d, String type) {
        if (!filter.has(d.id) || !filter.get(d.id).isJsonObject() || !filter.getAsJsonObject(d.id).has("all")) {
            return null;
        }
        for (JsonElement e : filter.getAsJsonObject(d.id).getAsJsonArray("all")) {
            if (e.isJsonObject() && type.equals(text(e.getAsJsonObject(), "type", ""))) {
                return e.getAsJsonObject();
            }
        }
        return null;
    }

    static void remove(JsonObject filter, Dim d, String type) {
        JsonArray a = list(filter, d);
        for (int i = a.size() - 1; i >= 0; i--) {
            JsonElement e = a.get(i);
            if (e.isJsonObject() && type.equals(text(e.getAsJsonObject(), "type", ""))) {
                a.remove(i);
            }
        }
    }

    /** 新しい目当て(村 / 廃要塞・近く) */
    static JsonObject freshGoal(Dim d) {
        JsonObject g = new JsonObject();
        JsonArray s = new JsonArray();
        s.add(d == Dim.OVERWORLD ? "village" : "bastion");
        g.add("structures", s);
        g.addProperty("within_chunks", NEAR);
        return g;
    }

    /** 新しく ON にした「そのほか」の既定値 */
    static JsonObject freshExtra(Extra x) {
        JsonObject o = new JsonObject();
        o.addProperty("type", x.type);
        for (Param p : x.params) {
            putDefault(o, p);
        }
        return o;
    }

    static void putDefault(JsonObject o, Param p) {
        if (p.kind == Kind.MULTI) {
            JsonArray a = new JsonArray();
            a.add(p.values[0]);
            o.add(p.key, a);
        } else if (p.kind == Kind.INT && !(p.key.startsWith("min_") && p.def <= 0)) {
            o.addProperty(p.key, p.def);
        } else if (p.kind == Kind.PERCENT) {
            o.addProperty(p.key, p.def / 100.0D);
        } else if (p.kind == Kind.BOOL) {
            o.addProperty(p.key, p.def != 0);
        }
    }

    /**
     * 保存の前に整える: 空の目当ての並び・空の次元を消す、ネザーの起点を決める
     * (次元ごとに別のシードでは、ネザーの起点をオーバーワールドに頼れないので (0, 0) にする。バックエンドの制約)
     */
    private static void removeKey(JsonElement e, String key) {
        if (e.isJsonArray()) {
            for (JsonElement v : e.getAsJsonArray()) removeKey(v, key);
        } else if (e.isJsonObject()) {
            e.getAsJsonObject().remove(key);
            for (Map.Entry<String, JsonElement> v : e.getAsJsonObject().entrySet()) removeKey(v.getValue(), key);
        }
    }

    static void normalize(JsonObject filter) {
        fixGoals(filter);
        boolean split = "split".equals(text(filter, "mode", "single"));
        for (Dim d : Dim.values()) {
            if (!filter.has(d.id) || !editable(filter, d)) {
                continue;
            }
            JsonArray a = list(filter, d);
            for (int i = a.size() - 1; i >= 0; i--) {
                JsonObject o = a.get(i).getAsJsonObject();
                String type = text(o, "type", "");
                // divine travel・ネザーに入る位置のバイオーム・ハウジングのダブルトリプルは画面にないので、条件に残っていても使わない
                if (type.equals("divine_fossil") || type.equals("nether_biome_at")) {
                    a.remove(i);
                    continue;
                }
                removeKey(o, "double_triple");
                if (type.equals(d.goalsType()) && o.getAsJsonArray("goals").size() == 0) {
                    a.remove(i);
                    continue;
                }
                if (d == Dim.NETHER && type.equals("goals_nether")) {
                    if (split) {
                        o.addProperty("from", "origin");
                    } else {
                        o.remove("from"); // 既定 = ネザーに入るあたり
                    }
                }
            }
            if (a.size() == 0) {
                filter.remove(d.id);
            }
        }
        dev.acedia.mcsrpractice.seed.SeedPlayOptions.applyMode(filter);
    }

    /**
     * 目当てを画面の形に直す。直したら true。
     * - 1つの目当てに構造物1種類・同じ構造物は1つの次元に1回まで。前の目当てを優先し、2種類以上あれば
     *   まだほかの目当てで使っていない最初の1つを残す。残せる構造物がない目当ては消す
     * - 距離は選べる範囲に収める
     * - 表にないこだわり(前の画面のもの)を消す
     */
    static boolean fixGoals(JsonObject filter) {
        boolean changed = false;
        for (Dim d : new Dim[]{Dim.OVERWORLD, Dim.NETHER}) {
            if (!editable(filter, d)) {
                continue;
            }
            JsonArray goals = goals(filter, d, false);
            if (goals == null) {
                continue;
            }
            boolean bastion = false;
            for (JsonElement e : goals) {
                bastion |= strings(e.getAsJsonObject(), "structures").contains("bastion");
            }
            List<String> used = new ArrayList<>();
            for (int i = 0; i < goals.size(); ) {
                JsonObject g = goals.get(i).getAsJsonObject();
                List<String> kinds = strings(g, "structures");
                String keep = null;
                for (String k : kinds) {
                    if (!used.contains(k)) {
                        keep = k;
                        break;
                    }
                }
                if (keep == null) {
                    goals.remove(i);
                    changed = true;
                    continue;
                }
                used.add(keep);
                if (kinds.size() != 1) {
                    setStructure(g, keep);
                    changed = true;
                }
                int w = intOf(g, "within_chunks", MID);
                if (w != distance(g, bastion) || !g.has("within_chunks")) {
                    g.addProperty("within_chunks", distance(g, bastion));
                    changed = true;
                }
                changed |= stripUnknown(g, structure(keep));
                changed |= fillPrefs(g, structure(keep));
                i++;
            }
            changed |= sortGoals(goals);
        }
        return changed;
    }

    /** 表(STRUCTURES)の順に並べる(廃要塞はネザー要塞より前)。並べ替えたら true */
    static boolean sortGoals(JsonArray goals) {
        List<JsonElement> l = new ArrayList<>();
        for (JsonElement e : goals) {
            l.add(e);
        }
        List<JsonElement> sorted = new ArrayList<>(l);
        sorted.sort(java.util.Comparator.comparingInt(e -> order(strings(e.getAsJsonObject(), "structures").isEmpty()
                ? "" : strings(e.getAsJsonObject(), "structures").get(0))));
        if (sorted.equals(l)) {
            return false;
        }
        for (int i = 0; i < sorted.size(); i++) {
            goals.set(i, sorted.get(i));
        }
        return true;
    }

    static int order(String id) {
        for (int i = 0; i < STRUCTURES.size(); i++) {
            if (STRUCTURES.get(i).id.equals(id)) {
                return i;
            }
        }
        return STRUCTURES.size();
    }

    /** 表にないこだわりを消す(kind は kinds の古い書き方なので残す)。消したら true */
    /**
     * 構造物のこだわりの数を、画面に出る値とそろえる: 無ければ初期値を書き、範囲の外なら範囲に収める。
     * 画面のバーは値が無いと初期値を出すので、書いておかないと見た目と探す条件がずれる
     */
    private static boolean fillPrefs(JsonObject g, Structure st) {
        if (st == null) {
            return false;
        }
        boolean changed = false;
        for (Param q : st.prefs) {
            if (q.kind != Kind.INT) {
                continue;
            }
            JsonObject all = g.has("prefs") && g.get("prefs").isJsonObject() ? g.getAsJsonObject("prefs") : null;
            JsonObject p = all != null && all.has(st.id) && all.get(st.id).isJsonObject() ? all.getAsJsonObject(st.id) : null;
            if (p == null || !p.has(q.key)) {
                // 0 は「問わない」と同じなので書かない(廃要塞の物々交換など)
                if (q.def > 0) {
                    if (all == null) {
                        all = new JsonObject();
                        g.add("prefs", all);
                    }
                    if (p == null) {
                        p = new JsonObject();
                        all.add(st.id, p);
                    }
                    p.addProperty(q.key, q.def);
                    changed = true;
                }
                continue;
            }
            int v = intOf(p, q.key, q.def), c = Math.max(q.min, Math.min(q.max, v));
            if (c != v) {
                p.addProperty(q.key, c);
                changed = true;
            }
        }
        return changed;
    }

    private static boolean stripUnknown(JsonObject g, Structure st) {
        if (st == null || !g.has("prefs") || !g.get("prefs").isJsonObject()) {
            return false;
        }
        JsonObject all = g.getAsJsonObject("prefs");
        if (!all.has(st.id) || !all.get(st.id).isJsonObject()) {
            return false;
        }
        JsonObject p = all.getAsJsonObject(st.id);
        List<String> known = new ArrayList<>();
        for (Param q : st.prefs) {
            known.add(q.key);
        }
        // カスタムのとき自動で書く生成補助のスイッチ(画面には出さない)
        known.addAll(Arrays.asList("loot_assist", "lava_assist", "clear_assist"));
        if (known.contains("kinds")) {
            known.add("kind");
        }
        List<String> drop = new ArrayList<>();
        for (Map.Entry<String, JsonElement> en : p.entrySet()) {
            if (!known.contains(en.getKey())) {
                drop.add(en.getKey());
            }
        }
        for (String k : drop) {
            p.remove(k);
        }
        if (p.entrySet().isEmpty()) {
            all.remove(st.id);
        }
        if (all.entrySet().isEmpty()) {
            g.remove("prefs");
        }
        return !drop.isEmpty();
    }

    /** 目当ての構造物を1つにする(ほかの構造物のこだわりは消す) */
    static void setStructure(JsonObject g, String id) {
        JsonArray a = new JsonArray();
        a.add(id);
        g.add("structures", a);
        if (g.has("prefs") && g.get("prefs").isJsonObject()) {
            JsonObject all = g.getAsJsonObject("prefs");
            List<String> drop = new ArrayList<>();
            for (java.util.Map.Entry<String, JsonElement> en : all.entrySet()) {
                if (!en.getKey().equals(id)) {
                    drop.add(en.getKey());
                }
            }
            for (String k : drop) {
                all.remove(k);
            }
            if (all.entrySet().isEmpty()) {
                g.remove("prefs");
            }
        }
    }

    static String nameOf(Param p, String value) {
        if (p.values != null) {
            for (int i = 0; i < p.values.length; i++) {
                if (p.values[i].equals(value)) {
                    return p.names[i];
                }
            }
        }
        return value;
    }

    /** 保存するときの名前(「村 ＋ 廃ポータル(すぐゲート) ＋ 廃要塞(ハウジング) ＋ divine」) */
    static String autoName(JsonObject filter) {
        List<String> parts = new ArrayList<>();
        for (Dim d : Dim.values()) {
            if (!editable(filter, d)) {
                parts.add(Lang.t("%s(ファイル)", Lang.t(d.label)));
                continue;
            }
            JsonArray goals = goals(filter, d, false);
            if (goals != null) {
                for (JsonElement e : goals) {
                    parts.add(goalShortName(e.getAsJsonObject()));
                }
            }
            if (!filter.has(d.id)) {
                continue;
            }
            for (JsonElement e : list(filter, d)) {
                Extra x = extra(text(e.getAsJsonObject(), "type", ""));
                if (x != null) {
                    parts.add(x.type.equals("divine_fossil") ? "divine travel" : Lang.t(x.name));
                }
            }
        }
        if (parts.isEmpty()) {
            return Lang.t("条件なし");
        }
        String s = String.join(" ＋ ", parts);
        return s.length() > 40 ? s.substring(0, 39) + "…" : s;
    }

    private static String goalShortName(JsonObject g) {
        List<String> names = new ArrayList<>();
        JsonObject prefs = g.has("prefs") && g.get("prefs").isJsonObject() ? g.getAsJsonObject("prefs") : new JsonObject();
        for (String s : strings(g, "structures")) {
            Structure st = structure(s);
            String n = st == null ? s : Lang.t(st.name);
            JsonObject p = prefs.has(s) ? prefs.getAsJsonObject(s) : null;
            if (p != null && st != null && s.equals("bastion") && p.has("kinds")) {
                List<String> l = new ArrayList<>();
                for (String v : strings(p, "kinds")) {
                    l.add(Lang.t(nameOf(st.prefs.get(0), v)));
                }
                n += "(" + String.join("/", l) + ")";
            } else if (p != null && s.equals("ruined_portal") && boolOf(p, "completable", false)) {
                n += Lang.t("(すぐゲート)");
            }
            names.add(n);
        }
        return String.join("/", names);
    }

    /** ワールドを作ってから確かめる条件が入っているか */
    static boolean needsWorld(JsonObject filter) {
        for (Dim d : Dim.values()) {
            if (!editable(filter, d)) {
                return true; // ファイルで書いた条件は分からないので、入っているものとして扱う
            }
            JsonArray goals = goals(filter, d, false);
            if (goals != null) {
                for (JsonElement e : goals) {
                    if (goalNeedsWorld(e.getAsJsonObject())) {
                        return true;
                    }
                }
            }
            if (!filter.has(d.id)) {
                continue;
            }
            for (JsonElement e : list(filter, d)) {
                Extra x = extra(text(e.getAsJsonObject(), "type", ""));
                if (x != null && x.world) {
                    return true;
                }
            }
        }
        return false;
    }

    /** バックエンド(GoalsCondition.Goal.needsWorld)と同じ: 型(kinds)以外のこだわりがあればワールドで確かめる */
    static boolean goalNeedsWorld(JsonObject g) {
        if (!g.has("prefs") || !g.get("prefs").isJsonObject()) {
            return false;
        }
        for (Map.Entry<String, JsonElement> e : g.getAsJsonObject("prefs").entrySet()) {
            if (!e.getValue().isJsonObject()) {
                continue;
            }
            for (Map.Entry<String, JsonElement> p : e.getValue().getAsJsonObject().entrySet()) {
                String k = p.getKey();
                if (k.equals("kinds") || k.equals("kind")) {
                    continue;
                }
                if (p.getValue().isJsonPrimitive() && p.getValue().getAsJsonPrimitive().isBoolean() && !p.getValue().getAsBoolean()) {
                    continue; // OFF のこだわりは問わない
                }
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------ JSON の小道具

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

    static boolean boolOf(JsonObject o, String key, boolean def) {
        try {
            return o.has(key) ? o.get(key).getAsBoolean() : def;
        } catch (RuntimeException e) {
            return def;
        }
    }

    /** 文字列か文字列の配列を読む(無ければ空) */
    static List<String> strings(JsonObject o, String key) {
        List<String> l = new ArrayList<>();
        JsonElement e = o.get(key);
        if (e == null || e.isJsonNull()) {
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
}
