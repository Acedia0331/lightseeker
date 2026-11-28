package dev.acedia.mcsrpractice.analysis;

import static dev.acedia.mcsrpractice.analysis.DamageWave.*;
import static dev.acedia.mcsrpractice.analysis.DragonMotion.*;
import dev.acedia.mcsrpractice.config.PracticeConfig;
import dev.acedia.mcsrpractice.mixin.EnderDragonAccessor;
import dev.acedia.mcsrpractice.mixin.EntityAccessor;
import dev.acedia.mcsrpractice.mixin.LivingEntityAccessor;
import net.minecraft.block.BedBlock;
import net.minecraft.block.BlockState;
import net.minecraft.block.RespawnAnchorBlock;
import net.minecraft.block.enums.BedPart;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.boss.dragon.EnderDragonEntity;
import net.minecraft.entity.boss.dragon.EnderDragonPart;
import net.minecraft.entity.boss.dragon.phase.Phase;
import net.minecraft.item.BedItem;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RayTraceContext;

/** ベッド・リスポーンアンカーの爆発がドラゴンに入れるダメージ(バニラの Explosion と EnderDragonEntity.damagePart と同じ式)。 */
final class ExplosionDamage {
    private ExplosionDamage() {
    }

    /** 無敵時間を考えない、部位の中で一番大きいダメージ */
    static float rawDamage(ServerWorld w, EnderDragonEntity d, Vec3d c, int[] ex) {
        float best = 0.0F;
        EnderDragonPart headPart = d.partHead;
        // 頭を先に(たいてい一番大きい)。他の部位は、見え具合1でも今の最大を超えないなら光線を飛ばさない
        best = Math.max(best, partDamage(w, headPart, c, ex, true, best));
        EnderDragonPart[] parts = d.getBodyParts();
        if (parts != null) {
            for (EnderDragonPart p : parts) {
                if (p != headPart) {
                    best = Math.max(best, partDamage(w, p, c, ex, false, best));
                }
            }
        }
        return best;
    }
    static float partDamage(ServerWorld w, Entity part, Vec3d c, int[] ex, boolean head, float beat) {
        if (part == null) {
            return 0.0F;
        }
        double dx = part.getX() - c.x;
        double dy = part.getY() - c.y;
        double dz = part.getZ() - c.z;
        double wd = Math.sqrt(dx * dx + dy * dy + dz * dz) / POWER2;
        if (wd > 1.0D) {
            return 0.0F;
        }
        if (adjust(formula(1.0D - wd), head) <= beat) {
            return 0.0F;
        }
        double ac = (1.0D - wd) * exposure(w, c, part, ex);
        return adjust(formula(ac), head);
    }
    static float formula(double ac) {
        return (float) (int) ((ac * ac + ac) / 2.0D * 7.0D * POWER2 + 1.0D);
    }
    static float adjust(float dmg, boolean head) {
        return head ? dmg : dmg / 4.0F + Math.min(dmg, 1.0F);
    }
    /** Explosion.getExposure と同じ格子。爆発の前に消えるブロック(ex)に当たった光線は「通る」と数える */
    static double exposure(ServerWorld w, Vec3d c, Entity e, int[] ex) {
        return exposure(w, c, e.getBoundingBox(), e, ex, 1);
    }
    /** stride = 2 なら格子を1つおきに(未来の予測で頭以外を軽くするため) */
    static double exposure(ServerWorld w, Vec3d c, Box b, Entity e, int[] ex, int stride) {
        double sx = 1.0D / ((b.maxX - b.minX) * 2.0D + 1.0D);
        double sy = 1.0D / ((b.maxY - b.minY) * 2.0D + 1.0D);
        double sz = 1.0D / ((b.maxZ - b.minZ) * 2.0D + 1.0D);
        double gx = (1.0D - Math.floor(1.0D / sx) * sx) / 2.0D;
        double gz = (1.0D - Math.floor(1.0D / sz) * sz) / 2.0D;
        if (sx < 0.0D || sy < 0.0D || sz < 0.0D) {
            return 0.0D;
        }
        int pass = 0;
        int total = 0;
        for (double k = 0.0D; k <= 1.0D; k += sx * stride) {
            for (double l = 0.0D; l <= 1.0D; l += sy * stride) {
                for (double m = 0.0D; m <= 1.0D; m += sz * stride) {
                    double x = b.minX + (b.maxX - b.minX) * k + gx;
                    double y = b.minY + (b.maxY - b.minY) * l;
                    double z = b.minZ + (b.maxZ - b.minZ) * m + gz;
                    BlockHitResult r = w.rayTrace(new RayTraceContext(new Vec3d(x, y, z), c,
                            RayTraceContext.ShapeType.COLLIDER, RayTraceContext.FluidHandling.NONE, e));
                    if (r.getType() == HitResult.Type.MISS || excluded(r.getBlockPos(), ex)) {
                        pass++;
                    }
                    total++;
                }
            }
        }
        return total == 0 ? 0.0D : pass / (double) total;
    }
    static boolean excluded(BlockPos p, int[] ex) {
        for (int i = 0; i + 2 < ex.length; i += 3) {
            if (p.getX() == ex[i] && p.getY() == ex[i + 1] && p.getZ() == ex[i + 2]) {
                return true;
            }
        }
        return false;
    }
}
