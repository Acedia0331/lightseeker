package dev.acedia.mcsrpractice.seed.world;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.registry.RegistryKey;
import net.minecraft.world.World;
import net.minecraft.world.biome.source.BiomeAccess;
import net.minecraft.world.gen.GeneratorOptions;
import net.minecraft.world.gen.chunk.ChunkGenerator;

import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

/** MinecraftServer.createWorlds の生成器・BiomeAccessの種を、ServerWorld生成前に揃える。 */
public final class SeedWorldHooks {
    public static void creation(Args args) {
        MinecraftServer server = args.get(0);
        RegistryKey<World> key = args.get(4);
        com.google.gson.JsonObject record = WorldSeeds.record(server);
        if (record != null
                && record.has("filter")
                && record.get("filter").toString().contains("lava_source_near"))
            dev.acedia.mcsrpractice.seed.verify.GenerationEvidence.enable(
                    WorldSeeds.current(server).overworld);
        if(record!=null&&record.has("verification")&&record.get("verification").getAsString().equals("pending")
                &&record.has("generation_assist")&&(record.getAsJsonObject("generation_assist").getAsJsonArray("ravines").size()>0
                        ||record.getAsJsonObject("generation_assist").has("lava_lakes")&&record.getAsJsonObject("generation_assist").getAsJsonArray("lava_lakes").size()>0))
            dev.acedia.mcsrpractice.seed.verify.GenerationEvidence.enable(WorldSeeds.current(server).overworld);
        Long seed = WorldSeeds.seed(server, key);
        if (seed != null) {
            ChunkGenerator generator = args.get(8);
            args.set(8, GeneratorSeeds.reseed(generator, seed));
            args.set(10, BiomeAccess.hashSeed(seed));
        }
    }

    public static long dragonSeed(ServerWorld world, GeneratorOptions options) {
        Long seed = WorldSeeds.seed(world.getServer(), world.getRegistryKey());
        return seed == null ? options.getSeed() : seed;
    }

    public static void closing(MinecraftServer server) {
        com.google.gson.JsonObject record = WorldSeeds.record(server);
        if (record != null
                && record.has("token")
                && (!record.has("played") || !record.get("played").getAsBoolean()))
            try {
                dev.acedia.mcsrpractice.seed.SeedPicker.game()
                        .provider
                        .cancel(record.get("token").getAsString());
            } catch (Exception e) {
                org.apache.logging.log4j.LogManager.getLogger("MCSR SeedPicker")
                        .warn("予約の解放に失敗", e);
            }
        dev.acedia.mcsrpractice.seed.verify.GenerationEvidence.release(
                WorldSeeds.current(server).overworld);
    }

    private SeedWorldHooks() {}
}
