package dev.acedia.mcsrpractice.seed.verify;

import com.google.gson.JsonObject;
import dev.acedia.mcsrpractice.seed.filter.EvaluationContext;
import dev.acedia.mcsrpractice.seed.filter.VanillaStructures;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.NetherPortalBlock;
import net.minecraft.block.pattern.BlockPattern;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.PortalForcer;
import net.minecraft.world.World;
import net.minecraft.world.WorldAccess;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.*;

/** First Nether entry: the vanilla placement search, without block/POI writes.
 * Assumes entry at the source frame's horizontal centre and bottom row.
 * Newly placed blocks exist only in a read-only view; vanilla findPortal and
 * getTeleportTarget resolve the facing and exact arrival position.
 */
public final class NetherArrival {
    private NetherArrival() {}
    public static final class Source {
        public final Vec3d feet;
        public final Direction direction;
        public final JsonObject frame;
        Source(Vec3d feet,Direction direction,JsonObject frame){this.feet=feet;this.direction=direction;this.frame=frame;}
    }
    public static final class Result {
        public final Vec3d pos;
        public final JsonObject measured;
        Result(Vec3d pos,JsonObject measured){this.pos=pos;this.measured=measured;}
    }
    /** Complete the selected structure's legal frame in memory, not in the world. */
    public static Source source(ServerWorld world,VanillaStructures.Hit hit,WorldInspector.Snapshot s){
        JsonObject f=PortalFrames.best(world,s.obsidian,hit.start.getBoundingBox());
        if(!f.has("x"))return null;
        int x=f.get("x").getAsInt(),y=f.get("y").getAsInt(),z=f.get("z").getAsInt();
        int width=f.get("interior_width").getAsInt(),height=f.get("interior_height").getAsInt();
        boolean axisX=f.get("axis").getAsString().equals("x");
        Map<BlockPos,BlockState> blocks=new HashMap<>();
        BlockState portal=Blocks.NETHER_PORTAL.getDefaultState().with(NetherPortalBlock.AXIS,axisX?Direction.Axis.X:Direction.Axis.Z);
        for(int u=0;u<=width+1;u++)for(int v=0;v<=height+1;v++){
            BlockPos p=new BlockPos(x+(axisX?u:0),y+v,z+(axisX?0:u));
            blocks.put(p,u==0||u==width+1||v==0||v==height+1?Blocks.OBSIDIAN.getDefaultState():portal);
        }
        BlockPos inside=new BlockPos(x+(axisX?1:0),y+1,z+(axisX?0:1));
        BlockPattern.Result pattern=NetherPortalBlock.findPortal(view(world,blocks),inside);
        Vec3d feet=new Vec3d(x+(axisX?(width+2)/2.0:0.5),y+1,z+(axisX?0.5:(width+2)/2.0));
        return new Source(feet,pattern.getForwards(),f);
    }
    public static Result evaluate(EvaluationContext c){
        if(c.netherArrival!=null)return c.netherArrival;
        JsonObject m=new JsonObject();
        m.addProperty("virtual_overworld",c.virtualOverworld);
        m.addProperty("source_seed",Long.toString(c.seeds.overworld));m.addProperty("nether_seed",Long.toString(c.seeds.nether));
        if(c.portalFallback!=null||(c.portalSelected&&c.portalSource==null)){
            if(!c.virtualOverworld){m.addProperty("unresolved_source",true);return new Result(null,m);}
            m.addProperty("fallback_reason",c.portalFallback!=null?c.portalFallback:"ruined_portal_frame_unresolved");
            m.addProperty("arrival_kind","legacy_origin_fallback");
            m.addProperty("arrival_x",0);m.addProperty("arrival_y",0);m.addProperty("arrival_z",0);
            return c.netherArrival=new Result(Vec3d.ZERO,m);
        }
        ServerWorld world=c.server.getWorld(World.NETHER);
        Source source=c.portalSource;
        if(source==null){BlockPos spawn=c.server.getOverworld().getSpawnPos();source=new Source(new Vec3d(spawn.getX()+0.5,spawn.getY(),spawn.getZ()+0.5),Direction.SOUTH,null);}
        m.addProperty("source_kind",source.frame==null?"world_spawn":"ruined_portal_frame");
        if(source.frame!=null)m.add("source_frame",source.frame);
        m.addProperty("source_x",source.feet.x);m.addProperty("source_y",source.feet.y);m.addProperty("source_z",source.feet.z);
        m.addProperty("source_direction",source.direction.getName());
        m.addProperty("horizontal_fraction",0.5);m.addProperty("vertical_fraction",1.0);
        double minX=Math.min(-2.9999872E7,world.getWorldBorder().getBoundWest()+16.0);
        double minZ=Math.min(-2.9999872E7,world.getWorldBorder().getBoundNorth()+16.0);
        double maxX=Math.min(2.9999872E7,world.getWorldBorder().getBoundEast()-16.0);
        double maxZ=Math.min(2.9999872E7,world.getWorldBorder().getBoundSouth()-16.0);
        Vec3d target=new Vec3d(MathHelper.clamp(source.feet.x/8.0,minX,maxX),source.feet.y,MathHelper.clamp(source.feet.z/8.0,minZ,maxZ));
        m.addProperty("scaled_x",target.x);m.addProperty("scaled_y",target.y);m.addProperty("scaled_z",target.z);
        VerificationCancel.check();
        BlockPattern.TeleportTarget existing=new PortalForcer(world).getPortal(new BlockPos(target),Vec3d.ZERO,source.direction,0.5,1.0,true);
        Vec3d pos;
        if(existing!=null){pos=existing.pos;m.addProperty("arrival_kind","existing_portal");}
        else{
            Created plan=create(world,target);
            BlockPos origin=new BlockPos(target),nearest=plan.cells.get(0);
            for(BlockPos p:plan.cells)if(p.getSquaredDistance(origin)<nearest.getSquaredDistance(origin)||p.getSquaredDistance(origin)==nearest.getSquaredDistance(origin)&&p.getY()<nearest.getY())nearest=p;
            BlockPattern.Result pattern=NetherPortalBlock.findPortal(view(world,plan.blocks),nearest);
            pos=pattern.getTeleportTarget(source.direction,nearest,1.0,Vec3d.ZERO,0.5).pos;
            m.addProperty("arrival_kind","new_portal");m.addProperty("portal_axis",plan.axis);
            m.addProperty("portal_x",plan.base.getX());m.addProperty("portal_y",plan.base.getY());m.addProperty("portal_z",plan.base.getZ());
            m.addProperty("portal_forwards",pattern.getForwards().getName());
        }
        m.addProperty("arrival_x",pos.x);m.addProperty("arrival_y",pos.y);m.addProperty("arrival_z",pos.z);
        return c.netherArrival=new Result(pos,m);
    }
    /** Signature dispatch survives remapping: no reflective method-name strings. */
    private static WorldAccess view(ServerWorld world,Map<BlockPos,BlockState> blocks){
        return (WorldAccess)Proxy.newProxyInstance(WorldAccess.class.getClassLoader(),new Class<?>[]{WorldAccess.class},(proxy,method,args)->{
            if(method.getReturnType()==BlockState.class&&args!=null&&args.length==1&&args[0] instanceof BlockPos){BlockState state=blocks.get(args[0]);return state==null?world.getBlockState((BlockPos)args[0]):state;}
            try{return method.invoke(world,args);}catch(InvocationTargetException e){throw e.getCause();}
        });
    }
    private static final class Created{
        final Map<BlockPos,BlockState> blocks;final List<BlockPos> cells;final BlockPos base;final String axis;
        Created(Map<BlockPos,BlockState> blocks,List<BlockPos> cells,BlockPos base,String axis){this.blocks=blocks;this.cells=cells;this.base=base;this.axis=axis;}
    }
    // PortalForcer.createPortal: scan order, labels, RNG, solidity and fallback.
    private static Created create(ServerWorld world, Vec3d target) {
        Map<BlockPos,BlockState> overlay=new HashMap<>();
        List<BlockPos> cells=new ArrayList<>();
        int ab;
        int aa;
        int y;
        int x;
        int w;
        int v;
        int u;
        int t;
        double f;
        int s;
        double e;
        int r;
        int i = 16;
        double d = -1.0;
        int j = MathHelper.floor(target.x);
        int k = MathHelper.floor(target.y);
        int l = MathHelper.floor(target.z);
        int m = j;
        int n = k;
        int o = l;
        int p = 0;
        int q = new Random(world.getSeed()).nextInt(4);
        BlockPos.Mutable mutable = new BlockPos.Mutable();
        for (r = j - 16; r <= j + 16; ++r) {
            VerificationCancel.check();
            e = (double)r + 0.5 - target.x;
            for (s = l - 16; s <= l + 16; ++s) {
                f = (double)s + 0.5 - target.z;
                block2: for (t = world.getDimensionHeight() - 1; t >= 0; --t) {
                    if (!world.isAir(mutable.set(r, t, s))) continue;
                    while (t > 0 && world.isAir(mutable.set(r, t - 1, s))) {
                        --t;
                    }
                    for (u = q; u < q + 4; ++u) {
                        v = u % 2;
                        w = 1 - v;
                        if (u % 4 >= 2) {
                            v = -v;
                            w = -w;
                        }
                        for (x = 0; x < 3; ++x) {
                            for (y = 0; y < 4; ++y) {
                                for (int z = -1; z < 4; ++z) {
                                    aa = r + (y - 1) * v + x * w;
                                    ab = t + z;
                                    int ac = s + (y - 1) * w - x * v;
                                    mutable.set(aa, ab, ac);
                                    if (z < 0 && !world.getBlockState(mutable).getMaterial().isSolid() || z >= 0 && !world.isAir(mutable)) continue block2;
                                }
                            }
                        }
                        double g = (double)t + 0.5 - target.y;
                        double h = e * e + g * g + f * f;
                        if (!(d < 0.0) && !(h < d)) continue;
                        d = h;
                        m = r;
                        n = t;
                        o = s;
                        p = u % 4;
                    }
                }
            }
        }
        if (d < 0.0) {
            for (r = j - 16; r <= j + 16; ++r) {
            VerificationCancel.check();
                e = (double)r + 0.5 - target.x;
                for (s = l - 16; s <= l + 16; ++s) {
                    f = (double)s + 0.5 - target.z;
                    block10: for (t = world.getDimensionHeight() - 1; t >= 0; --t) {
                        if (!world.isAir(mutable.set(r, t, s))) continue;
                        while (t > 0 && world.isAir(mutable.set(r, t - 1, s))) {
                            --t;
                        }
                        for (u = q; u < q + 2; ++u) {
                            v = u % 2;
                            w = 1 - v;
                            for (int x2 = 0; x2 < 4; ++x2) {
                                for (y = -1; y < 4; ++y) {
                                    int z = r + (x2 - 1) * v;
                                    aa = t + y;
                                    ab = s + (x2 - 1) * w;
                                    mutable.set(z, aa, ab);
                                    if (y < 0 && !world.getBlockState(mutable).getMaterial().isSolid() || y >= 0 && !world.isAir(mutable)) continue block10;
                                }
                            }
                            double g = (double)t + 0.5 - target.y;
                            double h = e * e + g * g + f * f;
                            if (!(d < 0.0) && !(h < d)) continue;
                            d = h;
                            m = r;
                            n = t;
                            o = s;
                            p = u % 2;
                        }
                    }
                }
            }
        }
        r = p;
        int ad = m;
        int ae = n;
        s = o;
        int af = r % 2;
        int ag = 1 - af;
        if (r % 4 >= 2) {
            af = -af;
            ag = -ag;
        }
        if (d < 0.0) {
            ae = n = MathHelper.clamp(n, 70, world.getDimensionHeight() - 10);
            for (t = -1; t <= 1; ++t) {
                for (u = 1; u < 3; ++u) {
                    for (v = -1; v < 3; ++v) {
                        w = ad + (u - 1) * af + t * ag;
                        x = ae + v;
                        y = s + (u - 1) * ag - t * af;
                        boolean bl = v < 0;
                        mutable.set(w, x, y);
                        overlay.put(mutable.toImmutable(), bl ? Blocks.OBSIDIAN.getDefaultState() : Blocks.AIR.getDefaultState());
                    }
                }
            }
        }
        for (t = -1; t < 3; ++t) {
            for (u = -1; u < 4; ++u) {
                if (t != -1 && t != 2 && u != -1 && u != 3) continue;
                mutable.set(ad + t * af, ae + u, s + t * ag);
                overlay.put(mutable.toImmutable(), Blocks.OBSIDIAN.getDefaultState());
            }
        }
        BlockState blockState = (BlockState)Blocks.NETHER_PORTAL.getDefaultState().with(NetherPortalBlock.AXIS, af == 0 ? Direction.Axis.Z : Direction.Axis.X);
        for (u = 0; u < 2; ++u) {
            for (v = 0; v < 3; ++v) {
                mutable.set(ad + u * af, ae + v, s + u * ag);
                overlay.put(mutable.toImmutable(), blockState);
                cells.add(mutable.toImmutable());
            }
        }
        return new Created(overlay,cells,new BlockPos(ad,ae,s),af==0?"z":"x");
    }
}
