package dev.acedia.mcsrpractice.analysis;

import static dev.acedia.mcsrpractice.analysis.DamageWave.*;
import static dev.acedia.mcsrpractice.analysis.ExplosionDamage.*;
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

/** ドラゴンの動き(EnderDragonEntity.tickMovement の移動の部分)と部位の位置を、ダメージの予測のために同じ式で再現する。 */
final class DragonMotion {
    private DragonMotion() {
    }

    static void shiftIn(double[] ys, double y) {
        System.arraycopy(ys, 1, ys, 0, 63);
        ys[63] = y;
    }
    /** getSegmentProperties(n, 1.0F)[1](ys の最後 = latestSegment) */
    static double seg(double[] ys, int n) {
        double a = ys[63 - n];
        double b = ys[62 - n];
        return a + (a - b);
    }
    /** 部位の位置(足元): 0 頭 / 1 首 / 2 胴 / 3 右翼 / 4 左翼 */
    static double[][] parts(double x, double y, double z, float yaw, float yawAcc, boolean sitting, double[] ys) {
        float xr = (float) (seg(ys, 5) - seg(ys, 10)) * 10.0F * (float) DEG;
        float cy = MathHelper.cos(xr);
        float sz = MathHelper.sin(xr);
        float ab = MathHelper.sin(yaw * (float) DEG);
        float ac = MathHelper.cos(yaw * (float) DEG);
        float ad = MathHelper.sin(yaw * (float) DEG - yawAcc * 0.01F);
        float ae = MathHelper.cos(yaw * (float) DEG - yawAcc * 0.01F);
        double af = sitting ? -1.0D : seg(ys, 5) - seg(ys, 0);
        return new double[][]{
                {x + ad * 6.5F * cy, y + af + sz * 6.5F, z - ae * 6.5F * cy},
                {x + ad * 5.5F * cy, y + af + sz * 5.5F, z - ae * 5.5F * cy},
                {x + ab * 0.5F, y, z - ac * 0.5F},
                {x + ac * 4.5F, y + 2.0D, z + ab * 4.5F},
                {x - ac * 4.5F, y + 2.0D, z - ab * 4.5F}};
    }
    /** 部位の大きさ {幅, 高さ}(頭・首・胴・翼) */
    static final double[][] SIZE = {{1, 1}, {3, 3}, {5, 3}, {4, 2}, {4, 2}};
    /** ドラゴンの動き(tickMovement の移動の部分)を1 tick ずつ進める。予測と「ここで爆破したら」の両方で使う */
    static final class Sim implements Cloneable {
        double x, y, z, vx, vy, vz;
        float yaw, acc;
        boolean sitting, slowed;
        double[] ys;
        double[][] pp;
        // 変わらないもの
        Vec3d tgt;
        float maxY, turn0;
        int turnKind, id;

        Sim copy() {
            try {
                Sim s = (Sim) clone();
                s.ys = ys.clone();
                return s;
            } catch (CloneNotSupportedException e) {
                throw new IllegalStateException(e);
            }
        }

        /** false = ここから先は予測しない(着地以外で目標の 10 ブロック以内 = 次の目標は乱数) */
        boolean step() {
            yaw = wrap(yaw);
            shiftIn(ys, y);
            if (!sitting && tgt != null) {
                double dx = tgt.x - x;
                double dy = tgt.y - y;
                double dz = tgt.z - z;
                double dist2 = dx * dx + dy * dy + dz * dz;
                if (id == LANDING && dist2 < 1.0D) {
                    sitting = true; // 着地(座るフェーズへ。その後は動かない)
                } else if (id != LANDING && dist2 < 100.0D) {
                    return false;
                } else {
                    double rawDy = dy;
                    double m = MathHelper.sqrt(dx * dx + dz * dz); // バニラと同じ float の平方根
                    if (m > 0.0D) {
                        dy = Math.max(-maxY, Math.min(maxY, dy / m));
                    }
                    vy += dy * 0.01D;
                    yaw = wrap(yaw);
                    double n = Math.max(-50.0D, Math.min(50.0D, wrapD(180.0D - MathHelper.atan2(dx, dz) * 57.2957763671875D - yaw)));
                    double len = Math.sqrt(dist2);
                    double ux = dx / len;
                    double uy = rawDy / len;
                    double uz = dz / len;
                    double fx = MathHelper.sin(yaw * (float) DEG);
                    double fy = vy;
                    double fz = -MathHelper.cos(yaw * (float) DEG);
                    double fl = Math.sqrt(fx * fx + fy * fy + fz * fz);
                    fx /= fl;
                    fy /= fl;
                    fz /= fl;
                    float o = Math.max(((float) (fx * ux + fy * uy + fz * uz) + 0.5F) / 1.5F, 0.0F);
                    float turn = turnKind == 1 ? speedTurn(vx, vz) : turnKind == 2 ? defaultTurn(vx, vz) : turn0;
                    acc *= 0.8F;
                    acc = (float) (acc + n * turn);
                    yaw += acc * 0.1F;
                    float p = (float) (2.0D / (dist2 + 1.0D));
                    float speed = 0.06F * (o * p + (1.0F - p));
                    vx += speed * MathHelper.sin(yaw * (float) DEG);
                    vz += -speed * MathHelper.cos(yaw * (float) DEG);
                    double mf = slowed ? 0.800000011920929D : 1.0D;
                    x += vx * mf;
                    y += vy * mf;
                    z += vz * mf;
                    double vl = Math.sqrt(vx * vx + vy * vy + vz * vz);
                    double dot = vl == 0 ? 0 : (vx * fx + vy * fy + vz * fz) / vl;
                    double rr = 0.8D + 0.15D * (dot + 1.0D) / 2.0D;
                    vx *= rr;
                    vy *= 0.9100000262260437D;
                    vz *= rr;
                }
            }
            pp = parts(x, y, z, yaw, acc, sitting, ys);
            return true;
        }

        /**
         * 爆発のノックバック(Explosion.collectBlocksAndDamageEntities と同じ式。記録の 31 発で一致を確認):
         * 向き = 爆発の中心 → ドラゴンの位置(目の高さ 6.8)、強さ = (1 - 足元からの距離 / 10) × 見え具合
         */
        void knockback(ServerWorld w, Vec3d c, int[] ex, Entity ctx) {
            double dist = Math.sqrt((x - c.x) * (x - c.x) + (y - c.y) * (y - c.y) + (z - c.z) * (z - c.z)) / POWER2;
            if (dist > 1.0D) {
                return;
            }
            double kx = x - c.x;
            double ky = y + 6.8D - c.y;
            double kz = z - c.z;
            double ab = Math.sqrt(kx * kx + ky * ky + kz * kz);
            if (ab == 0.0D) {
                return;
            }
            // 見え具合はドラゴン本体の当たり判定(16 x 8)。格子を 8 つおきに間引いて計算する
            double expo = exposure(w, c, new Box(x - 8.0D, y, z - 8.0D, x + 8.0D, y + 8.0D, z + 8.0D), ctx, ex, 8);
            double ad = (1.0D - dist) * expo;
            vx += kx / ab * ad;
            vy += ky / ab * ad;
            vz += kz / ab * ad;
        }
    }
    /** ドラゴンが壊せないブロック(タグ dragon_immune)。当たると次の tick の移動が 0.8 倍になる */
    static final java.util.Set<String> IMMUNE = new java.util.HashSet<>(java.util.Arrays.asList(
            "barrier", "bedrock", "end_portal", "end_portal_frame", "end_gateway", "command_block", "repeating_command_block",
            "chain_command_block", "structure_block", "jigsaw", "moving_piston", "obsidian", "crying_obsidian", "end_stone",
            "iron_bars", "respawn_anchor"));
    /**
     * 頭・首・胴の当たり判定の中に、壊せないブロックがあるか(destroyBlocks の戻り値 = 次の tick に遅くなる)。
     * mobGriefing が OFF なら空気以外は全部。軽くするため、爆発の中心から水平 12 ブロック以内だけ調べる
     */
    static boolean slowedAt(ServerWorld w, double[][] pp, double[][] off, Vec3d c, boolean griefing,
                                    java.util.Map<Long, Boolean> cache) {
        for (int i = 0; i < 3; i++) {
            double px = pp[i][0] + off[i][0];
            double py = pp[i][1] + off[i][1];
            double pz = pp[i][2] + off[i][2];
            if (Math.abs(px - c.x) > 12.0D || Math.abs(pz - c.z) > 12.0D) {
                continue;
            }
            double hw = SIZE[i][0] / 2.0D;
            int x1 = MathHelper.floor(px - hw);
            int x2 = MathHelper.floor(px + hw);
            int y1 = MathHelper.floor(py);
            int y2 = MathHelper.floor(py + SIZE[i][1]);
            int z1 = MathHelper.floor(pz - hw);
            int z2 = MathHelper.floor(pz + hw);
            for (int bx = x1; bx <= x2; bx++) {
                for (int by = y1; by <= y2; by++) {
                    for (int bz = z1; bz <= z2; bz++) {
                        long key = BlockPos.asLong(bx, by, bz);
                        Boolean hit = cache.get(key);
                        if (hit == null) {
                            BlockState st = w.getBlockState(new BlockPos(bx, by, bz));
                            boolean solid = st != null && !st.isAir();
                            if (solid && griefing) {
                                solid = IMMUNE.contains(net.minecraft.util.registry.Registry.BLOCK.getId(st.getBlock()).getPath());
                            }
                            hit = solid;
                            cache.put(key, hit);
                        }
                        if (hit) {
                            return true;
                        }
                    }
                }
            }
        }
        return false;
    }
}
