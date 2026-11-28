package dev.acedia.mcsrpractice.seed.filter;

import dev.acedia.mcsrpractice.Lang;
import com.google.gson.*;

import dev.acedia.mcsrpractice.seed.*;
import dev.acedia.mcsrpractice.seed.SeedFiles;

import java.util.*;

/** 入れ子の all/any/not を三値論理で評価し、枝ごとに実測値を残す。 */
public final class FilterNode {
    private final String op, path;
    private final List<FilterNode> children;
    private final SeedCondition condition;
    private final JsonObject rule;

    private FilterNode(String o, String p, List<FilterNode> c, SeedCondition s, JsonObject r) {
        op = o;
        path = p;
        children = c;
        condition = s;
        rule = r;
    }

    public static FilterNode parse(JsonObject j, SeedDimension d, String path, int depth) {
        if (depth > 32) throw new IllegalArgumentException(Lang.t("条件の入れ子は32段までにしてください。"));
        int count = 0;
        String op = null;
        for (String k : Arrays.asList("all", "any", "not", "type"))
            if (j.has(k)) {
                count++;
                op = k;
            }
        if (count != 1) throw new IllegalArgumentException(Lang.t("%s: all/any/not/type のうち、1つだけ指定してください。", path));
        if ("type".equals(op)) {
            SeedCondition s = ConditionRegistry.get(j.get("type").getAsString());
            if (s.dimension() != d) throw new IllegalArgumentException(Lang.t("%s: 条件の次元が一致しません。", path));
            s.validate(j);
            ConditionRegistry.validateFields(s.type(), j);
            return new FilterNode(op, path, null, s, SeedFiles.copy(j));
        }
        List<FilterNode> c = new ArrayList<>();
        if ("not".equals(op)) c.add(parse(j.getAsJsonObject(op), d, path + ".not", depth + 1));
        else {
            JsonArray a = j.getAsJsonArray(op);
            if (a.size() > 128) throw new IllegalArgumentException(Lang.t("条件の枝は128個まで指定できます。"));
            for (int i = 0; i < a.size(); i++)
                c.add(
                        parse(
                                a.get(i).getAsJsonObject(),
                                d,
                                path + "." + op + "[" + i + "]",
                                depth + 1));
        }
        return new FilterNode(op, path, c, null, null);
    }

    public Decision evaluate(EvaluationContext c, int phase, JsonObject metrics) {
        if (condition != null) {
            JsonObject m = new JsonObject();
            m.addProperty("type", condition.type());
            String def =
                    condition.type().equals("fortress_first")
                                    || condition.type().equals("nether_biome_at")
                                    || condition.type().equals("goals_nether")
                            ? "entry"
                            : "origin";
            String from =
                    rule.has("from") && rule.get("from").isJsonPrimitive()
                            ? rule.get("from").getAsString()
                            : rule.has("from") ? "coordinates" : def;
            boolean waiting =
                    c.dimension == SeedDimension.NETHER
                            && c.pendingEntry
                            && phase < 3
                            && from.equals("entry");
            if (waiting) m.addProperty("pending_entry", true);
            // 廃ポータルの完成可否が未生成なら、スポーン/8で代用して候補を棄却しない。
            Decision result = waiting ? Decision.DEFER : condition.evaluate(rule, c, phase, m);
            if (result == Decision.FAIL && !m.has("rejections")) FailureReason.add(m, FailureReason.condition(condition.type(), rule, m));
            VerificationProbe.condition(condition.type(), result);
            m.addProperty("decision", result.name());
            metrics.add(path, m);
            c.rejections = result == Decision.FAIL && m.has("rejections") ? m.getAsJsonArray("rejections") : new JsonArray();
            return result;
        }
        if ("not".equals(op)) {
            net.minecraft.util.math.BlockPos old = c.entryOrigin();
            EvaluationContext.PortalState oldPortal = c.portalState();
            Decision result = children.get(0).evaluate(c, phase, metrics).not();
            c.entry(old);
            c.portalState(oldPortal);
            c.rejections = new JsonArray();
            return result;
        }
        boolean pending = false;
        JsonArray rejected = new JsonArray();
        for (FilterNode n : children) {
            net.minecraft.util.math.BlockPos old = c.entryOrigin();
            EvaluationContext.PortalState oldPortal = c.portalState();
            Decision r = n.evaluate(c, phase, metrics);
            if (r != Decision.PASS) { c.entry(old); c.portalState(oldPortal); }
            if ("all".equals(op) && r == Decision.FAIL) return r;
            if ("any".equals(op) && r == Decision.PASS) { c.rejections = new JsonArray(); return r; }
            if (r == Decision.FAIL) for (JsonElement reason : c.rejections) rejected.add(reason);
            pending |= r == Decision.DEFER;
        }
        Decision result = pending ? Decision.DEFER : "all".equals(op) ? Decision.PASS : Decision.FAIL;
        c.rejections = result == Decision.FAIL ? rejected : new JsonArray();
        return result;
    }
}
