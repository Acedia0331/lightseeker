package dev.acedia.mcsrpractice.projectile;

import net.minecraft.util.math.*;
import net.minecraft.util.shape.*;
import net.minecraft.world.World;
import java.util.*;

/** Immediate standing player volume at the teleport destination; no push-out simulation. */
public final class PearlTeleport {
    private PearlTeleport() { }

    public static Box playerBox(Vec3d feet) {
        return new Box(feet.x - .3D, feet.y, feet.z - .3D, feet.x + .3D, feet.y + 1.8D, feet.z + .3D);
    }

    public static double overlap(World world, Vec3d feet) {
        Box body = playerBox(feet);
        List<Box> solids = new ArrayList<>();
        // Vanilla also visits neighboring cells for shapes extending beyond their block (fences, etc.).
        world.getBlockCollisions(null, body).forEach(shape -> solids.addAll(shape.getBoundingBoxes()));
        return fraction(body, solids);
    }

    /** Exact union of the intersecting collision volumes. Shared parts are counted once. */
    public static double fraction(Box body, List<Box> solids) {
        double width = body.maxX-body.minX, height = body.maxY-body.minY, depth = body.maxZ-body.minZ;
        double volume = width*height*depth;
        if (!(volume > 0)) return 0;
        VoxelShape union = VoxelShapes.empty();
        for (Box b : solids) {
            double x0=Math.max(body.minX,b.minX), x1=Math.min(body.maxX,b.maxX);
            double y0=Math.max(body.minY,b.minY), y1=Math.min(body.maxY,b.maxY);
            double z0=Math.max(body.minZ,b.minZ), z1=Math.min(body.maxZ,b.maxZ);
            if (x1 <= x0 || y1 <= y0 || z1 <= z0) continue;
            // Local coordinates avoid unnecessary precision loss far from the world origin.
            union = VoxelShapes.union(union, VoxelShapes.cuboid(x0-body.minX,y0-body.minY,z0-body.minZ,
                    x1-body.minX,y1-body.minY,z1-body.minZ));
        }
        double covered=0;
        for (Box b : union.getBoundingBoxes()) covered+=(b.maxX-b.minX)*(b.maxY-b.minY)*(b.maxZ-b.minZ);
        return Math.max(0,Math.min(1,covered/volume));
    }
}
