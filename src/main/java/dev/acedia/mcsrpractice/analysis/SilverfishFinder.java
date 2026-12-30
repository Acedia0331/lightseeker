package dev.acedia.mcsrpractice.analysis;

import dev.acedia.mcsrpractice.config.PracticeConfig;
import dev.acedia.mcsrpractice.mixin.MobSpawnerLogicAccessor;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.block.entity.MobSpawnerBlockEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.Frustum;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.chunk.WorldChunk;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * スポナー探知(preemptive navigation の練習用)。
 *
 * <pre>
 * preemptive navigation: F3 の円グラフ(Shift+F3)の gameRenderer → level → entities → blockentities を見ながら視点を回すと、
 * スポナーを含むサブチャンク(16x16x16)が描画対象に入った向きで blockentities の割合が跳ね上がる。
 * 描画対象になるかはブロック単位ではなくサブチャンク単位(視錐台カリングはサブチャンクの箱で判定する)で、壁は関係ない。
 *
 * この mod の判定:
 * - 対象: クライアントが読み込んでいるチャンク(描画距離の範囲)のスポナーのうち、設定で ON の種類
 *   (シルバーフィッシュ = 要塞のポータル部屋 / ブレイズ = フォートレス / マグマキューブ = 廃要塞の宝部屋 / その他)
 * - 「視界に入っている」: スポナーを含むサブチャンクの箱が、ゲームがその描画フレームで使った視錐台(Frustum)に入るか。
 *   視錐台は WorldRenderer.setupTerrain に渡されたものをそのまま使う(FOV の変化・画面の縦横比・視点の揺れも込み)。
 *   取れなかったときは設定の FOV から自前で計算する
 * - 「実際に描画された」: BlockEntityRenderDispatcher.render がそのスポナーについて呼ばれたか
 *   (= 円グラフの blockentities に時間が乗る。洞窟カリングで隠れたサブチャンクは描画されない)
 * - チェスト: 同じ判定で、視界に入っているサブチャンクのチェストを数える(チェストも blockentities を押し上げるので誤検知の元)
 * </pre>
 */
public final class SilverfishFinder {
    public static final SilverfishFinder INSTANCE = new SilverfishFinder();

    /** 探す種類 */
    public enum Kind {
        SILVERFISH("silverfish", "シルバーフィッシュ", 0xFFB0B0C0),
        BLAZE("blaze", "ブレイズ", 0xFFFFB020),
        MAGMA_CUBE("magma_cube", "マグマキューブ", 0xFFFF5020),
        ZOMBIE("zombie", "ゾンビ", 0xFF60C0FF),
        SKELETON("skeleton", "スケルトン", 0xFF60C0FF),
        SPIDER("spider", "クモ", 0xFF60C0FF),
        CAVE_SPIDER("cave_spider", "洞窟グモ", 0xFF60C0FF),
        OTHER(null, "その他", 0xFF60C0FF);

        public final String path;
        public final String label;
        public final int color;

        Kind(String path, String label, int color) {
            this.path = path;
            this.label = label;
            this.color = color;
        }

        public boolean enabled() {
            return path==null?PracticeConfig.finderOther:PracticeConfig.finderTargetEnabled("minecraft:"+path);
        }

        static Kind of(String path) {
            for (Kind k : values()) {
                if (path.equals(k.path)) {
                    return k;
                }
            }
            return OTHER;
        }
    }

    public static final class Spawner {
        public final BlockPos pos;
        public final Kind kind;
        public final Identifier entityId;

        Spawner(BlockPos pos, Kind kind, Identifier entityId) {
            this.pos = pos;
            this.kind = kind;
            this.entityId = entityId;
        }

        /** スポナーを含むサブチャンクの箱 */
        public Box section() {
            return sectionOf(pos);
        }
    }

    /** 種類ごとのまとめ(HUD 用) */
    public static final class Summary {
        public Kind kind;
        public Identifier entityId;
        public boolean inView;
        /** 視界に入っているサブチャンクにあるこのモブのスポナーの数 */
        public int inViewCount;
        /** 実際に描画された(円グラフに出る) */
        public boolean drawn;
        /** 視界に入っているうち一番近いものまでの距離 */
        public double distance = Double.NaN;
        /** 視界に入っていないとき、一番近いものへ向けるための視点の動き(度)。右・下が + */
        public double turnYaw;
        public double turnPitch;
    }

    /** 視界内のチェストの数(HUD 用) */
    public static final class ChestCount {
        /** 描画距離内の総数 */
        public int loaded;
        /** 視界に入っているサブチャンクにある数 */
        public int inView;
        /** そのうち実際に描画された数 */
        public int drawn;
    }

    /** ゲームがこのフレームで使った視錐台(WorldRendererMixin が入れる) */
    public static volatile Frustum frustum;
    /** 実際に描画されたスポナーと時刻(BlockEntityRenderDispatcherMixin が入れる) */
    private static final Map<BlockPos, Long> DRAWN = new HashMap<>();
    private static final Map<BlockPos, Long> CHEST_DRAWN = new HashMap<>();

    public List<Spawner> loaded = Collections.emptyList();
    public List<BlockPos> chests = Collections.emptyList();
    private int cooldown;
    private Object cachedWorld;
    private static final java.util.Set<String> seenTypes=new java.util.concurrent.ConcurrentSkipListSet<>();

    private SilverfishFinder() {
    }

    /** Called on client world replacement, including disconnect; identity matters even for the same dimension. */
    public void worldChanged(Object world) {
        if (cachedWorld == world) return;
        cachedWorld = world;
        loaded = Collections.emptyList();
        chests = Collections.emptyList();
        DRAWN.clear();
        CHEST_DRAWN.clear();
        frustum = null;
        cooldown = 0;
    }

    /** Despite its Yarn name, getSquaredRenderDistance is passed as a radius to Vec3d.isInRange by vanilla. */
    public static boolean withinRenderDistance(double squaredDistance,double renderRadius) { return squaredDistance < renderRadius * renderRadius; }

    public static boolean withinIconRange(Vec3d camera,BlockPos block) {
        return withinRenderDistance(camera.squaredDistanceTo(Vec3d.ofCenter(block)),64);
    }

    public static void onBlockEntityRendered(BlockEntity be) {
        if (!PracticeConfig.silverfishFinder || dev.acedia.mcsrpractice.state.PieGuard.quiet()) {
            return;
        }
        // バニラはここで「カメラから getSquaredRenderDistance(64ブロック)以内」を確かめ、外なら何も描かない。
        // それより遠いものは描画されていない扱いにする
        MinecraftClient mc = MinecraftClient.getInstance();
        try {
            Vec3d cam = mc.gameRenderer.getCamera().getPos();
            BlockPos p = be.getPos();
            double dx = p.getX() + 0.5D - cam.x;
            double dy = p.getY() + 0.5D - cam.y;
            double dz = p.getZ() + 0.5D - cam.z;
            if (!withinRenderDistance(dx * dx + dy * dy + dz * dz, be.getSquaredRenderDistance())) {
                return;
            }
        } catch (RuntimeException ignored) {
            // カメラが無いときはそのまま
        }
        if (be instanceof MobSpawnerBlockEntity) {
            DRAWN.put(be.getPos(), System.currentTimeMillis());
        } else if (be instanceof ChestBlockEntity && PracticeConfig.finderChests) {
            CHEST_DRAWN.put(be.getPos(), System.currentTimeMillis());
        }
    }

    public void tick(MinecraftClient mc) {
        worldChanged(mc.world);
        if (dev.acedia.mcsrpractice.state.PieGuard.quiet()) {
            loaded=Collections.emptyList(); chests=Collections.emptyList(); DRAWN.clear(); CHEST_DRAWN.clear(); cooldown=0; frustum=null; return;
        }
        if (!PracticeConfig.silverfishFinder || mc.world == null || mc.player == null) {
            loaded = Collections.emptyList();
            chests = Collections.emptyList();
            DRAWN.clear();
            CHEST_DRAWN.clear();
            return;
        }
        if (--cooldown <= 0) {
            cooldown = 20;
            List<BlockPos> ch = new ArrayList<>();
            loaded = scan(mc, PracticeConfig.finderChests ? ch : null);
            chests = ch;
            DRAWN.keySet().removeIf(p -> !isLoaded(p));
            long old = System.currentTimeMillis() - 5000L;
            CHEST_DRAWN.values().removeIf(t -> t < old);
        }
    }

    private boolean isLoaded(BlockPos p) {
        for (Spawner s : loaded) {
            if (s.pos.equals(p)) {
                return true;
            }
        }
        return false;
    }

    private static List<Spawner> scan(MinecraftClient mc, List<BlockPos> chestsOut) {
        List<Spawner> out = new ArrayList<>();
        int r = mc.options.viewDistance + 1;
        int pcx = mc.player.getBlockPos().getX() >> 4;
        int pcz = mc.player.getBlockPos().getZ() >> 4;
        for (int cx = pcx - r; cx <= pcx + r; cx++) {
            for (int cz = pcz - r; cz <= pcz + r; cz++) {
                WorldChunk chunk = mc.world.getChunkManager().getWorldChunk(cx, cz, false);
                if (chunk == null) {
                    continue;
                }
                for (BlockEntity be : chunk.getBlockEntities().values()) {
                    if (be instanceof ChestBlockEntity) {
                        if (chestsOut != null) {
                            chestsOut.add(be.getPos().toImmutable());
                        }
                        continue;
                    }
                    if (!(be instanceof MobSpawnerBlockEntity)) {
                        continue;
                    }
                    try {
                        Identifier id = ((MobSpawnerLogicAccessor) ((MobSpawnerBlockEntity) be).getLogic()).mcsrpractice$getEntityId();
                        if (id == null) {
                            continue;
                        }
                        Kind k = Kind.of(id.getPath());
                        seenTypes.add(id.toString());
                        out.add(new Spawner(be.getPos().toImmutable(), k, id));
                    } catch (RuntimeException ignored) {
                        // 中身が読めないスポナーは飛ばす
                    }
                }
            }
        }
        return out;
    }

    /** Disabled targets remain cached so switching them back on works immediately. */
    public List<Spawner> targetSpawners() {
        List<Spawner> out=new ArrayList<>();
        for(Spawner s:loaded)if(PracticeConfig.finderTargetEnabled(s.entityId.toString()))out.add(s);
        return out;
    }
    /** 枠で囲むスポナー。「視界内のスポナーを表示する」と同じ 64 ブロック以内 */
    public List<Spawner> boxedSpawners(Vec3d camera) {
        List<Spawner> out=new ArrayList<>();
        for(Spawner s:targetSpawners())if(withinIconRange(camera,s.pos))out.add(s);
        return out;
    }
    public List<Summary> profilerSummary(MinecraftClient mc) {
        return PracticeConfig.silverfishFinder&&PracticeConfig.finderOnPie?summarize(mc):Collections.emptyList();
    }
    public List<String> targetIds() {
        java.util.LinkedHashSet<String> ids=new java.util.LinkedHashSet<>();
        for(Kind k:Kind.values())if(k.path!=null)ids.add("minecraft:"+k.path);
        java.util.SortedSet<String> extra=new java.util.TreeSet<>(seenTypes);extra.addAll(PracticeConfig.finderMobTargets.keySet());
        ids.addAll(extra);ids.remove("minecraft:pig");return new ArrayList<>(ids);
    }
    public static String targetLabel(String id) {
        Identifier key=new Identifier(id);
        if(key.getNamespace().equals("minecraft"))for(Kind k:Kind.values())if(key.getPath().equals(k.path))return k.label;
        return net.minecraft.entity.EntityType.get(id).map(t->t.getName().getString()).orElse(id);
    }

    /** 描画フレームごとに、モブごとのまとめを作る(「その他」もゾンビ・スケルトンなどモブごとに分ける) */
    public List<Summary> summarize(MinecraftClient mc) {
        List<Summary> out = new ArrayList<>();
        if (loaded.isEmpty()) {
            return out;
        }
        Camera cam = mc.gameRenderer.getCamera();
        Vec3d c = cam.getPos();
        Frustum f = frustum;
        long now = System.currentTimeMillis();
        Map<Identifier, Summary> map = new java.util.LinkedHashMap<>();
        Map<Identifier, Double> nearestAny = new HashMap<>();
        for (Spawner s : loaded) {
            if(!PracticeConfig.finderTargetEnabled(s.entityId.toString()) || !withinIconRange(c,s.pos))continue;
            Summary sum = map.computeIfAbsent(s.entityId, k -> {
                Summary x = new Summary();
                x.kind = s.kind;
                x.entityId = s.entityId;
                return x;
            });
            Box box = s.section();
            boolean view = f != null ? f.isVisible(box) : ownFrustum(mc, cam, box);
            Long drawnAt = DRAWN.get(s.pos);
            double d = Math.sqrt(c.squaredDistanceTo(new Vec3d(s.pos.getX() + 0.5D, s.pos.getY() + 0.5D, s.pos.getZ() + 0.5D)));
            if (view) {
                sum.inView = true;
                sum.inViewCount++;
                if (Double.isNaN(sum.distance) || d < sum.distance) {
                    sum.distance = d;
                }
            }
            if (view && drawnAt != null && now - drawnAt < 150L) {
                sum.drawn = true;
            }
            // 一番近いサブチャンクの中心へ向けるための視点の動き
            Double best = nearestAny.get(s.entityId);
            if (best == null || d < best) {
                nearestAny.put(s.entityId, d);
                Vec3d center = box.getCenter();
                double dx = center.x - c.x;
                double dy = center.y - c.y;
                double dz = center.z - c.z;
                double yaw = -Math.toDegrees(Math.atan2(dx, dz));
                double pitch = -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
                sum.turnYaw = wrap(yaw - cam.getYaw());
                sum.turnPitch = pitch - cam.getPitch();
            }
        }
        out.addAll(map.values());
        out.sort((a, b) -> a.kind != b.kind ? a.kind.ordinal() - b.kind.ordinal() : a.entityId.toString().compareTo(b.entityId.toString()));
        return out;
    }

    /** 描画フレームごとに、視界に入っているサブチャンクのチェストを数える。チェストの探知が OFF・1つも無いなら null */
    public ChestCount countChests(MinecraftClient mc) {
        List<BlockPos> list = chests;
        if (!PracticeConfig.finderChests || list.isEmpty()) {
            return null;
        }
        Camera cam = mc.gameRenderer.getCamera();
        Frustum f = frustum;
        long now = System.currentTimeMillis();
        ChestCount c = new ChestCount();
        c.loaded = list.size();
        for (BlockPos p : list) {
            if(!withinIconRange(cam.getPos(),p))continue;
            Box box = sectionOf(p);
            if (f != null ? f.isVisible(box) : ownFrustum(mc, cam, box)) {
                c.inView++;
                Long t = CHEST_DRAWN.get(p);
                if (t != null && now - t < 150L) {
                    c.drawn++;
                }
            }
        }
        return c;
    }

    static Box sectionOf(BlockPos pos) {
        int sx = pos.getX() >> 4;
        int sy = pos.getY() >> 4;
        int sz = pos.getZ() >> 4;
        return new Box(sx * 16, sy * 16, sz * 16, sx * 16 + 16, sy * 16 + 16, sz * 16 + 16);
    }

    private static double wrap(double d) {
        d %= 360.0D;
        if (d >= 180.0D) {
            d -= 360.0D;
        }
        if (d < -180.0D) {
            d += 360.0D;
        }
        return d;
    }

    /** 視錐台が取れないとき: 設定の FOV と縦横比から、箱の角のどれかが視野に入るか */
    private static boolean ownFrustum(MinecraftClient mc, Camera cam, Box b) {
        double yaw = Math.toRadians(cam.getYaw());
        double pitch = Math.toRadians(cam.getPitch());
        double fx = -Math.sin(yaw) * Math.cos(pitch);
        double fy = -Math.sin(pitch);
        double fz = Math.cos(yaw) * Math.cos(pitch);
        double rx = -Math.cos(yaw);
        double rz = -Math.sin(yaw);
        double ux = -rz * fy;
        double uy = rz * fx - rx * fz;
        double uz = rx * fy;
        double tanV = Math.tan(Math.toRadians(mc.options.fov / 2.0D));
        double aspect = mc.getWindow().getFramebufferWidth() / (double) Math.max(1, mc.getWindow().getFramebufferHeight());
        double tanH = tanV * aspect;
        Vec3d c = cam.getPos();
        for (int i = 0; i < 8; i++) {
            double dx = ((i & 1) == 0 ? b.minX : b.maxX) - c.x;
            double dy = ((i & 2) == 0 ? b.minY : b.maxY) - c.y;
            double dz = ((i & 4) == 0 ? b.minZ : b.maxZ) - c.z;
            double z = dx * fx + dy * fy + dz * fz;
            if (z <= 0.05D) {
                continue;
            }
            double x = dx * rx + dz * rz;
            double y = dx * ux + dy * uy + dz * uz;
            if (Math.abs(x) <= tanH * z && Math.abs(y) <= tanV * z) {
                return true;
            }
        }
        // カメラがサブチャンクの中にいる
        return b.contains(c);
    }
}
