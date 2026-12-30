package dev.acedia.mcsrpractice.seed;

import dev.acedia.mcsrpractice.Lang;
import com.google.gson.*;

import dev.acedia.mcsrpractice.seed.filter.*;

import java.util.*;

/**
 * 探索開始時に条件を固定する。中身が変わった条件の古いプールは混ぜない。
 * fingerprint は条件の中身だけから作る。名前・空の次元・mode の書き忘れでは変わらない。
 * なので、名前を変えても、保存した条件と「今の条件」が同じ中身でも、ためたシードは共通で使える。
 */
public final class FilterSet {
    /** hash に使う形: 名前を外し、mode を必ず書き、条件のない次元を消す */
    public static JsonObject body(JsonObject j) {
        JsonObject b = new JsonObject();
        b.addProperty("mode", Parameters.text(j, "mode", "single"));
        for (SeedDimension d : SeedDimension.values()) {
            JsonElement e = j.get(d.id);
            if (e == null) continue;
            if (e.isJsonObject()
                    && e.getAsJsonObject().entrySet().size() == 1
                    && e.getAsJsonObject().has("all")
                    && e.getAsJsonObject().get("all").isJsonArray()
                    && e.getAsJsonObject().getAsJsonArray("all").size() == 0) continue;
            // Minecraft 1.16.1 の Gson(2.8.0)では deepCopy が使えないので、文字列を通して写す
            b.add(d.id, new JsonParser().parse(e.toString()));
        }
        if (fixedRamparts(b)) b.addProperty("_rampart_revision", 2);
        if (containsArrival(b)) b.addProperty("_nether_arrival_revision", 1);
        // どちらも前にためた候補を使わない
        if (containsType(b, "ruined_portal_completable") || completable(b) || choosesPortal(b.get("overworld")))
            b.addProperty("_portal_water_revision", 2);
        // ピラミッド・廃ポータルは近くに木があるものに限るようになったので、前にためた候補を使わない
        String text = b.toString();
        if (text.contains("\"desert_pyramid\"") || text.contains("\"ruined_portal\""))
            b.addProperty("_tree_revision", 2);
        // ネザーは近くにほかの廃要塞・ネザー要塞がないものに限るようになったので、前にためた候補を使わない
        if (containsType(b, "goals_nether")) b.addProperty("_nether_clear_revision", 1);
        // 移動する間の地形が悪いものを外すようになったので、前にためた候補を使わない
        if (containsType(b, "goals_nether")) b.addProperty("_nether_terrain_revision", 1);
        return b;
    }

    public static boolean containsType(JsonElement e, String type) {
        if (e == null) return false;
        if (e.isJsonArray()) { for (JsonElement v : e.getAsJsonArray()) if (containsType(v, type)) return true; }
        if (e.isJsonObject()) {
            JsonObject o=e.getAsJsonObject();
            if (o.has("type") && type.equals(o.get("type").getAsString())) return true;
            for (Map.Entry<String,JsonElement> v:o.entrySet()) if (containsType(v.getValue(),type)) return true;
        }
        return false;
    }
    private static boolean containsArrival(JsonElement e) {
        if (e == null) return false;
        if (e.isJsonArray()) { for (JsonElement child : e.getAsJsonArray()) if (containsArrival(child)) return true; }
        if (e.isJsonObject()) {
            JsonObject o = e.getAsJsonObject();
            if (o.has("type") && "nether_biome_at".equals(o.get("type").getAsString())
                    && !(o.has("from") && o.get("from").isJsonObject())) return true;
            for (Map.Entry<String,JsonElement> child : o.entrySet()) if (containsArrival(child.getValue())) return true;
        }
        return false;
    }
    public boolean needsNetherArrival() { return containsArrival(json.get("nether")); }
    public boolean usesPortalEntry() { return mayChoosePortal; }

    private static boolean completable(JsonElement e) {
        if (e.isJsonArray()) { for (JsonElement v : e.getAsJsonArray()) if (completable(v)) return true; }
        if (e.isJsonObject()) for (Map.Entry<String,JsonElement> v : e.getAsJsonObject().entrySet()) {
            if (v.getKey().equals("completable") && v.getValue().isJsonPrimitive() && v.getValue().getAsBoolean()) return true;
            if (completable(v.getValue())) return true;
        }
        return false;
    }

    private static boolean fixedRamparts(JsonElement e) {
        if (e.isJsonArray()) { for (JsonElement v : e.getAsJsonArray()) if (fixedRamparts(v)) return true; }
        if (e.isJsonObject()) for (Map.Entry<String,JsonElement> v : e.getAsJsonObject().entrySet()) {
            if (v.getKey().equals("fix_ramparts") && v.getValue().getAsBoolean()) return true;
            if (fixedRamparts(v.getValue())) return true;
        }
        return false;
    }

    /** 条件が1つも無いか(どんなシードでもよい) */
    public static boolean isEmpty(JsonObject j) {
        JsonObject b = body(j);
        for (SeedDimension d : SeedDimension.values()) if (b.has(d.id)) return false;
        return true;
    }

    public final String id, name, mode, fingerprint;
    public final JsonObject json;
    private final Map<SeedDimension, FilterNode> roots = new EnumMap<>(SeedDimension.class);
    private final boolean mayChoosePortal;

    public FilterSet(String id, JsonObject j) {
        this.id = SeedFiles.id(id);
        json = SeedFiles.copy(j);
        name = Parameters.text(j, "name", id);
        mode = Parameters.text(j, "mode", "single");
        if (!Arrays.asList("single", "split").contains(mode))
            throw new IllegalArgumentException(Lang.t("modeにはsingleまたはsplitを指定してください。"));
        fingerprint = SeedFiles.hash(body(j));
        mayChoosePortal = choosesPortal(j.get("overworld"));
        for (SeedDimension d : SeedDimension.values()) {
            JsonObject n = j.has(d.id) ? j.getAsJsonObject(d.id) : new JsonObject();
            if (!j.has(d.id)) n.add("all", new JsonArray());
            roots.put(d, FilterNode.parse(n, d, d.id, 0));
        }
        if ("split".equals(mode)) validateIndependent(j.get("nether"));
    }

    private static boolean choosesPortal(JsonElement e) {
        if (e == null || !e.isJsonObject()) return false;
        JsonObject node = e.getAsJsonObject();
        if (node.has("type"))
            return "ruined_portal_completable".equals(node.get("type").getAsString())
                    || "goals_overworld".equals(node.get("type").getAsString())
                            && GoalsCondition.hasPortalGoal(node);
        // notの枝はentryを確定しない。all/anyの陽性枝だけを見る。
        for (String op : Arrays.asList("all", "any"))
            if (node.has(op))
                for (JsonElement child : node.getAsJsonArray(op))
                    if (choosesPortal(child)) return true;
        return false;
    }

    private static void validateIndependent(JsonElement element) {
        if (element == null) return;
        if (element.isJsonArray()) {
            for (JsonElement child : element.getAsJsonArray()) validateIndependent(child);
            return;
        }
        if (!element.isJsonObject()) return;
        JsonObject object = element.getAsJsonObject();
        if (object.has("type")) {
            String type = object.get("type").getAsString();
            String def =
                    type.equals("nether_biome_at")
                                    || type.equals("fortress_first")
                                    || type.equals("goals_nether")
                            ? "entry"
                            : "origin";
            JsonElement from = object.get("from");
            if (from == null && def.equals("entry")
                    || from != null
                            && from.isJsonPrimitive()
                            && (from.getAsString().equals("entry")
                                    || from.getAsString().equals("spawn")
                                    || from.getAsString().equals("spawn_nether")))
                throw new IllegalArgumentException(Lang.t("splitでネザーを探す場合は、オーバーワールドとは別に調べるため、fromにoriginまたは固定座標を指定してください。"));
        }
        for (String op : Arrays.asList("all", "any", "not"))
            if (object.has(op)) validateIndependent(object.get(op));
    }

    public Decision evaluate(EvaluationContext c, int phase, SeedDimension only, JsonObject m) {
        c.pendingEntry = false;
        c.checkNetherArrival = phase >= 3 && needsNetherArrival();
        boolean deferred = false;
        for (SeedDimension d : SeedDimension.values()) {
            if (only != null && d != only) continue;
            c.dimension = d;
            Decision r = roots.get(d).evaluate(c, phase, m);
            if (d == SeedDimension.OVERWORLD
                    && r == Decision.DEFER
                    && mayChoosePortal
                    && c.entryOrigin() == null) c.pendingEntry = true;
            if (r == Decision.FAIL) { m.add("_attempt_rejections", c.rejections); return r; }
            deferred |= r == Decision.DEFER;
        }
        return deferred ? Decision.DEFER : Decision.PASS;
    }
}
