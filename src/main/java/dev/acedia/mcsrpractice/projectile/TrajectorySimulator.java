package dev.acedia.mcsrpractice.projectile;

import net.minecraft.entity.Entity;
import net.minecraft.fluid.Fluid;
import net.minecraft.fluid.FluidState;
import net.minecraft.tag.FluidTags;
import net.minecraft.tag.Tag;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RayTraceContext;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.Optional;
import java.util.function.LongPredicate;
import java.util.function.Predicate;

/**
 * ThrownEntity.tick() / PersistentProjectileEntity.tick() の再現。飛んでいる間の1tickはどちらも同じ順序:
 * <pre>
 * 1. baseTick (Entity.updateWaterState):
 *    a. 水: 触れているか判定し、流れがあれば velocity に流れの向き × 0.014 を足す
 *    b. 溶岩: 流れがあれば velocity に流れの向き × 0.0023333(ネザーは 0.007) を足す
 * 2. 現在位置 -> 現在位置+velocity でレイキャスト (投擲物OUTLINE / 矢COLLIDER / 流体無視)
 *    その区間でエンティティ判定(当たり判定を 0.3 広げた箱)。近い方に当たる
 * 3. 位置 += velocity(減速前の値)
 * 4. velocity *= 水中(種類ごと) / 空中 0.99F
 * 5. velocity.y -= 重力(種類ごと)
 * </pre>
 * 違いは重力・水中の減速・当たり判定の大きさと、当たった後の扱い(ProjectileKind 参照)。
 */
public final class TrajectorySimulator {
    public static final double WATER_PUSH = 0.014D;
    public static final double LAVA_PUSH = 0.0023333333333333335D;
    public static final double LAVA_PUSH_ULTRAWARM = 0.007D;
    /** ProjectileUtil.getEntityCollision: 相手の当たり判定をこれだけ広げる */
    public static final double ENTITY_MARGIN = 0.30000001192092896D;
    private static final double VOID_Y = -64.0D;

    /** Vanilla ThrownEntity uses OUTLINE; PersistentProjectileEntity uses COLLIDER. */
    public static RayTraceContext.ShapeType collisionShape(ProjectileKind kind) {
        return kind.style == ProjectileKind.Style.THROWN ? RayTraceContext.ShapeType.OUTLINE : RayTraceContext.ShapeType.COLLIDER;
    }

    private TrajectorySimulator() {
    }

    /**
     * @param ctx          RayTraceContext に渡すエンティティ。投射物なら実際の所有者と leftOwner を引き継ぐ
     * @param entityFilter 当たりうるエンティティの条件。null ならエンティティ判定をしない
     * @param record       軌道の点列を記録するか(ばらつき計算では false)
     */
    public static TrajectoryPath simulate(ProjectileKind kind, World world, Vec3d start, Vec3d velocity, Entity ctx,
                                          Predicate<Entity> entityFilter, int maxTicks, boolean record) {
        return simulate(kind, world, start, velocity, ctx, entityFilter, null, maxTicks, record);
    }

    /**
     * @param ticking そのチャンク(ChunkPos.toLong)でエンティティが動くか。null なら判定しない。
     *                動かないチャンクに入った最初のtickをパールハングの停止位置として記録する
     */
    public static TrajectoryPath simulate(ProjectileKind kind, World world, Vec3d start, Vec3d velocity, Entity ctx,
                                          Predicate<Entity> entityFilter, LongPredicate ticking,
                                          int maxTicks, boolean record) {
        if (kind == ProjectileKind.FISHING_BOBBER) {
            return simulateBobber(world, start, velocity, ctx, entityFilter, maxTicks, record);
        }
        int hangTick = -1;
        Vec3d hangPos = null;
        int hangIndex = -1;
        List<Vec3d> pts = record ? new ArrayList<Vec3d>() : null;
        BitSet water = new BitSet();
        Vec3d pos = start;
        Vec3d vel = velocity;
        net.minecraft.entity.projectile.ProjectileEntity projectile = ctx instanceof net.minecraft.entity.projectile.ProjectileEntity
                ? (net.minecraft.entity.projectile.ProjectileEntity)ctx : null;
        Entity owner = projectile == null ? ctx : projectile.getOwner();
        Entity excluded = projectile;
        boolean leftOwner = projectile != null && ((dev.acedia.mcsrpractice.mixin.ProjectileOwnerAccessor)projectile).lightseeker$leftOwner();
        boolean ultrawarm = world.getDimension().isUltrawarm();
        if (record) {
            pts.add(pos);
        }

        for (int tick = 0; tick < maxTicks; tick++) {
            if (ticking != null && hangTick < 0
                    && !ticking.test(ChunkPos.toLong(MathHelper.floor(pos.x) >> 4, MathHelper.floor(pos.z) >> 4))) {
                hangTick = tick;
                hangPos = pos;
                hangIndex = record ? pts.size() - 1 : -1;
            }
            if (!isLoaded(world, pos)) {
                return end(kind, pts, water, TrajectoryPath.End.UNLOADED, tick, hangTick, hangPos, hangIndex);
            }

            // ProjectileEntity.tick updates leftOwner before Entity.baseTick/fluid acceleration.
            if (!leftOwner) {
                leftOwner = true;
                if (owner != null) for (Entity entity : world.getEntities(excluded, box(pos, kind.size).stretch(vel).expand(1.0D),
                        e -> !e.isSpectator() && e.collides())) {
                    if (entity.getRootVehicle() == owner.getRootVehicle()) { leftOwner = false; break; }
                }
            }

            // 1. 流体(水 -> 溶岩の順)
            FluidStep w = fluidStep(world, pos, vel, kind.size, FluidTags.WATER, WATER_PUSH);
            vel = w.velocity;
            FluidStep l = fluidStep(world, pos, vel, kind.size, FluidTags.LAVA, ultrawarm ? LAVA_PUSH_ULTRAWARM : LAVA_PUSH);
            vel = l.velocity;
            boolean inWater = w.touching;

            // 2. 衝突判定
            Vec3d next = pos.add(vel);
            BlockHitResult blockHit = world.rayTrace(new RayTraceContext(pos, next,
                    collisionShape(kind), RayTraceContext.FluidHandling.NONE, ctx));
            boolean hitBlock = blockHit.getType() != HitResult.Type.MISS;
            Vec3d segEnd = hitBlock ? blockHit.getPos() : next;

            if (entityFilter != null) {
                Box search = box(pos, kind.size).stretch(vel).expand(1.0D);
                Entity best = null;
                Vec3d bestPoint = null;
                double bestDist = Double.MAX_VALUE;
                for (Entity e : world.getEntities(excluded, search, entityFilter)) {
                    if (!leftOwner && owner != null && e.getRootVehicle() == owner.getRootVehicle()) continue;
                    Optional<Vec3d> p = e.getBoundingBox().expand(ENTITY_MARGIN).rayTrace(pos, segEnd);
                    if (p.isPresent()) {
                        double d = pos.squaredDistanceTo(p.get());
                        if (d < bestDist) {
                            best = e;
                            bestPoint = p.get();
                            bestDist = d;
                        }
                    }
                }
                if (best != null) {
                    if (record) {
                        pts.add(bestPoint);
                    }
                    return new TrajectoryPath(kind, pts, water, TrajectoryPath.End.ENTITY, bestPoint, pos, null,
                            best.getBoundingBox(), best.getType().getTranslationKey(), tick, hangTick, hangPos, hangIndex);
                }
            }

            if (hitBlock) {
                if (record) {
                    pts.add(blockHit.getPos());
                }
                if (kind.style == ProjectileKind.Style.THROWN) {
                    net.minecraft.block.Block block = world.getBlockState(blockHit.getBlockPos()).getBlock();
                    if (block == net.minecraft.block.Blocks.NETHER_PORTAL || block == net.minecraft.block.Blocks.END_GATEWAY)
                        return end(kind, pts, water, TrajectoryPath.End.PORTAL, tick, hangTick, hangPos, hangIndex);
                }
                return new TrajectoryPath(kind, pts, water, TrajectoryPath.End.BLOCK, blockHit.getPos(), pos,
                        blockHit.getSide(), null, null, tick, hangTick, hangPos, hangIndex);
            }

            if (inWater && record) {
                water.set(pts.size() - 1);
            }

            // 3-5. 移動・減速・重力
            vel = vel.multiply(inWater ? kind.waterDrag : ProjectileKind.DRAG_AIR);
            vel = new Vec3d(vel.x, vel.y - kind.gravity, vel.z);
            pos = next;
            if (record) {
                pts.add(pos);
            }

            if (pos.y < VOID_Y) {
                return end(kind, pts, water, TrajectoryPath.End.VOID, tick + 1, hangTick, hangPos, hangIndex);
            }
        }
        return end(kind, pts, water, TrajectoryPath.End.TIMEOUT, maxTicks, hangTick, hangPos, hangIndex);
    }

    /** 釣り竿のウキが消える距離(FishingBobberEntity.removeIfInvalid: 持ち主から 32 ブロックより離れると消える) */
    private static final double BOBBER_RANGE_SQ = 1024.0D;

    /**
     * 釣り竿のウキ(FishingBobberEntity.tick の飛んでいる間)の再現。1 tick の順序:
     * <pre>
     * 1. baseTick: 流体の流れで押される(水・溶岩)
     * 2. 足元のブロックに水があれば(高さ &gt; 0)浮きになって止まる
     * 3. 今の位置 -&gt; 位置+速度 でエンティティに当たるか(当たり判定を 0.3 広げる)。当たったら引っかかる
     * 4. 水の外なら速度.y -= 0.03(移動の前)
     * 5. Entity.move: ブロックにぶつかると止まる(0.25 x 0.25 の箱)
     * 6. 地面に着く・横にぶつかると速度 0(横は、その後まっすぐ落ちる)
     * 7. 速度 *= 0.92
     * </pre>
     * 持ち主から 32 ブロックより離れると消える。地面に着いたところを着地点にする
     */
    public static TrajectoryPath simulateBobber(World world, Vec3d start, Vec3d velocity, Entity ctx,
                                                Predicate<Entity> entityFilter, int maxTicks, boolean record) {
        ProjectileKind kind = ProjectileKind.FISHING_BOBBER;
        List<Vec3d> pts = record ? new ArrayList<Vec3d>() : null;
        BitSet water = new BitSet();
        Vec3d pos = start;
        Vec3d vel = velocity;
        net.minecraft.entity.projectile.ProjectileEntity projectile = ctx instanceof net.minecraft.entity.projectile.ProjectileEntity
                ? (net.minecraft.entity.projectile.ProjectileEntity) ctx : null;
        Entity owner = projectile == null ? ctx : projectile.getOwner();
        Vec3d ownerPos = owner == null ? null : owner.getPos();
        Entity excluded = projectile;
        boolean leftOwner = projectile != null && ((dev.acedia.mcsrpractice.mixin.ProjectileOwnerAccessor) projectile).lightseeker$leftOwner();
        boolean ultrawarm = world.getDimension().isUltrawarm();
        if (record) {
            pts.add(pos);
        }
        for (int tick = 0; tick < maxTicks; tick++) {
            if (!isLoaded(world, pos)) {
                return end(kind, pts, water, TrajectoryPath.End.UNLOADED, tick, -1, null, -1);
            }
            if (ownerPos != null && ownerPos.squaredDistanceTo(pos) > BOBBER_RANGE_SQ) {
                return end(kind, pts, water, TrajectoryPath.End.TOO_FAR, tick, -1, null, -1);
            }
            if (!leftOwner) {
                leftOwner = true;
                if (owner != null) for (Entity entity : world.getEntities(excluded, box(pos, kind.size).stretch(vel).expand(1.0D),
                        e -> !e.isSpectator() && e.collides())) {
                    if (entity.getRootVehicle() == owner.getRootVehicle()) { leftOwner = false; break; }
                }
            }
            // 1. 流体
            FluidStep w = fluidStep(world, pos, vel, kind.size, FluidTags.WATER, WATER_PUSH);
            vel = w.velocity;
            FluidStep l = fluidStep(world, pos, vel, kind.size, FluidTags.LAVA, ultrawarm ? LAVA_PUSH_ULTRAWARM : LAVA_PUSH);
            vel = l.velocity;
            // 2. 水に落ちたら浮きになる
            BlockPos bp = new BlockPos(pos);
            FluidState fs = world.getFluidState(bp);
            boolean inWaterBlock = fs.isIn(FluidTags.WATER);
            if (inWaterBlock && fs.getHeight(world, bp) > 0.0F) {
                return new TrajectoryPath(kind, pts, water, TrajectoryPath.End.BLOCK, pos, pos, Direction.UP,
                        null, null, tick, -1, null, -1);
            }
            // 3. エンティティ
            Vec3d next = pos.add(vel);
            if (entityFilter != null) {
                BlockHitResult blockHit = world.rayTrace(new RayTraceContext(pos, next,
                        RayTraceContext.ShapeType.COLLIDER, RayTraceContext.FluidHandling.NONE, ctx));
                Vec3d segEnd = blockHit.getType() != HitResult.Type.MISS ? blockHit.getPos() : next;
                Box search = box(pos, kind.size).stretch(vel).expand(1.0D);
                Entity best = null;
                Vec3d bestPoint = null;
                double bestDist = Double.MAX_VALUE;
                for (Entity e : world.getEntities(excluded, search, entityFilter)) {
                    if (!leftOwner && owner != null && e.getRootVehicle() == owner.getRootVehicle()) continue;
                    Optional<Vec3d> p = e.getBoundingBox().expand(ENTITY_MARGIN).rayTrace(pos, segEnd);
                    if (p.isPresent()) {
                        double d = pos.squaredDistanceTo(p.get());
                        if (d < bestDist) {
                            best = e;
                            bestPoint = p.get();
                            bestDist = d;
                        }
                    }
                }
                if (best != null) {
                    if (record) {
                        pts.add(bestPoint);
                    }
                    return new TrajectoryPath(kind, pts, water, TrajectoryPath.End.ENTITY, bestPoint, pos, null,
                            best.getBoundingBox(), best.getType().getTranslationKey(), tick, -1, null, -1);
                }
            }
            // 4. 重力(移動の前)
            if (!inWaterBlock) {
                vel = new Vec3d(vel.x, vel.y - kind.gravity, vel.z);
            }
            // 5. ブロックにぶつかりながら動く
            Vec3d moved = net.minecraft.entity.Entity.adjustMovementForCollisions(null, vel, box(pos, kind.size), world,
                    net.minecraft.block.ShapeContext.absent(), new net.minecraft.util.collection.ReusableStream<>(java.util.stream.Stream.empty()));
            boolean onGround = vel.y != moved.y && vel.y < 0.0D;
            boolean horizontal = !MathHelper.approximatelyEquals(vel.x, moved.x) || !MathHelper.approximatelyEquals(vel.z, moved.z);
            pos = pos.add(moved);
            if (w.touching && record) {
                water.set(pts.size() - 1);
            }
            if (record) {
                pts.add(pos);
            }
            if (onGround) {
                return new TrajectoryPath(kind, pts, water, TrajectoryPath.End.BLOCK, pos, pos, Direction.UP,
                        null, null, tick + 1, -1, null, -1);
            }
            // 6-7
            if (horizontal) {
                vel = Vec3d.ZERO;
            }
            vel = vel.multiply(kind.waterDrag);
            if (pos.y < VOID_Y) {
                return end(kind, pts, water, TrajectoryPath.End.VOID, tick + 1, -1, null, -1);
            }
        }
        return end(kind, pts, water, TrajectoryPath.End.TIMEOUT, maxTicks, -1, null, -1);
    }

    /** 一般の命中対象。所有者と乗り物の除外期間はシミュレーション内の leftOwner で判断する。 */
    public static Predicate<Entity> hittableBy(Entity owner) {
        return e -> !e.isSpectator() && e.isAlive() && e.collides();
    }

    private static TrajectoryPath end(ProjectileKind kind, List<Vec3d> pts, BitSet water, TrajectoryPath.End end, int ticks,
                                      int hangTick, Vec3d hangPos, int hangIndex) {
        return new TrajectoryPath(kind, pts, water, end, null, null, null, null, null, ticks, hangTick, hangPos, hangIndex);
    }

    private static boolean isLoaded(World world, Vec3d pos) {
        int cx = MathHelper.floor(pos.x) >> 4;
        int cz = MathHelper.floor(pos.z) >> 4;
        return world.getChunkManager().isChunkLoaded(cx, cz);
    }

    /** 足元中心・一辺 size の当たり判定 */
    static Box box(Vec3d pos, double size) {
        double h = size / 2.0D;
        return new Box(pos.x - h, pos.y, pos.z - h, pos.x + h, pos.y + size, pos.z + h);
    }

    static final class FluidStep {
        final boolean touching;
        final Vec3d velocity;

        FluidStep(boolean touching, Vec3d velocity) {
            this.touching = touching;
            this.velocity = velocity;
        }
    }

    /**
     * Entity.updateMovementInFluid の再現。当たり判定を 0.001 縮めた箱で流体を調べ、
     * 触れていれば流れの向きへ押す(流れのない静水・溶岩溜まりでは押さない)。
     */
    static FluidStep fluidStep(World world, Vec3d pos, Vec3d vel, double size, Tag<Fluid> tag, double speed) {
        double half = size / 2.0D;
        double minX = pos.x - half + 0.001D;
        double maxX = pos.x + half - 0.001D;
        double minY = pos.y + 0.001D;
        double maxY = pos.y + size - 0.001D;
        double minZ = pos.z - half + 0.001D;
        double maxZ = pos.z + half - 0.001D;

        int i = MathHelper.floor(minX);
        int j = MathHelper.ceil(maxX);
        int k = MathHelper.floor(minY);
        int l = MathHelper.ceil(maxY);
        int m = MathHelper.floor(minZ);
        int n = MathHelper.ceil(maxZ);

        double height = 0.0D;
        boolean touching = false;
        Vec3d push = new Vec3d(0.0D, 0.0D, 0.0D);
        int count = 0;

        for (int x = i; x < j; x++) {
            for (int y = k; y < l; y++) {
                for (int z = m; z < n; z++) {
                    BlockPos bp = new BlockPos(x, y, z);
                    FluidState fs = world.getFluidState(bp);
                    if (fs.isIn(tag)) {
                        double top = (double) ((float) y + fs.getHeight(world, bp));
                        if (top >= minY) {
                            touching = true;
                            height = Math.max(top - minY, height);
                            Vec3d flow = fs.getVelocity(world, bp);
                            if (height < 0.4D) {
                                flow = flow.multiply(height);
                            }
                            push = push.add(flow);
                            count++;
                        }
                    }
                }
            }
        }

        if (push.length() > 0.0D) {
            if (count > 0) {
                push = push.multiply(1.0D / (double) count);
            }
            push = push.normalize();   // プレイヤー以外は正規化される
            push = push.multiply(speed);
            if (Math.abs(vel.x) < 0.003D && Math.abs(vel.z) < 0.003D && push.length() < 0.0045000000000000005D) {
                push = push.normalize().multiply(0.0045000000000000005D);
            }
            vel = vel.add(push);
        }
        return new FluidStep(touching, vel);
    }
}
