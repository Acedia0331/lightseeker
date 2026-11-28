package dev.acedia.mcsrpractice.seed.verify;

import com.google.gson.*;

import net.minecraft.loot.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.Identifier;

/** 1.16.1の実際のルート表を読み、独立なn回の交易の分布を畳み込む。 */
public final class BarterProbability {
    public static double[] distribution(MinecraftServer server) {
        JsonObject table =
                LootManager.toJson(
                                server.getLootManager()
                                        .getTable(
                                                new Identifier(
                                                        "minecraft:gameplay/piglin_bartering")))
                        .getAsJsonObject();
        JsonArray pools = table.getAsJsonArray("pools");
        if (pools.size() != 1) throw new IllegalArgumentException("交易表のプール数がバニラと異なります");
        JsonObject pool = pools.get(0).getAsJsonObject();
        if (pool.get("rolls").getAsInt() != 1) throw new IllegalArgumentException("交易は1ロールのみ対応");
        double total = 0, weight = 0;
        int min = 1, max = 1;
        for (JsonElement e : pool.getAsJsonArray("entries")) {
            JsonObject entry = e.getAsJsonObject();
            if (entry.has("conditions")
                    || entry.has("quality") && entry.get("quality").getAsInt() != 0)
                throw new IllegalArgumentException("バニラ以外の交易条件は未対応");
            int w = entry.has("weight") ? entry.get("weight").getAsInt() : 1;
            total += w;
            if (entry.has("name") && entry.get("name").getAsString().equals("minecraft:obsidian")) {
                weight += w;
                if (entry.has("functions"))
                    for (JsonElement fn : entry.getAsJsonArray("functions")) {
                        JsonObject f = fn.getAsJsonObject();
                        if (!"minecraft:set_count".equals(f.get("function").getAsString()))
                            throw new IllegalArgumentException("黒曜石の未知の関数");
                        JsonElement count = f.get("count");
                        if (count.isJsonPrimitive()) min = max = count.getAsInt();
                        else {
                            min =
                                    (int)
                                            Math.floor(
                                                    count.getAsJsonObject()
                                                            .get("min")
                                                            .getAsDouble());
                            max =
                                    (int)
                                            Math.floor(
                                                    count.getAsJsonObject()
                                                            .get("max")
                                                            .getAsDouble());
                        }
                    }
            }
        }
        if (total <= 0 || max > 1024 || min < 0)
            throw new IllegalArgumentException("交易表の個数・重みが不正です");
        double[] a = new double[max + 1];
        a[0] = 1 - weight / total;
        for (int k = min; k <= max; k++) a[k] += weight / total / (max - min + 1);
        return a;
    }

    public static double atLeast(double[] one, int gold, int need) {
        if (need <= 0) return 1;
        if (gold < 0 || gold > 20000 || need > 2048)
            throw new IllegalArgumentException("交易計算の上限を超えました");
        double[] dp = new double[need + 1];
        dp[0] = 1;
        for (int i = 0; i < gold; i++) {
            double[] next = new double[need + 1];
            for (int j = 0; j <= need; j++)
                for (int k = 0; k < one.length; k++) next[Math.min(need, j + k)] += dp[j] * one[k];
            dp = next;
        }
        return Math.max(0, Math.min(1, dp[need]));
    }

    private BarterProbability() {}
}
