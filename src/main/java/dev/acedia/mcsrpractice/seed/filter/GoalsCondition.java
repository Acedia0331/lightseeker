package dev.acedia.mcsrpractice.seed.filter;

import dev.acedia.mcsrpractice.Lang;
import com.google.gson.*;

import dev.acedia.mcsrpractice.seed.*;
import dev.acedia.mcsrpractice.seed.verify.WorldInspector;

import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;

import java.util.*;

/**
 * 「目当て」の並び。画面の「シードで遊ぶ」が作る条件で、1つの次元に1つ置く。
 *
 * <pre>
 * {"type": "goals_overworld", "from": "spawn", "goals": [
 *   {"structures": ["village", "shipwreck"], "within_chunks": 4,
 *    "prefs": {"village": {"kinds": ["plains"], "min_beds": 3,
 *                          "chest_items": [{"item": "minecraft:iron_ingot", "min": 3}]}}},
 *   {"structures": ["ruined_portal"], "within_chunks": 8,
 *    "prefs": {"ruined_portal": {"completable": true}}}
 * ]}
 * </pre>
 *
 * <ul>
 *   <li>1つの目当て = 構造物(並べたうちのどれか1つ)と、それについてのこだわり全部。距離とこだわりを<b>同じ1つの構造物</b>で満たす
 *   <li>目当てが2つ以上 = 全部満たす。目当てごとに<b>別々の構造物</b>を使う(「村が2つ」= 違う村が2つ)。
 *       近い順に割り当てて、だめなら戻ってほかの組み合わせを試すので、割り当ての順番で取りこぼさない
 *   <li>オーバーワールドで、上に置いた廃ポータルの目当てに当たった廃ポータルが、ネザーの距離の起点になる
 *   <li>ネザーは、(0, 0) から「先に行く目当てに選んだ構造物の距離 + {@link #CLEAR_MARGIN}」チャンク以内に、目当てに選ばなかった廃要塞・ネザー要塞があれば不合格
 *       (反応を追って、目当てではないほうへ行ってしまうため)。先に行く目当て = (0, 0) からの距離の指定が一番短い目当て
 *   <li>ネザーは、(0, 0) → 先に行く目当て → 残りの目当て(近い順)と移動する間の地形も見る。どれか 1 つの区間でも
 *       {@link NetherTerrain#LIMIT} 点以上(埋まっている所が多いなど)なら不合格
 *   <li>ネザー要塞の目当てに "from_bastion": true があり、前に廃要塞の目当てがあれば、距離はその廃要塞から測る
 * </ul>
 *
 * こだわりの中身は、今までの条件(village_detail など)の判定をそのまま使う。
 */
public final class GoalsCondition implements SeedCondition {
    /** こだわりのうち、ワールドを作らなくても(バイオームまでで)決まるもの */
    private static final Set<String> PLACEMENT_KEYS = new HashSet<>(Arrays.asList("kinds", "kind", "biomes"));

    /** 目当てに置ける構造物と、こだわりの判定に使う今までの条件 */
    private static final Map<String, String> DETAIL_TYPE = new LinkedHashMap<>();

    static {
        DETAIL_TYPE.put("village", "village_detail");
        DETAIL_TYPE.put("buried_treasure", "buried_treasure_detail");
        DETAIL_TYPE.put("shipwreck", "shipwreck_detail");
        DETAIL_TYPE.put("desert_pyramid", "desert_pyramid_detail");
        DETAIL_TYPE.put("ruined_portal", "ruined_portal_completable");
        DETAIL_TYPE.put("bastion", "bastion_detail");
        DETAIL_TYPE.put("fortress", null);
    }

    private static final List<String> OVERWORLD =
            Arrays.asList("village", "buried_treasure", "shipwreck", "desert_pyramid", "ruined_portal");
    private static final List<String> NETHER = Arrays.asList("bastion", "fortress");

    /** 目当てではない廃要塞・ネザー要塞がないことを確かめる範囲。先に行く目当てに選んだ構造物の距離に足す(チャンク) */
    public static final int CLEAR_MARGIN = 5;

    static String detailType(String kind) { return DETAIL_TYPE.get(kind); }

    private final SeedDimension dimension;

    public GoalsCondition(SeedDimension d) {
        dimension = d;
    }

    public String type() {
        return type(dimension);
    }

    public static String type(SeedDimension d) {
        return d == SeedDimension.OVERWORLD ? "goals_overworld" : "goals_nether";
    }

    public SeedDimension dimension() {
        return dimension;
    }

    public String description() {
        return "目当ての構造物(距離とこだわりを同じ構造物で、目当てごとに別の構造物で)";
    }

    /** オーバーワールドの目当てに廃ポータルがあるか(ネザーの起点が決まるのを待つかどうか) */
    public static boolean hasPortalGoal(JsonObject rule) {
        if (!rule.has("goals")) return false;
        for (JsonElement g : rule.getAsJsonArray("goals"))
            if (Parameters.strings(g.getAsJsonObject(), "structures").contains("ruined_portal"))
                return true;
        return false;
    }

    // ---- 確かめる ----

    public void validate(JsonObject r) {
        Parameters.validateCommon(r);
        for (Map.Entry<String, JsonElement> e : r.entrySet())
            if (!Arrays.asList("type", "from", "goals").contains(e.getKey()))
                throw new IllegalArgumentException(Lang.t("%s: 対応していないパラメータです: %s", type(), e.getKey()));
        if (!r.has("goals") || !r.get("goals").isJsonArray())
            throw new IllegalArgumentException(Lang.t("%s: goals(目当ての並び)を指定してください。", type()));
        JsonArray goals = r.getAsJsonArray("goals");
        if (goals.size() > 8) throw new IllegalArgumentException(Lang.t("目当ては1つの次元につき8つまで指定できます。"));
        List<String> allowed = dimension == SeedDimension.OVERWORLD ? OVERWORLD : NETHER;
        for (JsonElement ge : goals) {
            JsonObject g = ge.getAsJsonObject();
            Parameters.validateCommon(g);
            for (Map.Entry<String, JsonElement> e : g.entrySet())
                if (!Arrays.asList(
                                "structures",
                                "within_chunks",
                                "min_chunks",
                                "metric",
                                "within_blocks",
                                "min_blocks",
                                "from_bastion",
                                "from_spawn",
                                "spawn_within_chunks",
                                "bastion_within_chunks",
                                "prefs")
                        .contains(e.getKey()))
                    throw new IllegalArgumentException(Lang.t("目当てに対応していないパラメータです: %s", e.getKey()));
            List<String> kinds = Parameters.strings(g, "structures");
            for (String k : kinds)
                if (!allowed.contains(k)) throw new IllegalArgumentException(Lang.t("目当てに設定できない構造物です: %s", k));
            JsonObject prefs = g.has("prefs") ? g.getAsJsonObject("prefs") : new JsonObject();
            for (Map.Entry<String, JsonElement> e : prefs.entrySet()) {
                if (!kinds.contains(e.getKey()))
                    throw new IllegalArgumentException(Lang.t("目当てに含まれていない構造物の条件です: %s", e.getKey()));
                validatePrefs(e.getKey(), e.getValue().getAsJsonObject());
            }
        }
    }

    private static void validatePrefs(String kind, JsonObject p) {
        ChestItems.validate(p);
        GoalExtras.validate(kind, p);
        JsonObject legacy = legacyRule(kind, p);
        String type = DETAIL_TYPE.get(kind);
        if (type != null) {
            SeedCondition c = ConditionRegistry.get(type);
            c.validate(legacy);
            ConditionRegistry.validateFields(type, legacy);
        } else if (!legacy.entrySet().isEmpty())
            throw new IllegalArgumentException(Lang.t("%s: この条件では使えない項目です: %s", kind, legacy));
        if (Parameters.bool(p, "obsidian", false)) {
            if (!kind.equals("bastion")) throw new IllegalArgumentException(Lang.t("黒曜石の最低保証は廃要塞でのみ設定できます。"));
            JsonObject o = obsidianRule(p);
            ConditionRegistry.get("bastion_obsidian").validate(o);
            ConditionRegistry.validateFields("bastion_obsidian", o);
        }
        if (p.has("completable") && !kind.equals("ruined_portal"))
            throw new IllegalArgumentException(Lang.t("完成可能かどうかは廃ポータルでのみ設定できます。"));
    }

    /** こだわりから、今までの条件にそのまま渡せる部分だけを取り出す */
    static JsonObject legacyRule(String kind, JsonObject p) {
        JsonObject j = SeedFiles.copy(p);
        j.remove("chest_items");
        for (String k : GoalExtras.KEYS) j.remove(k);
        for (String k : OBSIDIAN_KEYS) j.remove(k);
        j.remove("obsidian");
        if (kind.equals("ruined_portal")) {
            boolean completable = Parameters.bool(p, "completable", false);
            j.remove("completable");
            if (!completable) {
                j.remove("methods");
                j.remove("ignite");
            }
        }
        return j;
    }

    /** 「黒曜石が集まる」(廃要塞)のこだわり。画面は obsidian: true と並べて書く */
    private static final String[] OBSIDIAN_KEYS = {"min_obsidian", "max_gold", "min_probability"};

    static JsonObject obsidianRule(JsonObject p) {
        JsonObject o = new JsonObject();
        for (String k : OBSIDIAN_KEYS) if (p.has(k)) o.add(k, p.get(k));
        return o;
    }

    // ---- 判定する ----

    private static final class Goal {
        final JsonObject rule, query;
        final List<String> kinds;
        final JsonObject prefs;
        /** 廃要塞からの距離で探す(ネザー要塞)。廃要塞の目当ての番号(-1 = 使わない) */
        int fromGoal = -1;

        Goal(JsonObject rule, JsonObject top) {
            this.rule = rule;
            kinds = Parameters.strings(rule, "structures");
            prefs = rule.has("prefs") ? rule.getAsJsonObject("prefs") : new JsonObject();
            query = SeedFiles.copy(rule);
            query.remove("structures");
            query.remove("prefs");
            query.remove("from_bastion");
            query.remove("from_spawn");
            query.remove("spawn_within_chunks");
            query.remove("bastion_within_chunks");
            // ネザー要塞の within_chunks は (0, 0) からの距離。右端(33 = 指定なし)は、廃要塞がないときは 32 として探す
            if (rule.has("bastion_within_chunks") && Parameters.integer(rule, "within_chunks", 16) > 32)
                query.addProperty("within_chunks", 32);
            if (top.has("from")) query.add("from", top.get("from"));
            // 廃要塞はスポーン地点(ネザーの座標)から測る。次元ごとに別のシード((0, 0) から)のときはそのまま
            // ネザー要塞(from_bastion)も、廃要塞の目当てがないときはスポーン地点から
            // topのfromは固定座標(JsonObject)のこともあるので、文字列のときだけ origin と比べる
            JsonElement topFrom = top.get("from");
            boolean origin =
                    topFrom != null
                            && topFrom.isJsonPrimitive()
                            && "origin".equals(topFrom.getAsString());
            if ((Parameters.bool(rule, "from_spawn", false) || Parameters.bool(rule, "from_bastion", false))
                    && !origin && !(topFrom != null && topFrom.isJsonObject()))
                query.addProperty("from", "origin");
        }

        JsonObject prefs(String kind) {
            return prefs.has(kind) ? prefs.getAsJsonObject(kind) : new JsonObject();
        }

        /** ワールドを作らないと決まらないこだわりがあるか */
        boolean needsWorld() {
            // 埋もれた宝は、近くの木と、周りに廃坑などが無いことをいつもワールドで確かめる(GoalExtras.check)
            // ピラミッド・廃ポータルも、近くの木をいつも確かめる
            if (kinds.contains("buried_treasure") || kinds.contains("desert_pyramid") || kinds.contains("ruined_portal")) return true;
            for (String k : kinds)
                for (Map.Entry<String, JsonElement> ke : prefs(k).entrySet()) {
                    String key = ke.getKey();
                    JsonElement v = ke.getValue();
                    boolean off = v.isJsonPrimitive() && v.getAsJsonPrimitive().isBoolean() && !v.getAsBoolean();
                    // 「問わない」(0)の数と、それに付く範囲・補助のスイッチだけなら、ワールドを作って確かめなくてよい
                    // 交易の最低保証(barter_*)も 0 = 問わない
                    if ((key.startsWith("min_") || key.startsWith("barter_"))
                            && v.isJsonPrimitive() && v.getAsJsonPrimitive().isNumber() && v.getAsDouble() <= 0) off = true;
                    if (key.endsWith("_within") || key.endsWith("_assist") || key.equals("fix_ramparts")) off = true;
                    if (!PLACEMENT_KEYS.contains(key) && !off) return true;
                }
            return false;
        }
    }

    private static final class Candidate {
        final String kind, key;
        final VanillaStructures.Hit hit;
        Boolean ok;
        JsonObject measured;

        Candidate(String kind, VanillaStructures.Hit hit) {
            this.kind = kind;
            this.hit = hit;
            key = kind + "@" + hit.pos.x + "," + hit.pos.z;
        }
    }

    public Decision evaluate(JsonObject r, EvaluationContext c, int phase, JsonObject m) {
        String def = dimension == SeedDimension.OVERWORLD ? "spawn" : "entry";
        if (!c.knownOrigin(r, def, phase)) return Decision.DEFER;
        JsonObject top = SeedFiles.copy(r);
        if (!top.has("from")) top.addProperty("from", def);
        List<Goal> goals = new ArrayList<>();
        for (JsonElement g : r.getAsJsonArray("goals")) goals.add(new Goal(g.getAsJsonObject(), top));
        if (goals.isEmpty()) return Decision.PASS;
        for (int i = 0; i < goals.size(); i++) {
            Goal g = goals.get(i);
            if (!Parameters.bool(g.rule, "from_bastion", false)) continue;
            for (int k = 0; k < i; k++)
                if (goals.get(k).kinds.equals(Collections.singletonList("bastion"))) g.fromGoal = k;
        }

        boolean world = phase >= 3 && c.world() != null;
        boolean needsWorld = false;
        List<List<Candidate>> candidates = new ArrayList<>();
        int def0 = dimension == SeedDimension.OVERWORLD ? 5 : 16;
        for (Goal g : goals) {
            needsWorld |= g.needsWorld();
            if (g.fromGoal >= 0) {
                candidates.add(null); // 廃要塞が決まってから探す(assign)
                continue;
            }
            List<Candidate> list = new ArrayList<>();
            List<String> placementFailures = new ArrayList<>();
            for (String kind : g.kinds) {
                List<VanillaStructures.Hit> hits = VanillaStructures.find(c, g.query, kind, phase, def0);
                if (hits.isEmpty()) placementFailures.add(FailureReason.distance(kind, g.rule));
                for (VanillaStructures.Hit h : hits) {
                    if (phase >= 2 && !biomeOk(g.prefs(kind), h)) placementFailures.add(FailureReason.biomeNames(g.prefs(kind)));
                    else if (phase >= 2 && !placementOk(kind, g.prefs(kind), h)) placementFailures.add(FailureReason.typeNames(g.prefs(kind), kind));
                    else if (phase >= 2 && kind.equals("ruined_portal") && !VanillaStructures.usableRuinedPortal(c.seed(), h)) placementFailures.add(Lang.t("地上の廃ポータル"));
                    else if (phase >= 2 && !shipwreckChestsOk(kind, g.prefs(kind), h)) placementFailures.add(FailureReason.shipwreckChests(g.prefs(kind), h.variant));
                    else if (phase == 2 && !dev.acedia.mcsrpractice.seed.assist.ShapePrefilter.allow(kind, g.prefs(kind), c, h)) placementFailures.add(Lang.t("ダブルトリプル"));
                    else list.add(new Candidate(kind, h));
                }
            }
            list.sort(
                    Comparator.comparingDouble((Candidate a) -> a.hit.distance)
                            .thenComparing(a -> a.key));
            if (list.isEmpty()) {
                for (String reason : placementFailures) FailureReason.add(m, reason);
                m.addProperty("failed_goal", goals.indexOf(g));
                return Decision.FAIL;
            }
            candidates.add(list);
        }

        BlockPos oldEntry = c.entryOrigin();
        Candidate[] chosen = new Candidate[goals.size()];
        // 廃要塞があるかはバイオームで変わるので、段階2から
        Surroundings around = dimension == SeedDimension.NETHER && phase >= 2 ? new Surroundings(goals, c) : null;
        boolean found = assign(0, goals, candidates, chosen, new HashSet<>(), c, world, phase, around);
        c.entry(oldEntry); // こだわりの判定(廃ポータル)が起点を書き換えるので戻す
        if (!found) {
            if (around != null && around.blocked) FailureReason.add(m, Lang.t("近くにほかの廃要塞・ネザー要塞がない"));
            if (around != null && around.rough) FailureReason.add(m, Lang.t("ネザーの地形が移動しやすい"));
            // 合わなかった理由: 目当てごとに、調べた構造物と測った値(ワールドで確かめたもの)
            JsonArray tried = new JsonArray();
            for (int i = 0; i < goals.size(); i++) {
                JsonObject g = new JsonObject();
                g.addProperty("goal", i);
                List<Candidate> cs = candidates.get(i) == null ? Collections.<Candidate>emptyList() : candidates.get(i);
                g.addProperty("candidates", cs.size());
                if (cs.isEmpty()) for (String kind : goals.get(i).kinds) FailureReason.add(m, FailureReason.distance(kind, goals.get(i).rule));
                JsonArray checked = new JsonArray();
                for (Candidate cand : cs) {
                    if (cand.ok == null) continue;
                    JsonObject j = cand.hit.json();
                    j.addProperty("structure", cand.kind);
                    j.addProperty("ok", cand.ok);
                    if (cand.measured != null && cand.measured.has("not_placed"))
                        j.addProperty("not_placed", true);
                    if (cand.measured != null && cand.measured.has("chest_items"))
                        j.add("chest_items", cand.measured.get("chest_items"));
                    if (!cand.ok && cand.measured != null) {
                        String key = cand.measured.has("failed_key") ? cand.measured.get("failed_key").getAsString() : null;
                        FailureReason.add(m, key != null ? FailureReason.label(key, goals.get(i).prefs(cand.kind))
                                : cand.measured.has("not_placed") ? FailureReason.distance(cand.kind, goals.get(i).rule) : null);
                    }
                    if (cand.measured != null)
                        for (String k : Arrays.asList("iron_total", "food", "hay_bales", "tree", "looting_sword", "lava_lakes", "ravines"))
                            if (cand.measured.has(k)) j.add(k, cand.measured.get(k));
                    checked.add(j);
                }
                g.add("checked", checked);
                tried.add(g);
            }
            m.add("goals_failed", tried);
            return Decision.FAIL;
        }

        if (phase == 2) for (int i = 0; i < chosen.length; i++)
            dev.acedia.mcsrpractice.seed.assist.GenerationAssist.goal(goals.get(i).prefs(chosen[i].kind), c, chosen[i].hit);
        JsonArray report = new JsonArray();
        for (int i = 0; i < chosen.length; i++) {
            JsonObject j = chosen[i].hit.json();
            j.addProperty("structure", chosen[i].kind);
            if (chosen[i].measured != null) j.add("match", chosen[i].measured);
            report.add(j);
        }
        m.add("goals", report);

        if (phase == 1) return Decision.DEFER;
        if (needsWorld && !world) return Decision.DEFER;
        if (dimension == SeedDimension.OVERWORLD)
            for (Candidate ch : chosen)
                if (ch.kind.equals("ruined_portal")) {
                    // 上に置いた廃ポータルの目当てを、ネザーの距離の起点にする
                    c.entry(new BlockPos(ch.hit.pos.x * 16 + 8, 64, ch.hit.pos.z * 16 + 8));
                    if (world && c.checkNetherArrival) c.selectPortal(ch.hit, c.snapshot(ch.hit));
                    m.addProperty("nether_entry_from_goal", true);
                    break;
                }
        return Decision.PASS;
    }

    /** 先に行く目当ての周りにある廃要塞・ネザー要塞。目当てに選んだもの以外があれば不合格にする */
    private static final class Surroundings {
        /** 調べる範囲が一番広いとき(先に行く目当てが、指定した距離のぎりぎりにあるとき)に入るもの全部 */
        private final List<Candidate> near = new ArrayList<>();
        /** 先に行く目当ての番号と、距離の起点・測り方 */
        private int first = -1;
        private JsonObject query;
        private BlockPos origin;
        /** ほかの廃要塞・ネザー要塞があって外した組み合わせがあった */
        boolean blocked;
        /** 移動する間の地形が悪くて外した組み合わせがあった */
        boolean rough;
        private final EvaluationContext context;
        /** 区間ごとの地形の点数(同じ区間を何度も調べない) */
        private final Map<String, Double> scores = new HashMap<>();

        Surroundings(List<Goal> goals, EvaluationContext c) {
            context = c;
            double nearest = Double.MAX_VALUE;
            for (int i = 0; i < goals.size(); i++) {
                Goal g = goals.get(i);
                int chunks = originDistance(g);
                if (chunks < 0) continue;
                JsonObject q = SeedFiles.copy(g.query);
                q.remove("min_chunks");
                q.remove("min_blocks");
                if (g.fromGoal >= 0) { // (0, 0) からの距離はいつもチャンクで測る(assign)
                    q.remove("metric");
                    q.remove("within_blocks");
                }
                q.addProperty("within_chunks", chunks + CLEAR_MARGIN);
                double distance = chunks;
                if (blocks(q)) {
                    double within = Parameters.number(q, "within_blocks", chunks * 16.0);
                    q.addProperty("within_blocks", within + CLEAR_MARGIN * 16);
                    distance = within / 16;
                }
                if (distance < nearest) {
                    nearest = distance;
                    first = i;
                    query = q;
                }
            }
            if (first < 0) return;
            origin = c.origin(query, "entry");
            // 位置とバイオームだけで決まるので、裏のワールドがあっても段階2の調べ方でよい
            for (String kind : NETHER)
                for (VanillaStructures.Hit h : VanillaStructures.find(c, query, kind, 2, 16))
                    near.add(new Candidate(kind, h));
        }

        private static boolean blocks(JsonObject q) {
            return "euclid_blocks".equals(Parameters.text(q, "metric", ""));
        }

        /** (0, 0) からの距離の指定(チャンク)。廃要塞からの距離しか指定していなければ -1 */
        private static int originDistance(Goal g) {
            if (g.fromGoal < 0) return Parameters.integer(g.query, "within_chunks", 16);
            if (!g.rule.has("bastion_within_chunks")) return Parameters.integer(g.rule, "spawn_within_chunks", -1);
            int within = Parameters.integer(g.rule, "within_chunks", 33);
            return within > 32 ? -1 : within;
        }

        boolean clear(Candidate[] chosen, Set<String> used) {
            if (first < 0) return true;
            ChunkPos p = chosen[first].hit.pos;
            double limit = Parameters.distance(origin, p.x, p.z, query) + CLEAR_MARGIN * (blocks(query) ? 16 : 1);
            for (Candidate other : near)
                if (other.hit.distance <= limit && !used.contains(other.key)) {
                    blocked = true;
                    return false;
                }
            return true;
        }

        /** (0, 0) → 先に行く目当て → 残りの目当て(近い順)の、どの区間も移動しやすいか */
        boolean passable(Candidate[] chosen) {
            BlockPos at = origin != null ? origin : BlockPos.ORIGIN;
            List<Candidate> left = new ArrayList<>(Arrays.asList(chosen));
            Candidate next = first >= 0 ? chosen[first] : null;
            while (!left.isEmpty()) {
                if (next == null) {
                    BlockPos from = at;
                    next = Collections.min(left, Comparator.comparingDouble((Candidate a) -> center(a).getSquaredDistance(from)));
                }
                left.remove(next);
                BlockPos from = at, to = center(next);
                double score = scores.computeIfAbsent(from.getX() + "," + from.getZ() + ">" + to.getX() + "," + to.getZ(), k ->
                        NetherTerrain.score(context.generator(SeedDimension.NETHER), from.getX(), from.getZ(), to.getX(), to.getZ()));
                if (score >= NetherTerrain.LIMIT) {
                    rough = true;
                    return false;
                }
                at = to;
                next = null;
            }
            return true;
        }

        private BlockPos center(Candidate c) {
            return new BlockPos(c.hit.pos.x * 16 + 8, origin != null ? origin.getY() : 0, c.hit.pos.z * 16 + 8);
        }
    }

    /** 目当て i 以降に、まだ使っていない構造物を割り当てる。近い順に試し、だめなら戻る */
    private boolean assign(
            int i,
            List<Goal> goals,
            List<List<Candidate>> candidates,
            Candidate[] chosen,
            Set<String> used,
            EvaluationContext c,
            boolean world,
            int phase,
            Surroundings around) {
        if (i == goals.size()) return around == null || around.clear(chosen, used) && around.passable(chosen);
        List<Candidate> list = candidates.get(i);
        Goal goal = goals.get(i);
        if (goal.fromGoal >= 0) {
            // 廃要塞からの距離: 選んだ廃要塞のチャンクの真ん中を起点に探す
            VanillaStructures.Hit b = chosen[goal.fromGoal].hit;
            JsonObject q = SeedFiles.copy(goal.query);
            // 廃要塞からの距離は bastion_within_chunks、(0, 0) からの距離は within_chunks(33 = 指定なし)。
            // bastion_within_chunks のない前の形は、within_chunks = 廃要塞から、spawn_within_chunks = (0, 0) から
            boolean split = goal.rule.has("bastion_within_chunks");
            if (split) q.addProperty("within_chunks", Parameters.integer(goal.rule, "bastion_within_chunks", 8));
            JsonObject from = new JsonObject();
            from.addProperty("x", b.pos.x * 16 + 8);
            from.addProperty("z", b.pos.z * 16 + 8);
            q.add("from", from);
            list = new ArrayList<>();
            // スポーン地点からの距離も決めてあれば(ネザー要塞)、そこから遠いものは外す
            int spawnWithin = split
                    ? (Parameters.integer(goal.rule, "within_chunks", 33) > 32 ? -1 : Parameters.integer(goal.rule, "within_chunks", 33))
                    : Parameters.integer(goal.rule, "spawn_within_chunks", -1);
            net.minecraft.util.math.BlockPos sp = spawnWithin >= 0 ? c.origin(goal.query, "entry") : null;
            for (String kind : goal.kinds)
                for (VanillaStructures.Hit h : VanillaStructures.find(c, q, kind, phase, 16)) {
                    if (sp != null && Math.max(Math.abs(h.pos.x - Math.floorDiv(sp.getX(), 16)),
                            Math.abs(h.pos.z - Math.floorDiv(sp.getZ(), 16))) > spawnWithin) continue;
                    if (phase >= 2 && !biomeOk(goal.prefs(kind), h)) continue;
                    list.add(new Candidate(kind, h));
                }
            list.sort(Comparator.comparingDouble((Candidate a) -> a.hit.distance).thenComparing(a -> a.key));
        }
        if (goal.fromGoal >= 0) candidates.set(i, list);
        for (Candidate cand : list) {
            if (used.contains(cand.key)) continue;
            if (world && !worldOk(goals.get(i), cand, c)) continue;
            used.add(cand.key);
            chosen[i] = cand;
            if (assign(i + 1, goals, candidates, chosen, used, c, world, phase, around)) return true;
            used.remove(cand.key);
        }
        return false;
    }

    /**
     * 沈没船の型で、鉄や食料のチェストがそもそもあるか。型は構造物の種だけで決まるので、ワールドを作る前に外せる
     * (裏のワールドを作ってから外すと、半分だけの沈没船が近いシードで探索が進まない)
     */
    private static boolean shipwreckChestsOk(String kind, JsonObject p, VanillaStructures.Hit h) {
        if (!kind.equals("shipwreck") || h.variant.isEmpty()) return true;
        if (Parameters.integer(p, "min_iron_total", 0) > 0 && !VanillaStructures.shipwreckHasIronChest(h.variant)) return false;
        return Parameters.integer(p, "min_food", 0) <= 0 || VanillaStructures.shipwreckHasFoodChest(h.variant);
    }

    /** 構造物のあるバイオーム(廃要塞・ネザー要塞)。何も選ばない = 問わない */
    static boolean biomeOk(JsonObject p, VanillaStructures.Hit h) {
        if (!p.has("biomes") || h.biome == null) return true;
        return Parameters.strings(p, "biomes").contains(net.minecraft.util.registry.Registry.BIOME.getId(h.biome).getPath());
    }

    /** バイオームまでで分かるこだわり(廃要塞の型・村の型) */
    private static boolean placementOk(String kind, JsonObject p, VanillaStructures.Hit h) {
        if (!p.has("kinds") && !p.has("kind")) return true;
        List<String> wanted = Parameters.strings(p, p.has("kinds") ? "kinds" : "kind");
        if (kind.equals("bastion")) return wanted.contains(h.variant);
        if (kind.equals("village")) return h.biome == null || wanted.contains(villageKind(h));
        return true;
    }

    static String villageKind(VanillaStructures.Hit h) {
        String b = net.minecraft.util.registry.Registry.BIOME.getId(h.biome).getPath();
        return b.contains("snow")
                ? "snowy"
                : b.contains("desert")
                        ? "desert"
                        : b.contains("savanna") ? "savanna" : b.contains("taiga") ? "taiga" : "plains";
    }

    /** ワールドで確かめるこだわり。同じ構造物は目当てが違っても何度も調べないよう、目当てごとに覚える */
    private boolean worldOk(Goal g, Candidate cand, EvaluationContext c) {
        if (cand.ok != null && cand.measured != null) return cand.ok;
        JsonObject p = g.prefs(cand.kind);
        // 空のこだわりの要塞は存在だけで決まる。inspectと同じ範囲・順序の生成を保ち、集計だけを省く。
        if (VerificationTuning.enabled() && cand.kind.equals("fortress") && p.entrySet().stream().allMatch(e -> PLACEMENT_KEYS.contains(e.getKey()))) {
            cand.ok = WorldInspector.present(c.world(), cand.hit);
            cand.measured = new JsonObject();
            cand.measured.addProperty("inspection_not_required", true);
            return cand.ok;
        }
        VerificationProbe.key("snapshot:"+cand.kind);
        WorldInspector.Snapshot s = c.snapshot(cand.hit);
        VerificationProbe.key("checks:"+cand.kind);
        JsonObject measured = s.json();
        boolean ok = s.present;
        if (!ok) measured.addProperty("not_placed", true);
        if (ok && !WorldInspector.placed(cand.hit)) {
            // 記録はあるが、ブロックとしては置かれない廃ポータル(1.16.1 の生成の仕様。WorldInspector.placed)
            measured.addProperty("not_placed", true);
            ok = false;
        }
        if (ok) {
            String type = DETAIL_TYPE.get(cand.kind);
            JsonObject legacy = legacyRule(cand.kind, p);
            boolean runDetail =
                    type != null
                            && (!cand.kind.equals("ruined_portal")
                                    || Parameters.bool(p, "completable", false));
            if (runDetail) {
                VerificationProbe.key("key:detail:" + cand.kind);
                ok = ((DetailCondition) ConditionRegistry.get(type)).check(legacy, c, cand.hit, s, measured);
            }
            if (ok && Parameters.bool(p, "obsidian", false)) {
                VerificationProbe.key("key:obsidian");
                ok = ((DetailCondition) ConditionRegistry.get("bastion_obsidian"))
                        .check(obsidianRule(p), c, cand.hit, s, measured);
            }
            if (ok) {
                VerificationProbe.key("key:chest_items");
                ok = ChestItems.meet(p, s, cand.kind.equals("village"), measured);
            }
            if (ok) ok = GoalExtras.check(cand.kind, p, c, cand.hit, s, measured);
        }
        if (!ok && cand.kind.equals("ruined_portal") && Parameters.bool(p, "completable", false) && !measured.has("failed_key") && !measured.has("not_placed")) FailureReason.fail(measured, "completable");
        // 候補は目当てごとに作っているので、ここで覚えてよい
        VerificationProbe.capture(cand.kind, p, c, cand.hit, s, ok);
        VerificationProbe.end();
        cand.ok = ok;
        cand.measured = measured;
        return ok;
    }
}
