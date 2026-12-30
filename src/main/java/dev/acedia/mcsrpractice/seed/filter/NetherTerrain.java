package dev.acedia.mcsrpractice.seed.filter;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.BlockView;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.biome.Biomes;
import net.minecraft.world.gen.chunk.ChunkGenerator;

/**
 * ネザーの 2 点の間の地形の悪さ(0〜100 点くらい。高いほど悪い)。ワールドを作らずに、地形のノイズだけで決まる。
 *
 * <p>2 点を結ぶ、真ん中がふくらんだ形(一番広い所の幅は片側で距離の 1/4)の中を 16 ブロックおきに見て、縦 1 列ずつ
 * Y32〜120 を 4 ブロックおきに調べる。埋まっている列(空気が約 1 割以下)が一番重く、最大 50 点。
 * 残りは、半分埋まった列、足場がつながらない列、溶岩の海、玄武岩デルタ・ソウルサンドの谷。
 *
 * <p>地形のノイズだけを見るので、玄武岩の柱や木などの、後から置かれるブロックは入らない。
 */
public final class NetherTerrain {
    /** この点数以上なら、移動しにくい地形として外す */
    public static final double LIMIT = 35;

    private static final int STEP = 16, Y_MIN = 32, Y_STEP = 4, LAYERS = 23;
    /** 隣の列とつながっているとみなす高さの差(ブロック・層) */
    private static final int CLIMB = 12, CLIMB_LAYERS = CLIMB / Y_STEP;

    private final int width, height;
    /** 列ごとの、層が空気か(null = 範囲の外) */
    private final boolean[][] air;
    private final int[] airCount;
    /** 一番下の足場の高さ(-1 = ない) */
    private final int[] footing;
    private final boolean[] lavaFloor;

    private NetherTerrain(int width, int height) {
        this.width = width;
        this.height = height;
        air = new boolean[width * height][];
        airCount = new int[width * height];
        footing = new int[width * height];
        lavaFloor = new boolean[width * height];
    }

    /** ブロックの座標の 2 点の間の点数。近すぎて見る列がなければ 0 */
    public static double score(ChunkGenerator generator, int startX, int startZ, int endX, int endZ) {
        double radius = Math.hypot(endX - startX, endZ - startZ) * 0.25;
        int bound = (int) Math.ceil(radius);
        int minX = down(Math.min(startX, endX) - bound), maxX = up(Math.max(startX, endX) + bound);
        int minZ = down(Math.min(startZ, endZ) - bound), maxZ = up(Math.max(startZ, endZ) + bound);
        NetherTerrain t = new NetherTerrain((maxX - minX) / STEP + 1, (maxZ - minZ) / STEP + 1);
        int columns = 0, delta = 0, valley = 0;
        for (int gz = 0; gz < t.height; gz++)
            for (int gx = 0; gx < t.width; gx++) {
                int x = minX + gx * STEP, z = minZ + gz * STEP;
                if (!inside(x, z, startX, startZ, endX, endZ, radius)) continue;
                columns++;
                t.read(gz * t.width + gx, generator.getColumnSample(x, z), x, z);
                Biome biome = generator.getBiomeSource().getBiomeForNoiseGen(x >> 2, 16, z >> 2);
                if (biome == Biomes.BASALT_DELTAS) delta++;
                if (biome == Biomes.SOUL_SAND_VALLEY) valley++;
            }
        return columns == 0 ? 0 : t.total(columns, delta, valley);
    }

    private void read(int cell, BlockView column, int x, int z) {
        BlockPos.Mutable pos = new BlockPos.Mutable();
        boolean[] a = new boolean[LAYERS];
        footing[cell] = -1;
        for (int layer = 0; layer < LAYERS; layer++) {
            int y = Y_MIN + layer * Y_STEP;
            if (!column.getBlockState(pos.set(x, y, z)).isAir()) continue;
            a[layer] = true;
            airCount[cell]++;
            if (footing[cell] >= 0 || !column.getBlockState(pos.set(x, y + 1, z)).isAir()) continue;
            BlockState foot = column.getBlockState(pos.set(x, y - 1, z));
            if (!foot.isAir() && !foot.isOf(Blocks.LAVA)) footing[cell] = y;
        }
        lavaFloor[cell] = column.getBlockState(pos.set(x, Y_MIN - 1, z)).isOf(Blocks.LAVA);
        air[cell] = a;
    }

    private double total(double columns, int delta, int valley) {
        int buried = 0, half = 0, halfNoMiddle = 0, halfAlone = 0, openAlone = 0, lavaLake = 0, walkable = 0;
        for (int cell = 0; cell < air.length; cell++) {
            if (air[cell] == null) continue;
            if (footing[cell] >= 0) walkable++;
            if (airCount[cell] <= 2) buried++;
            else if (half(cell)) {
                half++;
                int middle = 0; // Y60〜90
                for (int layer = 7; layer <= 14; layer++) if (air[cell][layer]) middle++;
                if (middle <= airCount[cell] * 0.30) halfNoMiddle++;
                if (alone(cell, false)) halfAlone++;
            } else if (alone(cell, true)) {
                openAlone++;
                if (lavaFloor[cell]) lavaLake++;
            }
        }
        double lava = lavaLake / columns, slow = Math.max(0, 0.35 - walkable / columns);
        return part(buried / columns, 0.60, 50)
                + part(half / columns, 0.60, 10)
                + part(halfNoMiddle / columns, 0.40, 5)
                + part(halfAlone / columns, 0.40, 5)
                + part(openAlone / columns, 0.40, 10)
                + part(lava, 0.40, 5)
                + (lava >= 0.90 ? 15 : lava >= 0.80 ? 10 : lava >= 0.70 ? 5 : 0)
                + Math.min(15, (delta / columns * slow * 2 + valley / columns * slow) * 15);
    }

    private static double part(double rate, double full, double points) {
        return Math.min(points, rate / full * points);
    }

    /** 空気が 1 割より多く、半分以下 */
    private boolean half(int cell) {
        return airCount[cell] > 2 && airCount[cell] <= LAYERS / 2;
    }

    /** 隣の 4 列のどこへも移れない列か */
    private boolean alone(int cell, boolean open) {
        if (open && footing[cell] < 0) return true;
        int x = cell % width, z = cell / width;
        return !(x + 1 < width && joined(cell, cell + 1, open)
                || x > 0 && joined(cell, cell - 1, open)
                || z + 1 < height && joined(cell, cell + width, open)
                || z > 0 && joined(cell, cell - width, open));
    }

    private boolean joined(int cell, int next, boolean open) {
        if (air[next] == null) return false;
        if (!open) {
            for (int layer = 0; layer < LAYERS; layer++)
                if (air[cell][layer] && airNear(next, layer)) return true;
            return false;
        }
        if (footing[next] >= 0 && Math.abs(footing[next] - footing[cell]) <= CLIMB) return true;
        return half(next) && airNear(next, (footing[cell] - Y_MIN) / Y_STEP);
    }

    private boolean airNear(int cell, int layer) {
        for (int l = Math.max(0, layer - CLIMB_LAYERS); l <= Math.min(LAYERS - 1, layer + CLIMB_LAYERS); l++)
            if (air[cell][l]) return true;
        return false;
    }

    /** 端が細く、真ん中が一番広い形の中か */
    private static boolean inside(int x, int z, int ax, int az, int bx, int bz, double radius) {
        double vx = bx - ax, vz = bz - az, length2 = vx * vx + vz * vz;
        if (length2 <= 0) return false;
        double t = ((x - ax) * vx + (z - az) * vz) / length2;
        if (t < 0 || t > 1) return false;
        double dx = x - (ax + t * vx), dz = z - (az + t * vz), side2 = dx * dx + dz * dz;
        double local = radius * Math.sin(Math.PI * t);
        if (local <= 0) return side2 <= 0.000001;
        return side2 * (radius / local) * (radius / local) <= radius * radius;
    }

    private static int down(int v) {
        return Math.floorDiv(v, STEP) * STEP;
    }

    private static int up(int v) {
        return Math.floorDiv(v + STEP - 1, STEP) * STEP;
    }
}
