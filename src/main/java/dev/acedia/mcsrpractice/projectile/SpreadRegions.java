package dev.acedia.mcsrpractice.projectile;

import net.minecraft.entity.Entity;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RayTraceContext;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 乱数込みの着弾点を「当たった面」ごとに分け、それぞれを円で表す。
 * 矢・雪玉など面に刺さる/当たる種類は、円のうち実際にその面がある部分だけを残す
 * (ブロックの角を狙うと、上面の弧と下の地面の弧のように分かれて出る)。
 */
public final class SpreadRegions {
    /** これ未満の割合しか落ちない面は描かない(32組なら1組だけの外れ値) */
    private static final int MIN_SAMPLES = 2;
    private static final int SEGMENTS = 48;
    private static final double MIN_RADIUS = 0.15D;

    /** 1つの着弾面 */
    public static final class Region {
        /** 円の見えている部分(連続した点列のリスト) */
        public final List<List<Vec3d>> arcs;
        /** 全サンプルのうちこの面に落ちた割合 */
        public final double fraction;

        Region(List<List<Vec3d>> arcs, double fraction) {
            this.arcs = arcs;
            this.fraction = fraction;
        }
    }

    private SpreadRegions() {
    }

    public static List<Region> build(World world, Entity ctx, List<TrajectoryPath> samples, int total) {
        Map<String, List<TrajectoryPath>> groups = new LinkedHashMap<>();
        for (TrajectoryPath p : samples) {
            if (!p.landed()) {
                continue;
            }
            groups.computeIfAbsent(key(p), k -> new ArrayList<>()).add(p);
        }
        List<Region> out = new ArrayList<>();
        for (List<TrajectoryPath> g : groups.values()) {
            if (g.size() < MIN_SAMPLES) {
                continue;
            }
            out.add(region(world, ctx, g, (double) g.size() / total));
        }
        return out;
    }

    /** 同じ面 = 同じ向きで、面の座標が同じ(エンティティは同じ当たり判定) */
    private static String key(TrajectoryPath p) {
        if (p.end == TrajectoryPath.End.ENTITY) {
            return "E" + p.hitEntityBox;
        }
        if (p.hitSide == null) {
            return "B?";
        }
        double plane = p.hitSide.getOffsetX() != 0 ? p.hitPos.x
                : p.hitSide.getOffsetY() != 0 ? p.hitPos.y : p.hitPos.z;
        return "B" + p.hitSide + String.format(Locale.ROOT, "%.3f", plane);
    }

    private static Region region(World world, Entity ctx, List<TrajectoryPath> g, double fraction) {
        TrajectoryPath first = g.get(0);
        ProjectileKind kind = first.kind;

        // 中心と95%半径
        double sx = 0, sy = 0, sz = 0;
        for (TrajectoryPath p : g) {
            Vec3d lp = p.landingPos();
            sx += lp.x;
            sy += lp.y;
            sz += lp.z;
        }
        Vec3d c = new Vec3d(sx / g.size(), sy / g.size(), sz / g.size());
        List<Double> d = new ArrayList<>(g.size());
        for (TrajectoryPath p : g) {
            d.add(p.landingPos().distanceTo(c));
        }
        Collections.sort(d);
        int idx = Math.max(0, Math.min(d.size() - 1, (int) Math.ceil(d.size() * 0.95D) - 1));
        double r = Math.max(MIN_RADIUS, d.get(idx));

        // 円の向き: 面に当たる種類はその面、パール・ポーション(空中の点)とエンティティは水平
        boolean onSurface = kind != ProjectileKind.ENDER_PEARL && !kind.isPotion()
                && first.end == TrajectoryPath.End.BLOCK && first.hitSide != null;
        double nx = 0, ny = 1, nz = 0;
        if (onSurface) {
            nx = first.hitSide.getOffsetX();
            ny = first.hitSide.getOffsetY();
            nz = first.hitSide.getOffsetZ();
        }
        double ux, uy, uz, vx, vy, vz;
        if (Math.abs(ny) > 0.5D) {
            ux = 1; uy = 0; uz = 0; vx = 0; vy = 0; vz = 1;
        } else if (Math.abs(nx) > 0.5D) {
            ux = 0; uy = 1; uz = 0; vx = 0; vy = 0; vz = 1;
        } else {
            ux = 1; uy = 0; uz = 0; vx = 0; vy = 1; vz = 0;
        }

        List<List<Vec3d>> arcs = new ArrayList<>();
        List<Vec3d> cur = new ArrayList<>();
        for (int i = 0; i <= SEGMENTS; i++) {
            double a = Math.PI * 2.0D * i / SEGMENTS;
            double cs = Math.cos(a) * r;
            double sn = Math.sin(a) * r;
            Vec3d p = new Vec3d(c.x + ux * cs + vx * sn, c.y + uy * cs + vy * sn, c.z + uz * cs + vz * sn);
            boolean visible = !onSurface || surfaceAt(world, ctx, p, nx, ny, nz, first);
            if (visible) {
                // 面から少し浮かせてちらつきを防ぐ
                cur.add(p.add(nx * 0.02D, ny * 0.02D, nz * 0.02D));
            } else if (!cur.isEmpty()) {
                arcs.add(cur);
                cur = new ArrayList<>();
            }
        }
        if (!cur.isEmpty()) {
            arcs.add(cur);
        }
        // 始点と終点がつながっている円は1本にまとめる
        if (arcs.size() >= 2) {
            List<Vec3d> firstArc = arcs.get(0);
            List<Vec3d> lastArc = arcs.get(arcs.size() - 1);
            if (firstArc.get(0).squaredDistanceTo(lastArc.get(lastArc.size() - 1)) < 1.0E-9) {
                List<Vec3d> merged = new ArrayList<>(lastArc);
                merged.addAll(firstArc.subList(1, firstArc.size()));
                arcs.set(0, merged);
                arcs.remove(arcs.size() - 1);
            }
        }
        return new Region(arcs, fraction);
    }

    /** 円周上の点 p の真下(面の法線の逆向き)に、同じ面が実際にあるか */
    private static boolean surfaceAt(World world, Entity ctx, Vec3d p, double nx, double ny, double nz,
                                     TrajectoryPath ref) {
        Vec3d from = p.add(nx * 0.1D, ny * 0.1D, nz * 0.1D);
        Vec3d to = p.add(-nx * 0.1D, -ny * 0.1D, -nz * 0.1D);
        BlockHitResult hit = world.rayTrace(new RayTraceContext(from, to,
                TrajectorySimulator.collisionShape(ref.kind), RayTraceContext.FluidHandling.NONE, ctx));
        if (hit.getType() == HitResult.Type.MISS || hit.getSide() != ref.hitSide) {
            return false;
        }
        Vec3d h = hit.getPos();
        double diff = Math.abs((h.x - p.x) * nx + (h.y - p.y) * ny + (h.z - p.z) * nz);
        return diff < 1.0E-3;
    }
}
