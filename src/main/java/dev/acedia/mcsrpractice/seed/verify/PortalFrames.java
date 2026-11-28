package dev.acedia.mcsrpractice.seed.verify;

import com.google.gson.*;

import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.*;

import java.util.*;

/**
 * 残っている黒曜石を使える、合法な長方形(角不要)を両方の向きで調べる。探し方は {@link PortalFrameSearch}。
 *
 * <p>missing_obsidian は補う黒曜石の数。どこにも使える黒曜石がなければ、新しく内寸 2×3 を作る数(10)になり、
 * existing_obsidian は 0、位置は付かない(は見つからないと 1000 を入れていた)
 * 内側に水がある(流れ込んでいる)枠は使わない
 */
public final class PortalFrames {
    public static JsonObject best(ServerWorld world, Set<BlockPos> obsidian, BlockBox box) {
        List<int[]> blocks = new ArrayList<>(obsidian.size());
        for (BlockPos p : obsidian) blocks.add(new int[] {p.getX(), p.getY(), p.getZ()});
        BlockPos.Mutable m = new BlockPos.Mutable();
        PortalFrameSearch.Result r = PortalFrameSearch.best(blocks,
                (x, y, z) -> world.getFluidState(m.set(x, y, z)).isIn(net.minecraft.tag.FluidTags.WATER));
        JsonObject j = new JsonObject();
        j.addProperty("missing_obsidian", r.missing);
        j.addProperty("existing_obsidian", r.existing);
        if (r.found) {
            j.addProperty("x", r.x);
            j.addProperty("y", r.y);
            j.addProperty("z", r.z);
            j.addProperty("interior_width", r.width);
            j.addProperty("interior_height", r.height);
            j.addProperty("axis", r.axis == 0 ? "x" : "z");
        }
        return j;
    }

    private PortalFrames() {}
}
