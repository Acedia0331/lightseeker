package dev.acedia.mcsrpractice.seed.filter;

import com.google.gson.*;

import dev.acedia.mcsrpractice.seed.*;
import dev.acedia.mcsrpractice.seed.verify.WorldInspector;

/** 向き・残り方はShipwreckGenerator.PieceのTemplateから読む。 */
public final class ShipwreckDetailCondition extends DetailCondition {
    public ShipwreckDetailCondition() {
        super("shipwreck_detail", "shipwreck", SeedDimension.OVERWORLD);
    }

    protected boolean check(
            JsonObject r,
            EvaluationContext c,
            VanillaStructures.Hit h,
            WorldInspector.Snapshot s,
            JsonObject m) {
        String orientation =
                s.shipTemplate.contains("upside")
                        ? "upside_down"
                        : s.shipTemplate.contains("sideways") ? "sideways" : "rightsideup";
        String portion =
                s.shipTemplate.contains("fronthalf")
                        ? "front"
                        : s.shipTemplate.contains("backhalf") ? "back" : "full";
        m.addProperty("template", s.shipTemplate);
        m.addProperty("orientation", orientation);
        m.addProperty("portion", portion);
        m.addProperty("beached", s.beached);
        m.addProperty("map_chest", s.hasMapChest);
        m.addProperty("iron_chest", s.hasIronChest);
        return (!r.has("orientation") || Parameters.strings(r, "orientation").contains(orientation))
                && (!r.has("portion") || Parameters.strings(r, "portion").contains(portion))
                && (!r.has("beached") || r.get("beached").getAsBoolean() == s.beached)
                && (!r.has("map_chest") || r.get("map_chest").getAsBoolean() == s.hasMapChest)
                && (!r.has("iron_chest") || r.get("iron_chest").getAsBoolean() == s.hasIronChest)
                && WorldInspector.itemsMeet(r, s.items);
    }

    public void validate(JsonObject r) {
        Parameters.validateCommon(r);
        Parameters.choices(r, "orientation", "rightsideup", "upside_down", "sideways");
        Parameters.choices(r, "portion", "front", "back", "full");
    }
}
