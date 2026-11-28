package dev.acedia.mcsrpractice.seed.verify;

import net.minecraft.block.*;
import net.minecraft.util.math.*;
import net.minecraft.world.*;
import net.minecraft.world.chunk.*;
import net.minecraft.world.gen.*;
import net.minecraft.world.gen.feature.SingleStateFeatureConfig;

import java.util.*;
import java.util.concurrent.*;

/** 形の推測で湖と渓谷を混同しないため、本物の生成処理が置いた源だけを記録する。 */
public final class GenerationEvidence {
    private static final Set<Long> ENABLED = ConcurrentHashMap.newKeySet();
    private static final Map<Long, Map<String, Set<BlockPos>>> SOURCES = new ConcurrentHashMap<>();
    private static final Map<Long, Set<Long>> COVERED = new ConcurrentHashMap<>();

    public static boolean covered(long seed, int x, int z) {
        return COVERED.getOrDefault(seed, Collections.emptySet())
                .contains(new ChunkPos(x, z).toLong());
    }

    private static final ThreadLocal<Long> CARVER_SEED = new ThreadLocal<>(),
            LAKE_SEED = new ThreadLocal<>();

    public static void enable(long seed) {
        ENABLED.add(seed);
    }

    public static void release(long seed) {
        ENABLED.remove(seed);
        SOURCES.remove(seed);
        COVERED.remove(seed);
    }

    public static void carveBegin(long seed, Chunk chunk) {
        if (ENABLED.contains(seed)) {
            CARVER_SEED.set(seed);
            COVERED.computeIfAbsent(seed, k -> ConcurrentHashMap.newKeySet())
                    .add(chunk.getPos().toLong());
        }
    }

    public static void carveEnd() {
        CARVER_SEED.remove();
    }

    public static Long carveSeed() {
        return CARVER_SEED.get();
    }

    public static void lakeBegin(ServerWorldAccess world, SingleStateFeatureConfig config) {
        LAKE_SEED.remove();
        if (ENABLED.contains(world.getSeed()) && config.state.isOf(Blocks.LAVA))
            LAKE_SEED.set(world.getSeed());
    }

    public static void lakeEnd() {
        LAKE_SEED.remove();
    }

    public static void lakeBlock(BlockPos p, BlockState state, boolean changed) {
        Long seed = LAKE_SEED.get();
        if (seed != null && changed && state.isOf(Blocks.LAVA) && state.get(FluidBlock.LEVEL) == 0)
            record(seed, "lava_pool", p);
    }

    public static void ravineBlock(Chunk chunk, int x, int y, int z, boolean wasLava) {
        Long seed = CARVER_SEED.get();
        if (seed == null) return;
        BlockPos p = new BlockPos(x, y, z);
        if (seed != null
                && !wasLava
                && chunk.getBlockState(p).isOf(Blocks.LAVA)
                && chunk.getBlockState(p).get(FluidBlock.LEVEL) == 0)
        {
            record(seed, "underwater_ravine", p);
            String added=dev.acedia.mcsrpractice.seed.assist.GenerationAssist.addedKind();
            if(added!=null)record(seed,added,p);
        }
    }

    private static void record(long seed, String kind, BlockPos p) {
        SOURCES.computeIfAbsent(seed, k -> new ConcurrentHashMap<>())
                .computeIfAbsent(kind, k -> ConcurrentHashMap.newKeySet())
                .add(p.toImmutable());
    }

    public static Set<BlockPos> sources(long seed, String kind) {
        Map<String, Set<BlockPos>> map = SOURCES.get(seed);
        return map == null || !map.containsKey(kind)
                ? Collections.emptySet()
                : new HashSet<>(map.get(kind));
    }

    private GenerationEvidence() {}
}
