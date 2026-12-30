package dev.acedia.mcsrpractice.analysis;

import net.minecraft.block.BlockState;
import net.minecraft.entity.Entity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.world.Difficulty;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * ブレイズスポナーの周りで、今ブレイズが湧ける場所の割合。
 *
 * <pre>
 * MobSpawnerLogic.update と MobEntity.canSpawn (1.16.1):
 * - 湧く位置は、水平がスポナーの中心 + (乱数 - 乱数) * 4(中心に近いほど出やすい)、足元の高さがスポナーの -1・0・+1 段から均等
 * - 0.6x1.8 の体がブロック・液体・inanimate なエンティティ(生き物・着火した TNT・落下中のブロック・ボート)と重ならない
 * - 足元の明るさが 0.5 以下(ネザーでは明るさ 11 以下)
 * 湧けない位置は、どの理由でも水平の長方形になる。高さごとに長方形の和を取り、出やすさで重みを付けて足す。
 * スポナー自身がふさぐ分は必ず残るので、それを除いた残りを 100% とする。
 * </pre>
 */
final class SpawnSpace {
    static final int RANGE = 4;
    private static final double HALF = 0.3D;
    private static final double HEIGHT = 1.8D;
    private static final double EPS = 1.0E-7D;
    /** スポナーだけがあるときに空いている割合 */
    private static final double ALONE = new SpawnSpace().addSpawner().open();

    /** 足元の高さ(-1・0・+1)ごとの、湧けない位置の長方形 {x0, z0, x1, z1}。座標はスポナーのブロックの角から */
    private final List<List<double[]>> blocked = new ArrayList<>();

    SpawnSpace() {
        for (int i = 0; i < 3; i++) {
            blocked.add(new ArrayList<>());
        }
    }

    private SpawnSpace addSpawner() {
        addBody(0, 0, 0, 1, 1, 1);
        return this;
    }

    /** 体が重なってはいけない箱 */
    void addBody(double x0, double y0, double z0, double x1, double y1, double z1) {
        for (int i = 0; i < 3; i++) {
            double feet = i - 1;
            if (y1 > feet + EPS && y0 < feet + HEIGHT - EPS) {
                blocked.get(i).add(new double[]{x0 - HALF, z0 - HALF, x1 + HALF, z1 + HALF});
            }
        }
    }

    /** 明るすぎる足元のブロック */
    void addBright(int x, int feet, int z) {
        blocked.get(feet + 1).add(new double[]{x, z, x + 1, z + 1});
    }

    /** 湧ける割合(0〜1)。スポナーがふさぐ分を除く */
    double ratio() {
        addSpawner();
        return open() / ALONE;
    }

    private double open() {
        double sum = 0;
        for (List<double[]> rects : blocked) {
            sum += 1 - covered(rects);
        }
        return sum / 3;
    }

    private static double covered(List<double[]> rects) {
        double[] xs = edges(rects, 0);
        double[] zs = edges(rects, 1);
        boolean[][] hit = new boolean[xs.length][zs.length];
        for (double[] r : rects) {
            int x1 = Arrays.binarySearch(xs, clamp(r[2]));
            int z0 = Arrays.binarySearch(zs, clamp(r[1]));
            int z1 = Arrays.binarySearch(zs, clamp(r[3]));
            for (int x = Arrays.binarySearch(xs, clamp(r[0])); x < x1; x++) {
                Arrays.fill(hit[x], z0, z1, true);
            }
        }
        double sum = 0;
        for (int x = 0; x + 1 < xs.length; x++) {
            double wx = below(xs[x + 1]) - below(xs[x]);
            for (int z = 0; z + 1 < zs.length; z++) {
                if (hit[x][z]) {
                    sum += wx * (below(zs[z + 1]) - below(zs[z]));
                }
            }
        }
        return sum;
    }

    private static double[] edges(List<double[]> rects, int axis) {
        return rects.stream().flatMapToDouble(r -> java.util.stream.DoubleStream.of(clamp(r[axis]), clamp(r[axis + 2])))
                .sorted().distinct().toArray();
    }

    private static double clamp(double v) {
        return Math.max(0.5D - RANGE, Math.min(0.5D + RANGE, v));
    }

    /** 湧く位置が v より小さい確率(乱数2つの差 = 三角形の分布) */
    private static double below(double v) {
        double t = (v - 0.5D) / RANGE;
        return t < 0 ? (1 + t) * (1 + t) / 2 : 1 - (1 - t) * (1 - t) / 2;
    }

    /** サーバースレッドで呼ぶ。周りのチャンクが読み込まれていなければ NaN */
    static double measure(ServerWorld world, BlockPos spawner) {
        if (world.getDifficulty() == Difficulty.PEACEFUL) {
            return 0;
        }
        if (!world.isRegionLoaded(spawner.add(-RANGE, -2, -RANGE), spawner.add(RANGE, 2, RANGE))) {
            return Double.NaN;
        }
        SpawnSpace s = new SpawnSpace();
        BlockPos.Mutable p = new BlockPos.Mutable();
        for (int x = -RANGE; x <= RANGE; x++) {
            for (int z = -RANGE; z <= RANGE; z++) {
                // フェンスは高さ 1.5 なので、足元の2段下から見る
                for (int y = -2; y <= 2; y++) {
                    p.set(spawner.getX() + x, spawner.getY() + y, spawner.getZ() + z);
                    BlockState state = world.getBlockState(p);
                    if (!state.getFluidState().isEmpty()) {
                        s.addFluid(x, y, z);
                    }
                    for (Box b : state.getCollisionShape(world, p).getBoundingBoxes()) {
                        s.addBody(x + b.minX, y + b.minY, z + b.minZ, x + b.maxX, y + b.maxY, z + b.maxZ);
                    }
                    if (y >= -1 && y <= 1 && world.getBrightness(p) > 0.5F) {
                        s.addBright(x, y, z);
                    }
                }
            }
        }
        for (Entity e : world.getEntities((Entity) null, new Box(spawner).expand(RANGE, 2, RANGE))) {
            if (e.inanimate && !e.removed) {
                Box b = e.getBoundingBox().offset(-spawner.getX(), -spawner.getY(), -spawner.getZ());
                s.addBody(b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ);
            }
        }
        return s.ratio();
    }

    /** 液体は、体が少しでも入るブロックにあれば湧けない(水位は関係ない) */
    void addFluid(int x, int y, int z) {
        addBody(x, y, z, x + 1, y + 1, z + 1);
    }

    /** 表示用の整数。少しでも湧けるなら 0 にせず、少しでもふさがっていれば 100 にしない */
    static int percent(double ratio) {
        int v = (int) Math.round(ratio * 100);
        if (v == 0 && ratio > EPS) {
            return 1;
        }
        return v == 100 && ratio < 1 - EPS ? 99 : v;
    }
}
