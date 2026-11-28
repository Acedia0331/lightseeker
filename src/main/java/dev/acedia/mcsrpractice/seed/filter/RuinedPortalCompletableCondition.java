package dev.acedia.mcsrpractice.seed.filter;

import com.google.gson.*;

import dev.acedia.mcsrpractice.seed.*;
import dev.acedia.mcsrpractice.seed.verify.*;

/** 泣く黒曜石を使わず、チェストの黒曜石・着火・溶岩の源を実生成から確認する。 */
public final class RuinedPortalCompletableCondition extends DetailCondition {
    public RuinedPortalCompletableCondition() {
        super("ruined_portal_completable", "ruined_portal", SeedDimension.OVERWORLD);
    }

    protected boolean check(
            JsonObject r,
            EvaluationContext c,
            VanillaStructures.Hit h,
            WorldInspector.Snapshot s,
            JsonObject m) {
        if (!VanillaStructures.usableRuinedPortal(c.seed(), h)) return false; // 地下・山の中・海の底
        JsonObject frame = PortalFrames.best(c.world(), s.obsidian, h.start.getBoundingBox());
        m.add("frame", frame);
        int missing = frame.get("missing_obsidian").getAsInt();
        int lavaSources = nearbyLava(c, h);
        m.addProperty("nearby_lava_sources", lavaSources);
        m.addProperty("lava_search_padding_blocks", 8);
        boolean ignition =
                !"chest".equals(Parameters.text(r, "ignite", "chest"))
                        || s.item("minecraft:flint_and_steel") > 0
                        || s.item("minecraft:fire_charge") > 0;
        if (!ignition) return false;
        boolean pass = false;
        for (String method : Parameters.strings(r, "methods", "chest_obsidian", "lava_cast")) {
            if (method.equals("chest_obsidian")) pass |= missing <= s.item("minecraft:obsidian");
            if (method.equals("lava_cast"))
                pass |=
                        s.item("minecraft:iron_nugget") + s.item("minecraft:iron_ingot") * 9 >= 27
                                && lavaSources
                                        >= Math.max(1, missing - s.item("minecraft:obsidian"));
        }
        if (pass)
            c.entry(new net.minecraft.util.math.BlockPos(h.pos.x * 16 + 8, 64, h.pos.z * 16 + 8));
        return pass;
    }

    /** 構造物の箱だけでなく周囲8ブロックも実生成し、流れる溶岩を源に数えない。 */
    private int nearbyLava(EvaluationContext c, VanillaStructures.Hit h) {
        net.minecraft.util.math.BlockBox b = h.start.getBoundingBox();
        int minX = b.minX - 8, maxX = b.maxX + 8;
        int minZ = b.minZ - 8, maxZ = b.maxZ + 8;
        for (int x = minX >> 4; x <= maxX >> 4; x++)
            for (int z = minZ >> 4; z <= maxZ >> 4; z++) c.world().getChunk(x, z);
        int count = 0;
        for (int x = minX; x <= maxX; x++)
            for (int z = minZ; z <= maxZ; z++)
                for (int y = Math.max(0, b.minY - 8); y <= Math.min(255, b.maxY + 8); y++) {
                    net.minecraft.fluid.FluidState fluid =
                            c.world().getFluidState(new net.minecraft.util.math.BlockPos(x, y, z));
                    if (fluid.getFluid() == net.minecraft.fluid.Fluids.LAVA && fluid.isStill())
                        count++;
                }
        return count;
    }

    public void validate(JsonObject r) {
        Parameters.validateCommon(r);
        Parameters.choices(r, "methods", "chest_obsidian", "lava_cast");
        Parameters.choices(r, "ignite", "chest", "any");
    }
}
