package dev.acedia.mcsrpractice.seed.filter;

import com.google.gson.*;

import dev.acedia.mcsrpractice.seed.*;

import net.minecraft.util.math.*;
import net.minecraft.world.BlockView;

/** プラットフォームで消される前の地形を、実際の生成器の柱サンプルで調べる。 */
public final class EndSpawnBuriedCondition implements SeedCondition {
    /** 埋まりの選び方(tops の値): なし = 51、オーバーハング = 50、それ以外は頂上 o の y(54〜59) */
    public static final int NONE = 51, OVERHANG = 50;

    public String type() {
        return "end_spawn_buried";
    }

    public SeedDimension dimension() {
        return SeedDimension.END;
    }

    public String description() {
        return "エンド(100,49,0)の上の埋まり";
    }

    public Decision evaluate(JsonObject r, EvaluationContext c, int phase, JsonObject m) {
        if (phase < 3 || c.world() == null) return Decision.DEFER;
        BlockView column = c.generator().getColumnSample(100, 0);
        int solid = 0, top = 51;
        for (int y = 52; y < 256; y++)
            if (!column.getBlockState(new BlockPos(100, y, 0)).isAir()) {
                solid++;
                top = y;
            }
        // 埋まり方: プラットフォームが空ける y49〜51 のすぐ上(y52)から続く地形の頂上 o。
        // y52 が空いていて、もっと上に地形がある = オーバーハング(OVERHANG)。上に何もない = なし(NONE)
        int kind;
        if (!column.getBlockState(new BlockPos(100, 52, 0)).isAir()) {
            int o = 52;
            while (o < 255 && !column.getBlockState(new BlockPos(100, o + 1, 0)).isAir()) o++;
            kind = o;
        } else {
            kind = solid > 0 ? OVERHANG : NONE;
        }
        m.addProperty("blocks_above_platform", solid);
        m.addProperty("top_y", top);
        m.addProperty("burial", kind);
        if (r.has("tops")) {
            for (JsonElement e : r.getAsJsonArray("tops"))
                if (e.getAsInt() == kind) return Decision.PASS;
            return Decision.FAIL;
        }
        return solid >= Parameters.integer(r, "min_blocks", 1)
                        && solid <= Parameters.integer(r, "max_blocks", 255)
                ? Decision.PASS
                : Decision.FAIL;
    }
}
