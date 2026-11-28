package dev.acedia.mcsrpractice.seed;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.acedia.mcsrpractice.seed.world.WorldSeeds;
import net.minecraft.server.MinecraftServer;

/**
 * エンドのドラゴンの最初の飛び方 diagonal / straight を決める。
 *
 * <pre>
 * - バニラは HoldingPatternPhase で、最初の行き先を選ぶときにドラゴンの乱数で nextInt(8) を引き、0 なら straight(1/8)、
 *   それ以外なら diagonal(7/8)。ドラゴンの乱数はシードと関係ないので、シードの条件にはできない
 * - SeedPicker で飛び方を決めた条件のワールドでは、ワールドを作るときに mcsrpractice_seeds.json に dragon_path を書き、
 *   最初の 1 回だけ nextInt(8) の結果を差し替える(DragonPathMixin)。使ったら dragon_path_done を書き、2 回目からはバニラのまま
 * </pre>
 */
public final class DragonPath {
    private DragonPath() {
    }

    /**
     * 条件の JSON のエンドから、このワールドの最初の飛び方("diagonal" / "straight")。決めることがなければ null。
     * 旋回はランダムで、向き・zero cycle の塔の高さを決めているときは、エンドのシードから 7/8 ダイアグナル・1/8 ストレートで引いた飛び方。
     * 条件の判定(EndDragonCondition)も同じ飛び方の塔で見るので、ランダムの確率のまま、指定した向き・高さになる
     */
    public static String of(JsonObject filter, long endSeed) {
        if (filter == null || !filter.has("end") || !filter.get("end").isJsonArray()) {
            return null;
        }
        JsonObject rule = find(filter.getAsJsonArray("end"));
        if (rule == null) {
            return null;
        }
        if (rule.has("path")) {
            return rule.get("path").getAsString();
        }
        return drawsPath(rule) ? drawn(endSeed) : null;
    }

    /** 旋回がランダムで、向きか塔の高さを決めている */
    public static boolean drawsPath(JsonObject rule) {
        return !rule.has("path") && (rule.has("side") || rule.has("zero_heights"));
    }

    /** エンドのシードから引いた飛び方(ゲーム内と同じ 1/8 でストレート) */
    public static String drawn(long endSeed) {
        return new java.util.Random(endSeed ^ 0x6472616730L).nextInt(8) == 0 ? "straight" : "diagonal";
    }

    private static JsonObject find(JsonArray a) {
        for (JsonElement e : a) {
            if (!e.isJsonObject()) {
                continue;
            }
            JsonObject o = e.getAsJsonObject();
            if (o.has("type") && "end_dragon".equals(o.get("type").getAsString())) {
                return o;
            }
            if (o.has("all") && o.get("all").isJsonArray()) {
                JsonObject s = find(o.getAsJsonArray("all"));
                if (s != null) {
                    return s;
                }
            }
        }
        return null;
    }

    /** このワールドで、まだ使っていない飛び方の指定。なければ null */
    public static String pending(MinecraftServer server) {
        try {
            JsonObject r = WorldSeeds.record(server);
            if (r == null || !r.has("dragon_path") || r.has("dragon_path_done")) {
                return null;
            }
            return r.get("dragon_path").getAsString();
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** 指定を使ったことを書く(2 回目からはバニラのまま) */
    public static void done(MinecraftServer server) {
        try {
            JsonObject r = WorldSeeds.record(server);
            if (r == null) {
                return;
            }
            r.addProperty("dragon_path_done", true);
            WorldSeeds.update(server, r);
        } catch (Exception ignored) {
            // 書けなくても戦いは続ける
        }
    }
}
