package dev.acedia.mcsrpractice.seed.filter;

import com.google.gson.*;

import dev.acedia.mcsrpractice.seed.*;
import dev.acedia.mcsrpractice.seed.verify.WorldInspector;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.*;
import net.minecraft.world.biome.*;
import net.minecraft.world.biome.source.*;
import net.minecraft.world.dimension.*;
import net.minecraft.world.gen.*;
import net.minecraft.world.gen.chunk.*;

import java.util.*;

/** ワーカーごとに生成器を保持する。ゲームのServerWorldはサーバースレッドでだけ使う。 */
public final class EvaluationContext {
    public final SeedValues seeds;
    public SeedDimension dimension = SeedDimension.OVERWORLD;
    public final MinecraftServer server;
    private final Map<SeedDimension, ChunkGenerator> generators =
            new EnumMap<>(SeedDimension.class);
    private BlockPos spawn, entry;
    public boolean pendingEntry;
    public boolean checkNetherArrival, virtualOverworld, portalSelected;
    public String portalFallback;
    public dev.acedia.mcsrpractice.seed.verify.NetherArrival.Source portalSource;
    public dev.acedia.mcsrpractice.seed.verify.NetherArrival.Result netherArrival;

    /** Precise source is independent of entry, which remains the distance reference. */
    public void selectPortal(VanillaStructures.Hit h, WorldInspector.Snapshot s) {
        if (!checkNetherArrival || server == null) return;
        portalSelected = true;
        portalSource = dev.acedia.mcsrpractice.seed.verify.NetherArrival.source(server.getOverworld(), h, s);
        portalFallback = null;
        netherArrival = null;
    }
    public static final class PortalState {
        final boolean selected;
        final String fallback;
        final dev.acedia.mcsrpractice.seed.verify.NetherArrival.Source source;
        final dev.acedia.mcsrpractice.seed.verify.NetherArrival.Result arrival;
        PortalState(EvaluationContext c) { selected=c.portalSelected; fallback=c.portalFallback; source=c.portalSource; arrival=c.netherArrival; }
    }
    public PortalState portalState() { return checkNetherArrival ? new PortalState(this) : null; }
    public void portalState(PortalState s) {
        portalSelected=s!=null && s.selected;
        portalFallback=s==null ? null : s.fallback;
        portalSource=s==null ? null : s.source;
        netherArrival=s==null ? null : s.arrival;
    }

    public JsonObject assistPlan;
    public JsonArray rejections = new JsonArray();
    private final Map<String, WorldInspector.Snapshot> snapshots = new HashMap<>();

    public EvaluationContext(SeedValues s) {
        this(s, null);
    }

    public EvaluationContext(SeedValues s, MinecraftServer server) {
        seeds = s;
        this.server = server;
    }

    public long seed() {
        return seeds.get(dimension);
    }

    public ChunkGenerator generator() {
        return generator(dimension);
    }

    public ChunkGenerator generator(SeedDimension d) {
        try (dev.acedia.mcsrpractice.seed.profile.SeedProfile.Scope ignored =
                dev.acedia.mcsrpractice.seed.profile.SeedProfile.scope("generator")) {
        if (server != null)
            return server.getWorld(d.worldKey).getChunkManager().getChunkGenerator();
        return generators.computeIfAbsent(
                d,
                k ->
                        k == SeedDimension.OVERWORLD
                                ? GeneratorOptions.createOverworldGenerator(seeds.overworld)
                                : DimensionType.method_28517(seeds.get(k))
                                        .get(k.optionsKey)
                                        .getChunkGenerator());
    
        }
    }

    public ServerWorld world() {
        dev.acedia.mcsrpractice.seed.verify.VerificationCancel.check();
        return server == null ? null : server.getWorld(dimension.worldKey);
    }

    public BlockPos spawn() {
        try (dev.acedia.mcsrpractice.seed.profile.SeedProfile.Scope ignored =
                dev.acedia.mcsrpractice.seed.profile.SeedProfile.scope("spawn")) {
        if (server != null) return server.getOverworld().getSpawnPos();
        if (spawn == null) {
            ChunkGenerator g = generator(SeedDimension.OVERWORLD);
            BiomeSource b = g.getBiomeSource();
            BlockPos p =
                    b.locateBiome(
                            0,
                            g.getSeaLevel(),
                            0,
                            256,
                            b.getSpawnBiomes(),
                            new Random(seeds.overworld));
            ChunkPos c = p == null ? new ChunkPos(0, 0) : new ChunkPos(p);
            spawn = c.getCenterBlockPos().add(8, g.getSpawnHeight(), 8);
        }
        return spawn;
    
        }
    }

    public BlockPos origin(JsonObject j, String def) {
        JsonElement f = j.get("from");
        if (f != null && f.isJsonObject()) {
            JsonObject a = f.getAsJsonObject();
            return new BlockPos(
                    Parameters.integer(a, "x", 0),
                    Parameters.integer(a, "y", 64),
                    Parameters.integer(a, "z", 0));
        }
        String s = f == null ? def : f.getAsString();
        if ("spawn".equals(s)) return spawn();
        if ("spawn_nether".equals(s)) {
            // スポーン地点をネザーの座標にしたところ(廃要塞の距離)
            BlockPos p = spawn();
            return new BlockPos(Math.floorDiv(p.getX(), 8), 64, Math.floorDiv(p.getZ(), 8));
        }
        if ("entry".equals(s)) {
            BlockPos p = entry == null ? spawn() : entry;
            return new BlockPos(Math.floorDiv(p.getX(), 8), 64, Math.floorDiv(p.getZ(), 8));
        }
        return BlockPos.ORIGIN;
    }

    public BlockPos entryOrigin() {
        return entry;
    }

    public void entry(BlockPos pos) {
        entry = pos;
    }

    public boolean knownOrigin(JsonObject j, String def, int phase) {
        String f =
                j.has("from") && j.get("from").isJsonPrimitive()
                        ? j.get("from").getAsString()
                        : def;
        return phase > 1 || (!"spawn".equals(f) && !"entry".equals(f) && !"spawn_nether".equals(f));
    }

    public Biome biome(BlockPos p) {
        try (dev.acedia.mcsrpractice.seed.profile.SeedProfile.Scope ignored =
                dev.acedia.mcsrpractice.seed.profile.SeedProfile.scope("biome")) {
        return server != null
                ? world().getBiome(p)
                : new BiomeAccess(
                                generator().getBiomeSource(),
                                BiomeAccess.hashSeed(seed()),
                                dimension == SeedDimension.NETHER
                                        ? DimensionType.method_28517(seed())
                                                .get(DimensionOptions.NETHER)
                                                .getDimensionType()
                                                .getBiomeAccessType()
                                        : DimensionType.getOverworldDimensionType()
                                                .getBiomeAccessType())
                        .getBiome(p);
    
        }
    }

    public WorldInspector.Snapshot snapshot(VanillaStructures.Hit h) {
        String key = dimension.id + ":" + h.feature.getName() + ":" + h.pos;
        return snapshots.computeIfAbsent(key, k -> WorldInspector.inspect(world(), h));
    }
}
