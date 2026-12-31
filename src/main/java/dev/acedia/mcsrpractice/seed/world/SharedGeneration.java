package dev.acedia.mcsrpractice.seed.world;

import net.minecraft.util.math.Direction;
import net.minecraft.util.math.DirectionTransformation;
import net.minecraft.world.gen.ProbabilityConfig;
import net.minecraft.world.gen.carver.Carver;
import net.minecraft.world.gen.carver.RavineCarver;
import net.minecraft.world.gen.carver.UnderwaterRavineCarver;
import net.minecraft.world.gen.surfacebuilder.*;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;

/**
 * 1.16.1 の生成には、ゲーム全体で1つしかない物に、作っている途中の値を覚えさせる所がある。
 * 複数のワールドを同時に作っても値が混ざらないようにする(1つずつ作ったときの結果は変わらない)。
 *
 * <ul>
 *   <li>地表(ネザー・メサ・氷の海): シードごとのノイズを覚える → シードごとに別の物を使う
 *   <li>渓谷: 高さごとの広がりの表を書き換えながら掘る → スレッドごとに別の物を使う
 *   <li>要塞・ネザー要塞: 残りの部品の表が1つしかない → 部品の並びを決める間、ほかのワールドを待たせる(StructureFeature)
 *   <li>重み付きのブロック選び: 中身を並べ替えて選ぶ → 選ぶ間、ほかのスレッドを待たせる(WeightedBlockStateProvider)
 *   <li>予約 tick の番号: 同じ番号が出ると片方が消える → 重ならない数え方にする(ScheduledTick)
 *   <li>向きの変換の表・村や廃要塞の部品の表: 初めて使うときに作る → 先に全部作っておく
 * </ul>
 */
public final class SharedGeneration {
    /** 開発用の比較で、直しがないとどうなるかを見るときだけ true */
    public static volatile boolean disabled;

    private SharedGeneration() {}

    // ---- 地表

    private static final Map<SurfaceBuilder<?>, Supplier<SurfaceBuilder<?>>> SURFACES = new IdentityHashMap<>();

    static {
        SURFACES.put(SurfaceBuilder.BADLANDS, () -> new BadlandsSurfaceBuilder(TernarySurfaceConfig.CODEC));
        SURFACES.put(SurfaceBuilder.WOODED_BADLANDS, () -> new WoodedBadlandsSurfaceBuilder(TernarySurfaceConfig.CODEC));
        SURFACES.put(SurfaceBuilder.ERODED_BADLANDS, () -> new ErodedBadlandsSurfaceBuilder(TernarySurfaceConfig.CODEC));
        SURFACES.put(SurfaceBuilder.FROZEN_OCEAN, () -> new FrozenOceanSurfaceBuilder(TernarySurfaceConfig.CODEC));
        SURFACES.put(SurfaceBuilder.NETHER, () -> new NetherSurfaceBuilder(TernarySurfaceConfig.CODEC));
        SURFACES.put(SurfaceBuilder.NETHER_FOREST, () -> new NetherForestSurfaceBuilder(TernarySurfaceConfig.CODEC));
        SURFACES.put(SurfaceBuilder.SOUL_SAND_VALLEY, () -> new SoulSandValleySurfaceBuilder(TernarySurfaceConfig.CODEC));
        SURFACES.put(SurfaceBuilder.BASALT_DELTAS, () -> new BasaltDeltasSurfaceBuilder(TernarySurfaceConfig.CODEC));
    }

    /** シード → 地表の物 → そのシード専用の物。ノイズを作り終えてから入れるので、入った後は読むだけ */
    private static final Map<Long, Map<SurfaceBuilder<?>, SurfaceBuilder<?>>> BY_SEED = new ConcurrentHashMap<>();
    /** これより多くのシードがたまったら空にする(必要になればまた同じ物を作る) */
    private static final int MAX_SEEDS = 64;

    /** シードのノイズを覚える地表か。覚えるものは、共有の物には何も書かない */
    public static boolean remembersSeed(SurfaceBuilder<?> shared) {
        return !disabled && SURFACES.containsKey(shared);
    }

    @SuppressWarnings("unchecked")
    public static <C extends SurfaceConfig> SurfaceBuilder<C> surface(SurfaceBuilder<C> shared, long seed) {
        if (!remembersSeed(shared)) return shared;
        Map<SurfaceBuilder<?>, SurfaceBuilder<?>> own = BY_SEED.get(seed);
        if (own == null) {
            if (BY_SEED.size() >= MAX_SEEDS) BY_SEED.clear();
            own = BY_SEED.computeIfAbsent(seed, k -> new ConcurrentHashMap<>());
        }
        SurfaceBuilder<?> builder = own.get(shared);
        if (builder == null)
            builder = own.computeIfAbsent(shared, k -> {
                SurfaceBuilder<?> fresh = SURFACES.get(k).get();
                fresh.initSeed(seed);
                return fresh;
            });
        return (SurfaceBuilder<C>) builder;
    }

    // ---- 渓谷

    private static final ThreadLocal<RavineCarver> RAVINE =
            ThreadLocal.withInitial(() -> new RavineCarver(ProbabilityConfig.CODEC));
    private static final ThreadLocal<UnderwaterRavineCarver> UNDERWATER_RAVINE =
            ThreadLocal.withInitial(() -> new UnderwaterRavineCarver(ProbabilityConfig.CODEC));

    public static Carver<?> carver(Carver<?> shared) {
        if (disabled) return shared;
        if (shared == Carver.CANYON) return RAVINE.get();
        if (shared == Carver.UNDERWATER_CANYON) return UNDERWATER_RAVINE.get();
        return shared;
    }

    // ---- 予約 tick

    private static final AtomicLong TICKS = new AtomicLong();

    public static long nextTickId() {
        return TICKS.getAndIncrement();
    }

    // ---- 向きの変換

    private static boolean prepared;

    /** 裏のワールドを作る前に呼ぶ */
    public static synchronized void prepare() {
        if (prepared) return;
        net.minecraft.structure.pool.StructurePoolBasedGenerator.init();
        for (DirectionTransformation t : DirectionTransformation.values()) t.map(Direction.NORTH);
        prepared = true;
    }
}
