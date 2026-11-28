package dev.acedia.mcsrpractice.seed.filter;

import dev.acedia.mcsrpractice.Lang;
import com.google.gson.*;

import dev.acedia.mcsrpractice.seed.*;

import net.minecraft.structure.*;
import net.minecraft.util.math.*;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.chunk.ChunkStatus;
import net.minecraft.world.gen.ChunkRandom;
import net.minecraft.world.gen.chunk.*;
import net.minecraft.world.gen.feature.*;

import java.util.*;

/** 1.16.1の配置メソッドを呼ぶ。塩・間隔はStructuresConfigから取る。 */
public final class VanillaStructures {
    /**
     * 廃ポータルの置かれ方。ワールドを作らずに、RuinedPortalFeature.Start.init と同じ乱数で決める:
     * 構造物の乱数(setCarverSeed)の最初の nextFloat で、普通の型は 0.5 未満なら地下、山の型は 0.5 未満なら山の中。
     * 砂漠は半分埋まり、ジャングルは地上、沼・海は海の底。分からなければ null
     */
    public static String ruinedPortalPlacement(long seed, Hit h) {
        if (h.feature != StructureFeature.RUINED_PORTAL || h.biome == null) return null;
        for (ConfiguredStructureFeature<?, ?> configured : h.biome.method_28413()) {
            if (configured.field_24835 != StructureFeature.RUINED_PORTAL) continue;
            RuinedPortalFeature.Type type = ((RuinedPortalFeatureConfig) configured.field_24836).portalType;
            ChunkRandom r = new ChunkRandom();
            r.setCarverSeed(seed, h.pos.x, h.pos.z);
            switch (type) {
                case DESERT: return "partly_buried";
                case JUNGLE: return "on_land_surface";
                case SWAMP:
                case OCEAN: return "on_ocean_floor";
                case MOUNTAIN: return r.nextFloat() < 0.5F ? "in_mountain" : "on_land_surface";
                case NETHER: return "in_nether";
                default: return r.nextFloat() < 0.5F ? "underground" : "on_land_surface";
            }
        }
        return null;
    }

    /** すぐ使える廃ポータル(地上か、半分埋まり)か。地下・山の中・海の底は使わない。分からなければ使う */
    public static boolean usableRuinedPortal(long seed, Hit h) {
        String p = ruinedPortalPlacement(seed, h);
        return p == null || p.equals("on_land_surface") || p.equals("partly_buried");
    }

    public static final class Hit {
        public final StructureFeature<?> feature;
        public final ChunkPos pos;
        public final double distance;
        public final Biome biome;
        public final String variant;
        public final StructureStart<?> start;

        Hit(StructureFeature<?> f, ChunkPos p, double d, Biome b, String v, StructureStart<?> s) {
            feature = f;
            pos = p;
            distance = d;
            biome = b;
            variant = v;
            start = s;
        }

        public JsonObject json() {
            JsonObject j = new JsonObject();
            j.addProperty("chunk_x", pos.x);
            j.addProperty("chunk_z", pos.z);
            j.addProperty("distance", distance);
            j.addProperty("variant", variant);
            if (biome != null)
                j.addProperty(
                        "biome",
                        net.minecraft.util.registry.Registry.BIOME.getId(biome).toString());
            return j;
        }
    }

    public static StructureFeature<?> feature(String s) {
        switch (s) {
            case "village":
                return StructureFeature.VILLAGE;
            case "buried_treasure":
                return StructureFeature.BURIED_TREASURE;
            case "shipwreck":
                return StructureFeature.SHIPWRECK;
            case "desert_pyramid":
                return StructureFeature.DESERT_PYRAMID;
            case "ruined_portal":
                return StructureFeature.RUINED_PORTAL;
            case "fortress":
                return StructureFeature.FORTRESS;
            case "bastion":
                return StructureFeature.BASTION_REMNANT;
            case "divine_fossil":
                return StructureFeature.NETHER_FOSSIL;
            default:
                throw new IllegalArgumentException(Lang.t("対応していない構造物です: %s", s));
        }
    }

    // protectedなバニラ条件を公開するだけの橋。再実装やリフレクションを避ける。
    private static final class TreasureBridge extends BuriedTreasureFeature {
        TreasureBridge() {
            super(BuriedTreasureFeatureConfig.CODEC);
        }

        boolean test(long seed, ChunkRandom r, int x, int z, BuriedTreasureFeatureConfig c) {
            return super.shouldStartAt(null, null, seed, r, x, z, null, new ChunkPos(x, z), c);
        }
    }

    private static final class FortressBridge extends NetherFortressFeature {
        FortressBridge() {
            super(DefaultFeatureConfig.CODEC);
        }

        boolean test(ChunkRandom r) {
            return super.shouldStartAt(null, null, 0, r, 0, 0, null, null, FeatureConfig.DEFAULT);
        }
    }

    private static final class BastionBridge extends BastionRemnantFeature {
        BastionBridge() {
            super(BastionRemnantFeatureConfig.CODEC);
        }

        boolean test(ChunkRandom r) {
            return super.shouldStartAt(null, null, 0, r, 0, 0, null, null, null);
        }
    }

    private static final TreasureBridge TREASURE = new TreasureBridge();
    private static final FortressBridge FORTRESS = new FortressBridge();
    private static final BastionBridge BASTION = new BastionBridge();

    public static boolean randomAllows(
            StructureFeature<?> f, long seed, ChunkRandom r, ChunkPos p) {
        if (f == StructureFeature.BURIED_TREASURE)
            return TREASURE.test(
                    seed,
                    r,
                    p.x,
                    p.z,
                    (BuriedTreasureFeatureConfig) DefaultBiomeFeatures.BURIED_TREASURE.field_24836);
        if (f == StructureFeature.FORTRESS) return FORTRESS.test(r);
        if (f == StructureFeature.BASTION_REMNANT) return BASTION.test(r);
        return true;
    }

    /** ワールドに記録されている構造物の始まり(生成補助で中身や周りを測る) */
    public static Hit fromWorld(net.minecraft.server.world.ServerWorld w, String kind, int cx, int cz) {
        StructureFeature<?> f = feature(kind);
        StructureStart<?> s = w.getChunk(cx, cz, net.minecraft.world.chunk.ChunkStatus.STRUCTURE_STARTS).getStructureStart(f);
        return new Hit(f, new ChunkPos(cx, cz), 0, null, "", s);
    }

    /**
     * 沈没船の型(テンプレート名。例: shipwreck/rightsideup_fronthalf)。ワールドを作らずに、
     * ShipwreckFeature.Start と同じ乱数(構造物の種 → 向き → 型)で部品を1つ作って読む。
     */
    public static String shipwreckTemplate(long seed, ChunkPos p, Biome biome) {
        net.minecraft.world.gen.feature.ShipwreckFeatureConfig config = null;
        for (ConfiguredStructureFeature<?, ?> configured : biome.method_28413())
            if (configured.field_24835 == StructureFeature.SHIPWRECK)
                config = (net.minecraft.world.gen.feature.ShipwreckFeatureConfig) configured.field_24836;
        if (config == null) return "";
        ChunkRandom r = new ChunkRandom();
        r.setCarverSeed(seed, p.x, p.z);
        net.minecraft.util.BlockRotation rotation = net.minecraft.util.BlockRotation.random(r);
        List<net.minecraft.structure.StructurePiece> pieces = new ArrayList<>();
        synchronized (dev.acedia.mcsrpractice.seed.assist.VanillaTemplates.class) {
            net.minecraft.structure.ShipwreckGenerator.addParts(dev.acedia.mcsrpractice.seed.assist.VanillaTemplates.manager(),
                    new BlockPos(p.x * 16, 90, p.z * 16), rotation, pieces, r, config);
        }
        return pieces.isEmpty() ? "" : pieces.get(0).getTag().getString("Template");
    }

    /** 沈没船の型ごとのチェスト: 前半分は鉄のチェスト(treasure)がなく、後ろ半分は食料のチェスト(supply)がない */
    public static boolean shipwreckHasIronChest(String template) {
        return !template.contains("fronthalf");
    }

    public static boolean shipwreckHasFoodChest(String template) {
        return !template.contains("backhalf");
    }

    public static List<Hit> find(
            EvaluationContext c, JsonObject rule, String kind, int phase, int def) {
        try (dev.acedia.mcsrpractice.seed.profile.SeedProfile.Scope ignored =
                dev.acedia.mcsrpractice.seed.profile.SeedProfile.scope("structures")) {
        StructureFeature<?> f = feature(kind);
        StructureConfig cfg =
                phase == 1
                        ? StructuresConfig.DEFAULT_STRUCTURES.get(f)
                        : c.generator().getConfig().method_28600(f);
        BlockPos o = c.origin(rule, c.dimension == SeedDimension.OVERWORLD ? "spawn" : "origin");
        int radius = Parameters.radius(rule, def);
        int ox = Math.floorDiv(o.getX(), 16),
                oz = Math.floorDiv(o.getZ(), 16),
                spacing = cfg.getSpacing();
        List<Hit> hits = new ArrayList<>();
        ChunkRandom random = new ChunkRandom();
        for (int rx = Math.floorDiv(ox - radius, spacing);
                rx <= Math.floorDiv(ox + radius, spacing);
                rx++)
            for (int rz = Math.floorDiv(oz - radius, spacing);
                    rz <= Math.floorDiv(oz + radius, spacing);
                    rz++) {
                if (Thread.currentThread().isInterrupted())
                    throw new java.util.concurrent.CancellationException();
                ChunkPos p = f.method_27218(cfg, c.seed(), random, rx * spacing, rz * spacing);
                double distance = Parameters.distance(o, p.x, p.z, rule);
                if (!Parameters.inRange(distance, rule, def)
                        || !randomAllows(f, c.seed(), random, p)) continue;
                Biome biome = null;
                String variant = "";
                StructureStart<?> start = null;
                if (phase >= 2) {
                    try (dev.acedia.mcsrpractice.seed.profile.SeedProfile.Scope sample =
                            dev.acedia.mcsrpractice.seed.profile.SeedProfile.scope("biome")) {
                    biome =
                            c.generator()
                                    .getBiomeSource()
                                    .getBiomeForNoiseGen((p.x << 2) + 2, 0, (p.z << 2) + 2);
                    }
                    if (!biome.hasStructureFeature(f)) continue;
                    if (f == StructureFeature.SHIPWRECK) variant = shipwreckTemplate(c.seed(), p, biome);
                    if (f == StructureFeature.BASTION_REMNANT) {
                        for (ConfiguredStructureFeature<?, ?> configured : biome.method_28413())
                            if (configured.field_24835 == f) {
                                ChunkRandom r = new ChunkRandom();
                                r.setCarverSeed(c.seed(), p.x, p.z);
                                String pool =
                                        ((BastionRemnantFeatureConfig) configured.field_24836)
                                                .getRandom(r)
                                                .startPool
                                                .getPath();
                                variant =
                                        pool.contains("units")
                                                ? "housing"
                                                : pool.contains("hoglin_stable")
                                                        ? "stable"
                                                        : pool.contains("treasure")
                                                                ? "treasure"
                                                                : "bridge";
                            }
                    }
                }
                if (phase >= 3 && c.world() != null) {
                    start =
                            c.world()
                                    .getChunk(p.x, p.z, ChunkStatus.STRUCTURE_STARTS)
                                    .getStructureStarts()
                                    .get(f);
                    c.world().getChunk(p.x, p.z);
                    if (start == null || !start.hasChildren()) continue;
                }
                hits.add(new Hit(f, p, distance, biome, variant, start));
            }
        hits.sort(
                Comparator.comparingDouble((Hit h) -> h.distance)
                        .thenComparingInt(h -> h.pos.x)
                        .thenComparingInt(h -> h.pos.z));
        return hits;
    
        }
    }

    private VanillaStructures() {}
}
