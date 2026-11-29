package dev.acedia.mcsrpractice.seed.filter;

import dev.acedia.mcsrpractice.Lang;
import com.google.gson.*;

import dev.acedia.mcsrpractice.seed.verify.GenerationEvidence;
import dev.acedia.mcsrpractice.seed.verify.WorldInspector;

import net.minecraft.block.BlockState;
import net.minecraft.fluid.FluidState;
import net.minecraft.fluid.Fluids;
import net.minecraft.item.Item;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.tag.BlockTags;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.registry.Registry;
import net.minecraft.world.Heightmap;

import java.util.*;

/**
 * オーバーワールドの目当てのこだわり。どれもワールドを作ってから、その構造物について確かめる。
 *
 * <pre>
 * min_iron_total  手に入る鉄の数(チェストの鉄インゴット + 鉄塊 9個で1つ。アイアンゴーレムの分は数えない[])
 * min_food        手に入る食料(チェストに入っている食べられるものの個数の合計)
 * min_hay         俵の数(村の範囲の干し草の俵ブロック)
 * tree            スポーンか構造物から4チャンク以内に木(原木)がある(埋もれた宝はいつも確かめる。。ピラミッド・廃ポータルも )
 * looting_sword   チェストにドロップ増加の付いた剣がある
 * lava_within / min_lava_lakes   構造物から lava_within チャンク以内に、地表から見える溶岩湖が min_lava_lakes 個以上
 * ravine_within / min_ravines    構造物から ravine_within チャンク以内に、溶岩のある海底渓谷が min_ravines 個以上
 * </pre>
 *
 * 埋もれた宝は、こだわりに関係なくいつも次も確かめる(画面には出さない):
 *   スポーン地点と埋もれた宝のそれぞれのチャンクから 5 チャンク以内(チェビシェフ、11×11 チャンク)に、
 *   廃坑・海底遺跡・沈没船・廃ポータルの始まり(構造物の記録のあるチャンク。置かれない廃ポータルは数えない)と、
 *   スポナー部屋(スポナーの下が丸石か苔むした丸石)が無い。
 *
 * 溶岩湖・海底渓谷は、本物の生成処理が置いた溶岩の源(GenerationEvidence)を、近いもの(3ブロック以内)同士でまとめて1つと数える。
 *
 * 廃要塞:
 * <pre>
 * housing  {"double_triple": true, "left": "none"|"single"|"triple"}  塁壁がトリプル2つ・左の塁壁
 * stable   {"left"|"middle"|"right": "single"|"double"|"triple", "bottom_left"|"bottom_right": "good"|"bad"}
 *          レフト・ミドル・ライトの塁壁と、下の段の左右の壁(good = 金のある隙間 side_wall_1)。
 *          塁壁が並ぶ側の外から塁壁を正面に見たときの左・真ん中・右(向きを戻した座標で z が小さい方が左。ブリッジと同じ決め方)。
 *          古い設定の {"min_triple": n}(トリプルの数)・{"min_good_gaps": n}(good gap の数)も読める
 * bridge   {"left": "single"|"triple", "right": ...}  左右の塁壁(入口のテンプレートの向きで左右を決める。見た目での確認はまだ)
 * min_obsidian_guaranteed  確実に手に入る黒曜石= チェスト全部の黒曜石 + 手に入る金を全部交易したときの黒曜石。
 * barter_*  交易の最低保証。黒曜石と同じく、チェスト内の分 + 手に入る金を全部交易したときの分。
 *   交易の乱数はワールドごとに決まった並び(BarterRandom)なので、交易の分も確実。
 *   金 = チェストの金インゴット・金ブロック(9)と、置かれている金ブロック(9)。金塊は数えない。
 *   置かれている金ブロックは、ハウジングは 12 個、ブリッジは 16 個とする。ほかはトレジャーの宝物庫
 *   (bases/ の部品。マグマキューブのスポナーの側)の外にある数
 * </pre>
 */
public final class GoalExtras {
    public static final List<String> KEYS = Arrays.asList(
            "min_iron_total", "min_food", "min_hay", "tree", "looting_sword",
            "lava_within", "min_lava_lakes", "ravine_within", "min_ravines", "ravine_assist", "fix_ramparts",
            "loot_assist", "lava_assist", "clear_assist",
            "housing", "stable", "bridge", "min_obsidian_guaranteed",
            "barter_ender_pearl", "barter_string", "barter_crying_obsidian", "barter_glowstone_dust",
            "barter_fire_resistance", "barter_soul_sand", "barter_gravel", "biomes");

    private static final Map<String, List<String>> ALLOWED = new HashMap<>();
    /** 交易の最低保証で、置かれている金ブロックの数として使う数(ハウジング・ブリッジ) */
    static final int HOUSING_GOLD_BLOCKS = 12, BRIDGE_GOLD_BLOCKS = 16;
    /** 交易を数える上限(金がとても多いときに時間がかからないように) */
    private static final int GOLD_CAP = 600;

    static {
        // *_assist はカスタムのとき SeedPlayOptions が自動で書く生成補助
        ALLOWED.put("village", Arrays.asList("min_iron_total", "min_hay", "lava_within", "min_lava_lakes", "loot_assist", "lava_assist"));
        ALLOWED.put("buried_treasure", Arrays.asList("min_iron_total", "min_food", "tree", "ravine_within", "min_ravines", "ravine_assist",
                "loot_assist", "clear_assist"));
        ALLOWED.put("shipwreck", Arrays.asList("min_iron_total", "min_food", "ravine_within", "min_ravines", "ravine_assist", "loot_assist"));
        ALLOWED.put("desert_pyramid", Arrays.asList("min_iron_total", "min_food", "lava_within", "min_lava_lakes", "loot_assist", "lava_assist"));
        ALLOWED.put("ruined_portal", Arrays.asList("min_iron_total", "looting_sword", "loot_assist"));
        ALLOWED.put("bastion", Arrays.asList("housing", "stable", "bridge", "fix_ramparts", "min_obsidian_guaranteed",
                "barter_ender_pearl", "barter_string", "barter_crying_obsidian", "barter_glowstone_dust",
                "barter_fire_resistance", "barter_soul_sand", "barter_gravel", "biomes"));
        ALLOWED.put("fortress", Arrays.asList("biomes"));
    }

    /** 埋もれた宝で、スポーン地点と宝の周りに無いことを確かめる範囲(チャンク) */
    public static final int CLEAR_RANGE = 5;
    private static final List<net.minecraft.world.gen.feature.StructureFeature<?>> CLEAR_STRUCTURES = Arrays.asList(
            net.minecraft.world.gen.feature.StructureFeature.MINESHAFT, net.minecraft.world.gen.feature.StructureFeature.OCEAN_RUIN,
            net.minecraft.world.gen.feature.StructureFeature.SHIPWRECK, net.minecraft.world.gen.feature.StructureFeature.RUINED_PORTAL);

    /** 範囲の初期値と上限(チャンク。 8・16)。広いと生成するチャンクが増えて遅い(16 チャンクで 33×33) */
    public static final int RANGE_DEFAULT = 8, RANGE_MAX = 16, TREE_RANGE = 4;

    public static void validate(String kind, JsonObject p) {
        List<String> ok = ALLOWED.getOrDefault(kind, Collections.emptyList());
        for (String k : KEYS) {
            if (!p.has(k)) continue;
            if (!ok.contains(k)) throw new IllegalArgumentException(Lang.t("%s: この条件では使えない項目です: %s", kind, k));
            if (k.equals("biomes")) {
                // 構造物のあるバイオーム。廃要塞は玄武岩デルタにはできない
                if (kind.equals("bastion")) Parameters.choices(p, k, "nether_wastes", "soul_sand_valley", "crimson_forest", "warped_forest");
                else Parameters.choices(p, k, "nether_wastes", "soul_sand_valley", "crimson_forest", "warped_forest", "basalt_deltas");
                continue;
            }
            if (k.equals("tree") || k.equals("looting_sword") || k.endsWith("_assist") || k.equals("fix_ramparts")) {
                p.get(k).getAsBoolean();
                continue;
            }
            if (k.equals("housing") || k.equals("stable") || k.equals("bridge")) {
                JsonObject o = p.getAsJsonObject(k);
                for (Map.Entry<String, JsonElement> e : o.entrySet()) {
                    String n = e.getKey();
                    boolean ok2 = k.equals("housing") ? n.equals("double_triple") || n.equals("left")
                            : k.equals("stable") ? n.equals("min_triple") || n.equals("min_good_gaps")
                                    || n.equals("left") || n.equals("middle") || n.equals("right")
                                    || n.equals("bottom_left") || n.equals("bottom_right")
                            : n.equals("left") || n.equals("right");
                    if (!ok2) throw new IllegalArgumentException(Lang.t("%s: 対応していないパラメータです: %s", k, n));
                }
                if (k.equals("housing")) Parameters.choices(o, "left", "none", "single", "triple");
                if (k.equals("stable"))
                    for (String side : new String[]{"left", "middle", "right"}) Parameters.choices(o, side, "single", "double", "triple");
                if (k.equals("stable"))
                    for (String side : new String[]{"bottom_left", "bottom_right"}) Parameters.choices(o, side, "good", "bad");
                if (k.equals("bridge")) {
                    Parameters.choices(o, "left", "single", "triple");
                    Parameters.choices(o, "right", "single", "triple");
                }
                if (Parameters.integer(o, "min_triple", 0) > 3 || Parameters.integer(o, "min_good_gaps", 0) > 2)
                    throw new IllegalArgumentException(Lang.t("トリプルは3つ、good gapは2つまで指定できます。"));
                continue;
            }
            int v = Parameters.integer(p, k, 0);
            if (v < 0) throw new IllegalArgumentException(Lang.t("%sは0以上を指定してください。", k));
            if (k.endsWith("_within") && (v < 1 || v > RANGE_MAX))
                throw new IllegalArgumentException(Lang.t("%sは1〜%sチャンクを指定してください。", k, RANGE_MAX));
        }
    }

    public static boolean check(
            String kind,
            JsonObject p,
            EvaluationContext c,
            VanillaStructures.Hit h,
            WorldInspector.Snapshot s,
            JsonObject m) {
        boolean ok = true;
        if (kind.equals("bastion")) {
            return bastion(p, c, h, s, m);
        }
        if (Parameters.integer(p, "min_iron_total", 0) > 0) {
            VerificationProbe.key("key:min_iron_total");
            int iron = iron(s, kind.equals("village"));
            m.addProperty("iron_total", iron);
            ok &= iron >= Parameters.integer(p, "min_iron_total", 0);
            if (!ok) FailureReason.fail(m, "min_iron_total");
        }
        if (ok && Parameters.integer(p, "min_food", 0) > 0) {
            VerificationProbe.key("key:min_food");
            int food = food(s);
            m.addProperty("food", food);
            ok &= food >= Parameters.integer(p, "min_food", 0);
            if (!ok) FailureReason.fail(m, "min_food");
        }
        if (ok && Parameters.integer(p, "min_hay", 0) > 0) {
            VerificationProbe.key("key:min_hay");
            m.addProperty("hay_bales", s.hayBales);
            ok &= s.hayBales >= Parameters.integer(p, "min_hay", 0);
            if (!ok) FailureReason.fail(m, "min_hay");
        }
        if (ok && kind.equals("shipwreck") && Parameters.integer(p, "min_iron_total", 0) > 0) {
            VerificationProbe.key("key:iron_chest_open");
            boolean open = chestOpen(c.world(), s, "shipwreck_treasure");
            m.addProperty("iron_chest_open", open);
            ok = open;
            if (!ok) FailureReason.fail(m, "iron_chest_open");
        }
        if (ok && kind.equals("shipwreck") && Parameters.integer(p, "min_food", 0) > 0) {
            VerificationProbe.key("key:food_chest_open");
            boolean open = chestOpen(c.world(), s, "shipwreck_supply");
            m.addProperty("food_chest_open", open);
            ok = open;
            if (!ok) FailureReason.fail(m, "food_chest_open");
        }
        if (ok && Parameters.bool(p, "looting_sword", false)) {
            VerificationProbe.key("key:looting_sword");
            boolean sword = false;
            for (WorldInspector.Stack st : s.stacks)
                sword |= st.id.endsWith("_sword") && st.enchantments.getOrDefault("minecraft:looting", 0) > 0;
            m.addProperty("looting_sword", sword);
            ok = sword;
            if (!ok) FailureReason.fail(m, "looting_sword");
        }
        if (ok && kind.equals("ruined_portal") && usesChest(p)) {
            // 廃ポータルのチェストの上が塞がっていない(ブロックの種類を問わない)
            VerificationProbe.key("key:chest_open");
            boolean open = chestNotCovered(c.world(), s, "ruined_portal");
            m.addProperty("chest_open", open);
            ok = open;
            if (!ok) FailureReason.fail(m, "chest_open");
        }
        BlockPos center = new BlockPos(h.pos.x * 16 + 8, 64, h.pos.z * 16 + 8);
        boolean treasure = kind.equals("buried_treasure");
        if (ok && treasure) {
            // 生成の軽い構造物の記録から先に見て、スポナー部屋(地形まで生成する)は後
            VerificationProbe.key("key:clear_area");
            String found = clearStructures(c.world(), c.spawn(), center);
            if (found == null) found = clearSpawners(c.world(), c.spawn(), center);
            if (found != null) m.addProperty("nearby_structure", found);
            ok = found == null;
            if (!ok) FailureReason.fail(m, "clear_area");
        }
        // 埋もれた宝・ピラミッド・廃ポータルは、いつも近くに木があるものに限る
        boolean alwaysTree = treasure || kind.equals("desert_pyramid") || kind.equals("ruined_portal");
        if (ok && (alwaysTree || Parameters.bool(p, "tree", false))) {
            VerificationProbe.key("key:tree");
            boolean tree = hasTree(c.world(), c.spawn()) || hasTree(c.world(), center);
            m.addProperty("tree", tree);
            ok = tree;
            if (!ok) FailureReason.fail(m, "tree");
        }
        if (ok && Parameters.integer(p, "min_lava_lakes", 0) > 0) {
            VerificationProbe.key("key:min_lava_lakes");
            int n = clusters(c, center, Parameters.integer(p, "lava_within", RANGE_DEFAULT), "lava_pool", m, Parameters.integer(p, "min_lava_lakes", 0));
            m.addProperty("lava_lakes", n);
            ok = n >= Parameters.integer(p, "min_lava_lakes", 0);
            if (!ok) FailureReason.fail(m, "min_lava_lakes");
        }
        if (ok && Parameters.integer(p, "min_ravines", 0) > 0) {
            VerificationProbe.key("key:min_ravines");
            int n = clusters(c, center, Parameters.integer(p, "ravine_within", RANGE_DEFAULT), "underwater_ravine", m, Parameters.integer(p, "min_ravines", 0));
            m.addProperty("ravines", n);
            ok = n >= Parameters.integer(p, "min_ravines", 0);
            if (!ok) FailureReason.fail(m, "min_ravines");
        }
        return ok;
    }

    /** 廃要塞の型ごとのこだわりと、黒曜石の最低保証 */
    private static boolean bastion(JsonObject p, EvaluationContext c, VanillaStructures.Hit h, WorldInspector.Snapshot s, JsonObject m) {
        VerificationProbe.key("key:bastion_shape");
        int triples = 0;
        List<String> kinds = new ArrayList<>();
        for (WorldInspector.PieceInfo r : s.ramparts) {
            kinds.add(r.rampartKind());
            if (r.rampartKind().equals("triple")) triples++;
        }
        int goodGaps = 0;
        for (WorldInspector.PieceInfo r : s.parts)
            if (r.template.endsWith("hoglin_stable/walls/side_wall_1")) goodGaps++;
        m.addProperty("triple_count", triples);
        m.addProperty("good_gap_count", goodGaps);
        String v = h.variant == null ? "" : h.variant;
        if (v.equals("housing") && p.has("housing") && Parameters.bool(p.getAsJsonObject("housing"), "double_triple", false)
                && triples < 2) return FailureReason.fail(m, "housing.double_triple");
        if (v.equals("housing") && p.has("housing") && p.getAsJsonObject("housing").has("left")) {
            // レフトの塁壁(WorldInspector.Snapshot.housingLeft)
            String left = s.housingLeft();
            m.addProperty("housing_left", left);
            if (!left.equals(p.getAsJsonObject("housing").get("left").getAsString())) return FailureReason.fail(m, "housing.left");
        }
        if (v.equals("stable") && p.has("stable")) {
            JsonObject o = p.getAsJsonObject("stable");
            if (triples < Parameters.integer(o, "min_triple", 0)) return FailureReason.fail(m, "stable.min_triple");
            // レフト・ミドル・ライト。塁壁は向きを戻した z の順(WorldInspector)。チェスト2つの塁壁はダブル
            List<String> stableKinds = new ArrayList<>();
            for (String k : kinds) stableKinds.add(k.equals("lantern") ? "double" : k);
            m.add("rampart_kinds", dev.acedia.mcsrpractice.seed.SeedFiles.JSON.toJsonTree(stableKinds));
            String[] sides = {"left", "middle", "right"};
            for (int i = 0; i < 3; i++)
                if (o.has(sides[i]) && (stableKinds.size() < 3 || !stableKinds.get(i).equals(o.get(sides[i]).getAsString())))
                    return FailureReason.fail(m, "stable." + sides[i]);
            // 下の段の左右の壁。部品は向きを戻した z の順(WorldInspector)。side_wall_1 がグッド
            List<String> gaps = new ArrayList<>();
            for (WorldInspector.PieceInfo r : s.parts)
                if (r.template.contains("hoglin_stable/walls/side_wall_")) gaps.add(r.template.endsWith("side_wall_1") ? "good" : "bad");
            m.add("bottom_walls", dev.acedia.mcsrpractice.seed.SeedFiles.JSON.toJsonTree(gaps));
            String[] bottoms = {"bottom_left", "bottom_right"};
            for (int i = 0; i < 2; i++)
                if (o.has(bottoms[i]) && (gaps.size() < 2 || !gaps.get(i).equals(o.get(bottoms[i]).getAsString())))
                    return FailureReason.fail(m, "stable." + bottoms[i]);
            if (goodGaps < Parameters.integer(o, "min_good_gaps", 0)) return FailureReason.fail(m, "stable.min_good_gaps");
        }
        if (v.equals("bridge") && p.has("bridge")) {
            JsonObject o = p.getAsJsonObject("bridge");
            m.add("rampart_kinds", dev.acedia.mcsrpractice.seed.SeedFiles.JSON.toJsonTree(kinds));
            if (o.has("left") && (kinds.size() < 1 || !kinds.get(0).equals(o.get("left").getAsString()))) return FailureReason.fail(m, "bridge.left");
            if (o.has("right") && (kinds.size() < 2 || !kinds.get(1).equals(o.get("right").getAsString()))) return FailureReason.fail(m, "bridge.right");
        }
        boolean barter = p.has("min_obsidian_guaranteed");
        for (String[] it : dev.acedia.mcsrpractice.seed.BarterRandom.ITEMS) barter |= p.has(it[0]);
        if (barter) {
            VerificationProbe.key("key:barter_all");
            // 置かれている金ブロックは、ハウジング・ブリッジは決まった数(HOUSING_GOLD_BLOCKS・BRIDGE_GOLD_BLOCKS)、
            // ほかは宝物庫の外の数
            int placed = v.equals("housing") ? HOUSING_GOLD_BLOCKS : v.equals("bridge") ? BRIDGE_GOLD_BLOCKS : s.goldOutsideVault;
            m.addProperty("gold_blocks_for_barter", placed);
            int gold = s.item("minecraft:gold_ingot") + s.item("minecraft:gold_block") * 9
                    + placed * 9; // 金塊は数えない
            Map<String, Integer> got = dev.acedia.mcsrpractice.seed.BarterRandom.simulateAll(c.world(), c.seed(), Math.min(GOLD_CAP, gold));
            m.addProperty("gold_for_barter", gold);
            m.add("bartered", dev.acedia.mcsrpractice.seed.SeedFiles.JSON.toJsonTree(got));
            if (p.has("min_obsidian_guaranteed")) {
                int chest = s.item("minecraft:obsidian");
                int bartered = got.getOrDefault("minecraft:obsidian", 0);
                m.addProperty("obsidian_chests", chest);
                m.addProperty("obsidian_bartered", bartered);
                m.addProperty("obsidian_guaranteed", chest + bartered);
                if (chest + bartered < Parameters.integer(p, "min_obsidian_guaranteed", 0)) return FailureReason.fail(m, "min_obsidian_guaranteed");
            }
            // 交易の最低保証(チェスト内の分 + 交易で出る分)
            for (String[] it : dev.acedia.mcsrpractice.seed.BarterRandom.ITEMS)
                if (p.has(it[0]) && s.item(it[1]) + got.getOrDefault(it[1], 0) < Parameters.integer(p, it[0], 0)) return FailureReason.fail(m, it[0]);
        }
        return true;
    }

    /** チェストの鉄インゴット + 鉄塊/9(切り捨て)。 アイアンゴーレムの分は足さない(village は呼び出し側との互換のため残す) */
    static int iron(WorldInspector.Snapshot s, boolean village) {
        int n = s.item("minecraft:iron_ingot") + s.item("minecraft:iron_nugget") / 9;
        return n;
    }

    /** 地形の石(鉱石を含む)。沈没船が地形に埋まると、チェストの上がこれで塞がる */
    private static final Set<String> TERRAIN_STONE = new HashSet<>(Arrays.asList(
            "stone", "granite", "diorite", "andesite", "coal_ore", "iron_ore", "gold_ore", "redstone_ore",
            "lapis_ore", "diamond_ore", "emerald_ore", "infested_stone"));

    /** その種類のチェストがすべて、上を地形の石で塞がれていない(チェストがなければ false) */
    static boolean chestOpen(ServerWorld w, WorldInspector.Snapshot s, String table) {
        boolean any = false;
        for (JsonElement e : s.chests) {
            JsonObject r = e.getAsJsonObject();
            if (!r.get("table").getAsString().endsWith(table)) continue;
            any = true;
            BlockPos above = new BlockPos(r.get("x").getAsInt(), r.get("y").getAsInt() + 1, r.get("z").getAsInt());
            if (TERRAIN_STONE.contains(Registry.BLOCK.getId(w.getBlockState(above).getBlock()).getPath())) return false;
        }
        return any;
    }

    /** 廃ポータルのこだわりがチェストの中身を使うか(鉄・食料・すぐに完成可能・ドロップ増加の剣) */
    private static boolean usesChest(JsonObject p) {
        return Parameters.integer(p, "min_iron_total", 0) > 0 || Parameters.integer(p, "min_food", 0) > 0
                || Parameters.bool(p, "completable", false) || Parameters.bool(p, "looting_sword", false);
    }

    /**
     * その種類のチェストがすべて、上を塞がれていない(チェストがなければ false)。
     * 塞ぐのはゲームと同じく、上が固いブロック(ChestBlock の判定と同じ isSolidBlock)のとき。種類は問わない
     */
    static boolean chestNotCovered(ServerWorld w, WorldInspector.Snapshot s, String table) {
        boolean any = false;
        for (JsonElement e : s.chests) {
            JsonObject r = e.getAsJsonObject();
            if (!r.get("table").getAsString().endsWith(table)) continue;
            any = true;
            BlockPos above = new BlockPos(r.get("x").getAsInt(), r.get("y").getAsInt() + 1, r.get("z").getAsInt());
            if (w.getBlockState(above).isSolidBlock(w, above)) return false;
        }
        return any;
    }

    /** チェストに入っている食べられるもの(腐った肉・クモの目なども)の個数 */
    static int food(WorldInspector.Snapshot s) {
        int n = 0;
        for (WorldInspector.Stack st : s.stacks) {
            Item item = Registry.ITEM.get(new Identifier(st.id));
            if (item.isFood()) n += st.count;
        }
        return n;
    }

    /**
     * スポーン地点・宝のチャンクから CLEAR_RANGE チャンク以内に始まり(構造物の記録があるチャンク)がある、
     * 廃坑・海底遺跡・沈没船・廃ポータルの名前(無ければ null)。構造物の始まりまで生成すれば分かるので軽い
     */
    static String clearStructures(ServerWorld w, BlockPos spawn, BlockPos center) {
        for (BlockPos o : new BlockPos[]{spawn, center}) {
            int ox = o.getX() >> 4, oz = o.getZ() >> 4;
            for (int cx = ox - CLEAR_RANGE; cx <= ox + CLEAR_RANGE; cx++)
                for (int cz = oz - CLEAR_RANGE; cz <= oz + CLEAR_RANGE; cz++) {
                    dev.acedia.mcsrpractice.seed.verify.VerificationCancel.check();
                    net.minecraft.world.chunk.Chunk ch = w.getChunk(cx, cz, net.minecraft.world.chunk.ChunkStatus.STRUCTURE_STARTS);
                    for (net.minecraft.world.gen.feature.StructureFeature<?> f : CLEAR_STRUCTURES) {
                        net.minecraft.structure.StructureStart<?> st = ch.getStructureStart(f);
                        if (st == null || !st.hasChildren()) continue;
                        if (f == net.minecraft.world.gen.feature.StructureFeature.RUINED_PORTAL && !portalPlaced(st)) continue;
                        return clearName(f);
                    }
                }
        }
        return null;
    }

    /** 記録はあるが、ブロックとしては置かれない廃ポータルは数えない(WorldInspector.placed と同じ) */
    private static boolean portalPlaced(net.minecraft.structure.StructureStart<?> st) {
        for (net.minecraft.structure.StructurePiece p : st.getChildren()) {
            if (!(p instanceof net.minecraft.structure.RuinedPortalStructurePiece)) continue;
            net.minecraft.nbt.CompoundTag tag = p.getTag();
            int cx = tag.getInt("TPX") >> 4, cz = tag.getInt("TPZ") >> 4;
            net.minecraft.util.math.BlockBox b = p.getBoundingBox();
            if (cx < (b.minX >> 4) || cx > (b.maxX >> 4) || cz < (b.minZ >> 4) || cz > (b.maxZ >> 4)) return false;
        }
        return true;
    }

    private static String clearName(net.minecraft.world.gen.feature.StructureFeature<?> f) {
        if (f == net.minecraft.world.gen.feature.StructureFeature.MINESHAFT) return "mineshaft";
        if (f == net.minecraft.world.gen.feature.StructureFeature.OCEAN_RUIN) return "ocean_ruin";
        if (f == net.minecraft.world.gen.feature.StructureFeature.SHIPWRECK) return "shipwreck";
        return "ruined_portal";
    }

    /**
     * スポーン地点・宝のチャンクから CLEAR_RANGE チャンク以内にスポナー部屋があれば "dungeon"(地形まで生成する)。
     * スポナー部屋は、スポナーの下が丸石か苔むした丸石のもの(廃坑のクモのスポナーは数えない)
     */
    static String clearSpawners(ServerWorld w, BlockPos spawn, BlockPos center) {
        for (BlockPos o : new BlockPos[]{spawn, center}) {
            int ox = o.getX() >> 4, oz = o.getZ() >> 4;
            for (int cx = ox - CLEAR_RANGE; cx <= ox + CLEAR_RANGE; cx++)
                for (int cz = oz - CLEAR_RANGE; cz <= oz + CLEAR_RANGE; cz++) {
                    dev.acedia.mcsrpractice.seed.verify.VerificationCancel.check();
                    for (net.minecraft.block.entity.BlockEntity be : w.getChunk(cx, cz).getBlockEntities().values()) {
                        if (!(be instanceof net.minecraft.block.entity.MobSpawnerBlockEntity)) continue;
                        net.minecraft.block.Block below = w.getBlockState(be.getPos().down()).getBlock();
                        if (below == net.minecraft.block.Blocks.COBBLESTONE || below == net.minecraft.block.Blocks.MOSSY_COBBLESTONE) return "dungeon";
                    }
                }
        }
        return null;
    }

    /** center のチャンクから TREE_RANGE チャンク以内に、海面より上の原木があるか */
    static boolean hasTree(ServerWorld w, BlockPos center) {
        int ox = center.getX() >> 4, oz = center.getZ() >> 4;
        BlockPos.Mutable q = new BlockPos.Mutable();
        for (int cx = ox - TREE_RANGE; cx <= ox + TREE_RANGE; cx++)
            for (int cz = oz - TREE_RANGE; cz <= oz + TREE_RANGE; cz++) {
                dev.acedia.mcsrpractice.seed.verify.VerificationCancel.check();
                w.getChunk(cx, cz);
                for (int x = cx * 16; x < cx * 16 + 16; x++)
                    for (int z = cz * 16; z < cz * 16 + 16; z++) {
                        int top = w.getTopY(Heightmap.Type.WORLD_SURFACE, x, z);
                        for (int y = top; y >= Math.max(62, top - 12); y--) {
                            BlockState b = w.getBlockState(q.set(x, y, z));
                            if (b.isIn(BlockTags.LOGS)) return true;
                        }
                    }
            }
        return false;
    }

    /**
     * center のチャンクから within チャンク以内(チェビシェフ)にある溶岩の源を、近いもの同士でまとめた数。
     * 地表から見えるもの(溶岩湖 = 上が空いている、海底渓谷 = 海の底まで開いている)だけ数える
     */
    static int clusters(EvaluationContext c, BlockPos center, int within, String kind, JsonObject m) {
        return clusters(c, center, within, kind, m, Integer.MAX_VALUE);
    }

    private static int clusters(EvaluationContext c, BlockPos center, int within, String kind, JsonObject m, int required) {
        ServerWorld w = c.world();
        int ox = center.getX() >> 4, oz = center.getZ() >> 4;
        GenerationEvidence.enable(c.seed());
        boolean complete = true;
        for (int cx = ox - within; cx <= ox + within; cx++)
            for (int cz = oz - within; cz <= oz + within; cz++) {
                dev.acedia.mcsrpractice.seed.verify.VerificationCancel.check();
                w.getChunk(cx, cz);
                complete &= GenerationEvidence.covered(c.seed(), cx, cz);
            }
        if (!complete) m.addProperty(kind + "_incomplete", true);
        Set<BlockPos> sources = GenerationEvidence.sources(c.seed(), kind);
        sources.removeIf(p -> {
            int cx = p.getX() >> 4, cz = p.getZ() >> 4;
            if (Math.abs(cx - ox) > within || Math.abs(cz - oz) > within) return true;
            FluidState f = w.getFluidState(p);
            return f.getFluid() != Fluids.LAVA || !f.isStill();
        });
        // 生成を全て終え、つながりが変わらない集合になってから数える。途中の生成で打ち切ると後で渓谷がつながる。
        int stopAt = VerificationTuning.enabled() ? required : Integer.MAX_VALUE;
        int count = FrozenComponents.count(sources, p -> kind.equals("lava_pool")
                ? w.getTopY(Heightmap.Type.WORLD_SURFACE, p.getX(), p.getZ()) <= p.getY() + 1
                : w.getTopY(Heightmap.Type.OCEAN_FLOOR, p.getX(), p.getZ()) <= 11, stopAt);
        if (stopAt != Integer.MAX_VALUE && count >= stopAt) m.addProperty(kind + "_count_at_least", true);
        return count;
    }

    /** 構造物のチャンクから radius チャンク以内の、地表から見える溶岩湖の数(生成補助で足りない分を測る) */
    public static int naturalLavaLakes(EvaluationContext c, int cx, int cz, int radius) {
        return clusters(c, new BlockPos(cx * 16 + 8, 64, cz * 16 + 8), radius, "lava_pool", new JsonObject());
    }

    public static int naturalRavines(EvaluationContext c, int cx, int cz, int radius) {
        return clusters(c, new BlockPos(cx * 16 + 8, 64, cz * 16 + 8), radius, "underwater_ravine", new JsonObject());
    }

    private GoalExtras() {}
}
