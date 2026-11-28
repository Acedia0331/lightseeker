package dev.acedia.mcsrpractice.seed.filter;

import com.google.gson.*;

import dev.acedia.mcsrpractice.seed.*;
import dev.acedia.mcsrpractice.seed.verify.*;

import java.util.*;

/** 1.16.1の部品名と実生成した個数で廃要塞の詳細を判定する。左右は入口のテンプレート座標で定義する。 */
public final class BastionDetailCondition extends DetailCondition {
    public BastionDetailCondition() {
        super("bastion_detail", "bastion", SeedDimension.NETHER);
    }

    protected boolean check(
            JsonObject r,
            EvaluationContext c,
            VanillaStructures.Hit h,
            WorldInspector.Snapshot s,
            JsonObject m) {
        int triples = 0, upperGold = 0, lowerGold = 0, goodGaps = 0;
        JsonArray ramparts = new JsonArray(), gaps = new JsonArray();
        List<String> rampartKinds = new ArrayList<>(), gapKinds = new ArrayList<>();
        for (WorldInspector.PieceInfo p : s.ramparts) {
            String kind = p.rampartKind();
            JsonObject j = new JsonObject();
            j.addProperty("template", p.template);
            j.addProperty("kind", kind);
            j.addProperty("chest_blocks", p.chests);
            j.addProperty("gold_blocks", p.gold);
            j.addProperty("x", p.box.getCenter().getX());
            j.addProperty("z", p.box.getCenter().getZ());
            ramparts.add(j);
            rampartKinds.add(kind);
            if (kind.equals("triple")) triples++;
            upperGold += p.gold;
        }
        // HoglinStableData.wallsのside_wall_1は金を含むgap、side_wall_0は金なし。実測の金は10%の置換処理後。
        for (WorldInspector.PieceInfo p : s.parts)
            if (p.template.contains("hoglin_stable/walls/side_wall_")) {
                String kind = p.template.endsWith("side_wall_1") ? "good" : "bad";
                JsonObject j = new JsonObject();
                j.addProperty("template", p.template);
                j.addProperty("kind", kind);
                j.addProperty("gold_blocks", p.gold);
                gaps.add(j);
                gapKinds.add(kind);
                lowerGold += p.gold;
                if (kind.equals("good")) goodGaps++;
            }
        m.add("ramparts", ramparts);
        m.add("gaps", gaps);
        m.addProperty("triple_count", triples);
        m.addProperty("good_gap_count", goodGaps);
        m.addProperty("upper_gold_blocks", upperGold);
        m.addProperty("lower_gold_blocks", lowerGold);
        m.addProperty("semantics_visual_verified", false);
        if (r.has("kinds") && !Parameters.strings(r, "kinds").contains(h.variant)
                || r.has("kind") && !Parameters.strings(r, "kind").contains(h.variant))
            return false;
        if (triples < Parameters.integer(r, "min_triple", 0)
                || triples > Parameters.integer(r, "max_triple", 3)
                || s.chestBlocks < Parameters.integer(r, "min_chests", 0)
                || s.chestBlocks > Parameters.integer(r, "max_chests", Integer.MAX_VALUE)
                || s.goldBlocks < Parameters.integer(r, "min_gold_blocks", 0)
                || s.goldBlocks > Parameters.integer(r, "max_gold_blocks", Integer.MAX_VALUE)
                || s.item("minecraft:gold_ingot") < Parameters.integer(r, "min_gold_ingots", 0))
            return false;
        if (r.has("left_triple")
                && (!h.variant.equals("housing")
                        || r.get("left_triple").getAsBoolean() != (triples >= 2))) return false;
        if (r.has("rampart_combination")) {
            if (!h.variant.equals("bridge")) return false;
            String combination =
                    triples >= 2
                            ? "double_triple"
                            : triples == 1 ? "triple_single" : "double_single";
            m.addProperty("rampart_combination", combination);
            if (!Parameters.strings(r, "rampart_combination").contains(combination)) return false;
        }
        if (r.has("ramparts")) {
            List<String> required = Parameters.strings(r, "ramparts");
            if (required.size() != rampartKinds.size()) return false;
            for (int i = 0; i < required.size(); i++)
                if (!required.get(i).equals("any") && !required.get(i).equals(rampartKinds.get(i)))
                    return false;
        }
        if (goodGaps < Parameters.integer(r, "min_good_gaps", 0)
                || goodGaps > Parameters.integer(r, "max_good_gaps", 2)
                || upperGold < Parameters.integer(r, "min_upper_gold_blocks", 0)
                || lowerGold < Parameters.integer(r, "min_lower_gold_blocks", 0)) return false;
        if (r.has("gaps")) {
            List<String> required = Parameters.strings(r, "gaps");
            if (required.size() != gapKinds.size()) return false;
            for (int i = 0; i < required.size(); i++)
                if (!required.get(i).equals("any") && !required.get(i).equals(gapKinds.get(i)))
                    return false;
        }
        if (r.has("required_templates"))
            for (String wanted : Parameters.strings(r, "required_templates")) {
                boolean found = false;
                for (JsonElement e : s.pieces)
                    found |= e.getAsJsonObject().get("template").getAsString().equals(wanted);
                if (!found) return false;
            }
        return WorldInspector.itemsMeet(r, s.items);
    }

    public void validate(JsonObject r) {
        Parameters.validateCommon(r);
        Parameters.choices(r, "kind", "housing", "stable", "treasure", "bridge");
        Parameters.choices(r, "kinds", "housing", "stable", "treasure", "bridge");
        Parameters.choices(r, "ramparts", "triple", "lantern", "single", "any");
        Parameters.choices(r, "gaps", "good", "bad", "any");
        Parameters.choices(
                r, "rampart_combination", "double_triple", "triple_single", "double_single");
    }
}
