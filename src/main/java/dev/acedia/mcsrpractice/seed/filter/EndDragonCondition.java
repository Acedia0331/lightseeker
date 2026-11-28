package dev.acedia.mcsrpractice.seed.filter;

import com.google.gson.*;

import dev.acedia.mcsrpractice.seed.*;
import dev.acedia.mcsrpractice.seed.world.SeedOnlyWorld;

import net.minecraft.entity.EntityType;
import net.minecraft.entity.ai.pathing.Path;
import net.minecraft.entity.ai.pathing.PathNode;
import net.minecraft.entity.boss.dragon.EnderDragonEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.gen.feature.EndSpikeFeature;

import java.util.*;

/**
 * エンドに入ったときのドラゴンの最初の飛び方。1.16.1 のバニラの処理を、本物のドラゴンの経路探しでなぞる:
 *
 * <pre>
 * - ドラゴンは (0, 128, 0) に出て、最初の tick に「いちばん近い経路の点」i を選び、行き先 j への経路を探す(HoldingPatternPhase)。
 *   経路の点は 24 個: 外側 12 個(半径 60)・内側 8 個(半径 40、地面 +15)・中心 4 個(半径 20)。
 *   高さは MOTION_BLOCKING_NO_LEAVES の地面(塔の上なら塔のてっぺん)なので、地形と塔の高さ = シードで決まる
 * - 新しいワールドでは、エンドの戦いがエンドクリスタルを数えるのは 100 tick 後なので、最初の経路を探すときは「クリスタル 0」。
 *   そのため外側の点は使われず、行き先 j = (i - 1) mod 12(外側)には届かず、経路は途中の点で終わる。この終わりの点が最初に向かう場所
 * - 7/8 は diagonal で j = (i - 1) mod 12、1/8 は straight で j = (i + 7) mod 12(HoldingPatternPhase の nextInt(8)。
 *   ドラゴンの乱数はシードと関係ないので、どちらになるかは決まらない)。条件は diagonal のときで判定する
 * - zero cycle の塔 = 最初に向かう点にいちばん近い塔。フロント = その塔が手前(エンドのスポーン (100, 49, 0) の側、x &gt; 0)、
 *   バック = 奥(x &lt; 0)。塔は 36° おきなので、真正面・斜め・横 × フロント/バック に分かれる
 * </pre>
 */
public final class EndDragonCondition implements SeedCondition {
    public String type() {
        return "end_dragon";
    }

    public SeedDimension dimension() {
        return SeedDimension.END;
    }

    public String description() {
        return "エンドのドラゴンの最初の飛び方(フロント/バック)と zero cycle の塔の高さ";
    }

    public void validate(JsonObject r) {
        Parameters.validateCommon(r);
        Parameters.choices(r, "side", "front", "back");
        Parameters.choices(r, "path", "diagonal", "straight");
        if (r.has("zero_heights"))
            for (JsonElement e : r.getAsJsonArray("zero_heights")) e.getAsInt();
    }

    /** 経路の点 n の x, z と、地面からの足し分 */
    static int[] node(int n) {
        float r;
        float step;
        int k;
        int add;
        if (n < 12) {
            r = 60.0F;
            step = 0.2617994F;
            k = n;
            add = 5;
        } else if (n < 20) {
            r = 40.0F;
            step = 0.3926991F;
            k = n - 12;
            add = 15;
        } else {
            r = 20.0F;
            step = 0.7853982F;
            k = n - 20;
            add = 5;
        }
        float a = 2.0F * (-(float) Math.PI + step * k);
        return new int[]{MathHelper.floor(r * MathHelper.cos(a)), MathHelper.floor(r * MathHelper.sin(a)), add};
    }

    public Decision evaluate(JsonObject r, EvaluationContext c, int phase, JsonObject m) {
        if (phase < 3 || c.world() == null) return Decision.DEFER;
        ServerWorld w = c.world();
        // 本物の戦いでは、プレイヤーがいる間 (0, 0) のまわりのチャンクが読み込まれている(EnderDragonFight の DRAGON の印)。
        // 読み込まれていないチャンクは高さ 0 として扱われてしまうので、経路の点のチャンクを先に全部読み込む
        for (int n = 0; n < 24; n++) {
            int[] p = node(n);
            w.getChunk(p[0] >> 4, p[1] >> 4);
            if (!w.isChunkLoaded(p[0] >> 4, p[1] >> 4)) {
                m.addProperty("chunk_not_loaded", n);
                return Decision.DEFER;
            }
        }
        EnderDragonEntity dragon = EntityType.ENDER_DRAGON.create(w);
        if (dragon == null) return Decision.DEFER;
        dragon.refreshPositionAndAngles(0.0D, 128.0D, 0.0D, 0.0F, 0.0F);
        int start = dragon.getNearestPathNodeIndex();
        int[] ends = new int[2];
        for (int k = 0; k < 2; k++) {
            int j = Math.floorMod(k == 0 ? start - 1 : start + 7, 12);
            Path path = dragon.findPath(start, j, null);
            ends[k] = path == null ? -1 : indexOf(path.getEnd());
        }
        List<EndSpikeFeature.Spike> spikes = EndSpikeFeature.getSpikes(new SeedOnlyWorld(c.seed()));
        // 飛び方を straight に決めたときは straight の行き先で判定する(遊ぶワールドでは DragonPath でそうなる)。
        // 旋回がランダムなら、遊ぶワールドと同じくエンドのシードから引いた飛び方で判定する
        String chosen = r.has("path") ? r.get("path").getAsString() : DragonPath.drawsPath(r) ? DragonPath.drawn(c.seed()) : "diagonal";
        int use = chosen.equals("straight") ? 1 : 0;
        if (ends[use] < 0) return Decision.FAIL;
        EndSpikeFeature.Spike tower = nearest(spikes, ends[use]);
        String side = tower.getCenterX() > 0 ? "front" : "back";
        m.addProperty("start_node", start);
        m.addProperty("first_node", ends[use]);
        m.addProperty("path", use == 1 ? "straight" : "diagonal");
        m.addProperty("side", side);
        if (ends[1] >= 0) {
            m.addProperty("side_if_straight", nearest(spikes, ends[1]).getCenterX() > 0 ? "front" : "back");
            m.addProperty("tower_height_if_straight", nearest(spikes, ends[1]).getHeight());
        }
        m.addProperty("zero_tower_height", tower.getHeight());
        m.addProperty("zero_tower_x", tower.getCenterX());
        m.addProperty("zero_tower_z", tower.getCenterZ());
        if (r.has("side") && !r.get("side").getAsString().equals(side)) return Decision.FAIL;
        if (r.has("zero_heights")) {
            boolean ok = false;
            for (JsonElement e : r.getAsJsonArray("zero_heights")) ok |= e.getAsInt() == tower.getHeight();
            if (!ok) return Decision.FAIL;
        }
        return Decision.PASS;
    }

    /** 経路の点の番号(x, z で見分ける) */
    static int indexOf(PathNode n) {
        for (int i = 0; i < 24; i++) {
            int[] p = node(i);
            if (p[0] == n.x && p[1] == n.z) return i;
        }
        return -1;
    }

    static String side(int j) {
        if (j == 10 || j == 11 || j <= 2) return "front";
        if (j >= 4 && j <= 8) return "back";
        return "side";
    }

    static EndSpikeFeature.Spike nearest(List<EndSpikeFeature.Spike> spikes, int j) {
        int[] p = node(j);
        EndSpikeFeature.Spike best = spikes.get(0);
        double bd = Double.MAX_VALUE;
        for (EndSpikeFeature.Spike s : spikes) {
            double d = Math.hypot(s.getCenterX() - p[0], s.getCenterZ() - p[1]);
            if (d < bd) {
                bd = d;
                best = s;
            }
        }
        return best;
    }
}
