package dev.acedia.mcsrpractice.seed.world;

import dev.acedia.mcsrpractice.Lang;
import com.google.gson.*;

import dev.acedia.mcsrpractice.seed.*;

import net.minecraft.server.MinecraftServer;
import net.minecraft.util.WorldSavePath;
import net.minecraft.util.registry.RegistryKey;
import net.minecraft.world.World;

import java.io.*;
import java.nio.file.*;
import java.util.*;

/** 生成前に保存した次元シードを、再読込時にも使う。設定OFFでも既存のsplitは保持する。 */
public final class WorldSeeds {
    public static final String FILE = "mcsrpractice_seeds.json";
    private static final Map<MinecraftServer, JsonObject> RECORDS =
            Collections.synchronizedMap(new WeakHashMap<>());

    public static JsonObject record(MinecraftServer server) {
        synchronized (RECORDS) {
            if (RECORDS.containsKey(server)) return RECORDS.get(server);
            Path p = server.getSavePath(WorldSavePath.ROOT).resolve(FILE);
            JsonObject j = null;
            if (Files.exists(p))
                try {
                    j = SeedFiles.read(p);
                    if (j.get("schema").getAsInt() != 1) throw new IOException(Lang.t("未対応の保存形式"));
                    SeedValues.read(j.getAsJsonObject("seeds"));
                } catch (Exception e) {
                    throw new IllegalStateException(Lang.t("次元シードが破損しています。異なる地形で続けることを防ぐため停止します: %s", p), e);
                }
            RECORDS.put(server, j);
            return j;
        }
    }

    public static Long seed(MinecraftServer server, RegistryKey<World> key) {
        JsonObject record = record(server);
        SeedDimension d = SeedDimension.of(key);
        return record == null || d == null
                ? null
                : SeedValues.read(record.getAsJsonObject("seeds")).get(d);
    }

    /**
     * @param verified 裏のワールドで確かめ済みのシード。作った後の確認(SeedVerification.onCreated)をしない
     */
    public static void write(Path world, SeedProvider.Reservation reservation, boolean verified) throws IOException {
        JsonObject j = reservation.json();
        j.addProperty("schema", 1);
        j.addProperty("practice_only", true);
        j.addProperty("played", false);
        j.addProperty("verification", verified ? "PASS" : "pending");
        // 交易の最低保証(黒曜石も)を使った条件なら、このワールドの交易の並びを決まったものにする(BarterRandom)
        j.addProperty("fixed_barter", BarterRandom.needsFixed(reservation.filter.json));
        // ドラゴンの最初の飛び方(diagonal / straight)を決めた条件なら、最初の 1 回だけその飛び方にする(DragonPath)
        String dragonPath = DragonPath.of(reservation.filter.json, reservation.seeds.end);
        if (dragonPath != null) j.addProperty("dragon_path", dragonPath);
        if (verified) j.addProperty("verified_before_creation", true);
        SeedFiles.atomic(world.resolve(FILE), j);
        Files.write(
                world.resolve("mcsrpractice_seed_info.txt"),
                ("練習用シード選別 / practice only\n"
                                + reservation.filter.name
                                + "\n"
                                + reservation.seeds.json()
                                + "\n")
                        .getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    public static SeedValues current(MinecraftServer server) {
        JsonObject r = record(server);
        return r == null
                ? SeedValues.single(server.getSaveProperties().getGeneratorOptions().getSeed())
                : SeedValues.read(r.getAsJsonObject("seeds"));
    }

    public static void update(MinecraftServer server, JsonObject j) throws IOException {
        SeedFiles.atomic(server.getSavePath(WorldSavePath.ROOT).resolve(FILE), j);
        RECORDS.put(server, j);
    }

    private WorldSeeds() {}
}
