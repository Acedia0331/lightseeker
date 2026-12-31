package dev.acedia.mcsrpractice.projectile;

import dev.acedia.mcsrpractice.Lang;
import dev.acedia.mcsrpractice.KeyBinds;
import dev.acedia.mcsrpractice.config.PracticeConfig;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.BowItem;
import net.minecraft.item.CrossbowItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.integrated.IntegratedServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.LiteralText;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.function.LongPredicate;
import java.util.function.Predicate;

/**
 * クライアントtickごとに「今投げたら/撃ったらどうなるか」を計算する。描画スレッド(=クライアントtick)専用。
 */
public final class TrajectoryPredictor {
    public static final TrajectoryPredictor INSTANCE = new TrajectoryPredictor();

    private static final float[] SINGLE = {0.0F};
    private static final float[] MULTISHOT = {0.0F, -10.0F, 10.0F};

    // --- 撃つ前の予測(描画・HUDから読む) ---
    public boolean active;
    public ProjectileKind kind;
    public ThrowerState state;
    /** 予測軌道。マルチショットは3本(先頭が中央) */
    public List<TrajectoryPath> paths = Collections.emptyList();
    public TrajectoryPath noInertia;
    public List<Vec3d> spread = Collections.emptyList();
    /** 着弾範囲の円(当たる面ごと。ブロックの角などでは複数・途切れた弧になる) */
    public List<SpreadRegions.Region> regions = Collections.emptyList();
    public double spreadRms = Double.NaN;
    /** 乱数込みの着弾点の95%が入る半径(中心の着弾点から)。着弾範囲の赤い円 */
    public double spreadRadius = Double.NaN;

    // --- パールのテレポート先・パールハング ---
    public double teleportOverlap;
    /**
     * このパールをハングさせる(着地前に止める)には、描画距離をいくつ以下にすればよいか(目安)。
     * 計算できないときは -1
     */
    public int hangRenderDistance = -1;
    /** 飛行中のパール。地形の変化も反映するため毎tick計算する。 */
    private final java.util.Map<Integer, Double> flightOverlaps = new java.util.HashMap<>();
    public double desync = Double.NaN;
    public boolean coolingDown;
    /** HUDに出すアイテム(撃とうとしているもの) */
    public ItemStack icon = ItemStack.EMPTY;
    /**
     * 中央の軌道がエンティティに当たるとき、乱数のぶれを入れても同じエンティティに当たる割合(0〜1)。
     * 当たらないときは NaN。狭い隙間越しに狙うと、中央の線は当たっていても乱数で外れることがある
     */
    public double entityHitChance = Double.NaN;
    /** 弓の引き具合(0.1〜1.0)。弓以外は NaN */
    public float pull = Float.NaN;

    // --- 撃った後の確定弾道 ---
    public List<ProjectileTracker.Flight> confirmed = Collections.emptyList();

    /** ばらつき用の乱数。毎tick同じものを使うので点がちらつかない */
    private double[][] spreadNoise = new double[0][];

    private TrajectoryPredictor() {
    }

    public TrajectoryPath main() {
        return paths.isEmpty() ? null : paths.get(0);
    }

    public void tick(MinecraftClient mc) {
        predict(mc);
        updateThrown(mc);
    }

    /** 投げた後に飛距離を出しておく時間 */
    static final long THROWN_MS = 5000L;
    /** 飛距離を出している、投げた後の弾。null = 出さない(予測の飛距離を出す) */
    public ProjectileTracker.Flight thrown;
    public ItemStack thrownIcon = ItemStack.EMPTY;
    private ProjectileTracker.Flight lastThrown;
    /** 投げてからの時間(一時停止中は進めない)と、前に進めた時刻 */
    private long thrownAge, thrownTickMs;

    private void updateThrown(MinecraftClient mc) {
        long now = System.currentTimeMillis();
        ProjectileTracker.Flight f = ProjectileTracker.lastShot();
        if (f != lastThrown) {
            lastThrown = f;
            thrownAge = 0L;
            thrownIcon = icon;
        } else if (!mc.isPaused()) {
            thrownAge += now - thrownTickMs;
        }
        thrownTickMs = now;
        boolean flying = f != null && !f.done && !f.hanging && f.kind != ProjectileKind.FISHING_BOBBER;
        thrown = f != null && PracticeConfig.trajectory && PracticeConfig.isEnabled(f.kind)
                && showThrown(thrownAge, f.done, flying, active) ? f : null;
    }

    /**
     * 投げてから5秒間と、着弾するまで出す。次の弾を構えたときは、着弾するか5秒たったら予測に戻す
     *
     * @param done   着弾したか、消えた
     * @param flying 飛んでいる(ハングして止まったパールと、釣り竿のウキは入れない)
     * @param aiming 次に投げる分の予測がある
     */
    static boolean showThrown(long ageMs, boolean done, boolean flying, boolean aiming) {
        boolean recent = ageMs < THROWN_MS;
        return aiming ? recent && !done : recent || flying;
    }

    private void predict(MinecraftClient mc) {
        ProjectileTracker.onClientWorld(mc.world);
        handleKeys(mc);
        active = false;
        state = null;
        noInertia = null;
        regions = Collections.emptyList();
        flightOverlaps.clear();
        paths = Collections.emptyList();
        teleportOverlap = 0;
        hangRenderDistance = -1;

        ClientPlayerEntity player = mc.player;
        boolean trajectory = PracticeConfig.trajectory;
        if (player == null || mc.world == null) {
            confirmed = Collections.emptyList();
            return;
        }
        confirmed = ProjectileTracker.activeFlights();
        if (!confirmed.isEmpty()) {
            List<ProjectileTracker.Flight> shownFlights = new ArrayList<>(confirmed.size());
            for (ProjectileTracker.Flight f : confirmed) {
                if ((trajectory && PracticeConfig.isEnabled(f.kind))
                        || (PracticeConfig.enableHang && f.kind == ProjectileKind.ENDER_PEARL)) {
                    shownFlights.add(f);
                }
            }
            confirmed = shownFlights;
        }

        if (trajectory && PracticeConfig.showPearlTeleport) for (ProjectileTracker.Flight f : confirmed) {
            TrajectoryPath path = f.path;
            if (f.kind == ProjectileKind.ENDER_PEARL && path.landed())
                flightOverlaps.put(f.entityId, PearlTeleport.overlap(mc.world, path.endPos));
        }

        ServerPlayerEntity sp = serverPlayer(mc, player);
        LivingEntity source = sp != null ? sp : player;
        Aim aim = resolveAim(player, source);
        if (aim == null) {
            return;
        }
        boolean trajectoryAim = trajectory && PracticeConfig.isEnabled(aim.kind);
        boolean pearlAssist = aim.kind == ProjectileKind.ENDER_PEARL
                && PracticeConfig.enableHang;
        if (!trajectoryAim && !pearlAssist) {
            return;
        }
        // 予測の軌道線は投げられる間だけ。パールのクールダウン中(投げてから 20 tick)は出さない。
        // 「同じ種類の弾が飛んでいる間」で止めると、続けて投げる 2 投目の線が出ない
        if (trajectoryAim && aim.kind == ProjectileKind.ENDER_PEARL
                && player.getItemCooldownManager().isCoolingDown(Items.ENDER_PEARL)) {
            return;
        }

        kind = aim.kind;
        pull = aim.pull;
        icon = aim.stack.copy(); // 最後の1個を投げると、元のスタックは空になる
        state = sp != null ? ThrowerState.of(sp, ThrowerState.Source.SERVER) : ThrowerState.of(player, ThrowerState.Source.CLIENT);
        desync = sp != null ? player.getPos().distanceTo(state.feetPos()) : Double.NaN;
        coolingDown = kind == ProjectileKind.ENDER_PEARL && player.getItemCooldownManager().isCoolingDown(Items.ENDER_PEARL);

        int maxTicks = PracticeConfig.maxSimTicks;
        Vec3d spawn = kind == ProjectileKind.FISHING_BOBBER ? TrajectoryPhysics.bobberSpawn(state) : TrajectoryPhysics.spawnPos(state);
        Predicate<Entity> hittable = TrajectorySimulator.hittableBy(player);

        List<TrajectoryPath> list = new ArrayList<>(aim.angles.length);
        for (float angle : aim.angles) {
            list.add(TrajectorySimulator.simulate(kind, mc.world, spawn, velocity(aim, angle, null, true),
                    player, hittable, tickingPredicate(mc), maxTicks, true));
        }
        paths = Collections.unmodifiableList(list);
        TrajectoryPath center = list.get(0);

        boolean detail = trajectoryAim && PracticeConfig.trajPanel; // 慣性なしの軌道は右上の数値で使う
        noInertia = detail && !aim.crossbow && kind != ProjectileKind.FISHING_BOBBER
                ? TrajectorySimulator.simulate(kind, mc.world, spawn, velocity(aim, 0.0F, null, false),
                player, hittable, maxTicks, false)
                : null;

        // 乱数のぶれ(固定の32組)。着弾範囲の円と、エンティティに当たる割合に使う
        entityHitChance = Double.NaN;
        spread = Collections.emptyList();
        spreadRms = Double.NaN;
        spreadRadius = Double.NaN;
        regions = Collections.emptyList();
        boolean wantSpread = trajectoryAim && PracticeConfig.dispersion && center.landed();
        if (wantSpread || (trajectoryAim && center.hitEntity())) {
            double[][] noise = spreadNoise();
            List<Vec3d> pts = new ArrayList<>(noise.length);
            List<Double> dists = new ArrayList<>(noise.length);
            List<TrajectoryPath> samples = new ArrayList<>(noise.length);
            double sumSq = 0.0D;
            int sameEntity = 0;
            Vec3d c = center.landingPos();
            for (double[] g : noise) {
                TrajectoryPath p = TrajectorySimulator.simulate(kind, mc.world, spawn, velocity(aim, 0.0F, g, true),
                        player, hittable, maxTicks, false);
                samples.add(p);
                if (center.hitEntity() && p.hitEntity() && center.hitEntityBox.equals(p.hitEntityBox)) {
                    sameEntity++;
                }
                if (c != null && p.landed()) {
                    Vec3d lp = p.landingPos();
                    pts.add(lp);
                    double d = lp.distanceTo(c);
                    dists.add(d);
                    sumSq += d * d;
                }
            }
            if (center.hitEntity()) {
                entityHitChance = (double) sameEntity / noise.length;
            }
            if (wantSpread && !pts.isEmpty()) {
                spread = pts;
                spreadRms = Math.sqrt(sumSq / pts.size());
                Collections.sort(dists);
                // 95% が収まる半径(32組なら内側から31番目)
                int idx = Math.min(dists.size() - 1, (int) Math.ceil(dists.size() * 0.95D) - 1);
                spreadRadius = dists.get(Math.max(0, idx));
                regions = SpreadRegions.build(mc.world, player, samples, noise.length);
            }
        }

        teleportOverlap = 0;
        if (trajectoryAim && PracticeConfig.showPearlTeleport && kind == ProjectileKind.ENDER_PEARL && center.landed())
            teleportOverlap = PearlTeleport.overlap(mc.world, center.endPos);
        // パールハング: 何チャンク先まで飛ぶか -> 止めるのに必要な描画距離
        hangRenderDistance = -1;
        ProjectileTracker.TickingSnapshot snap = snapshotFor(mc);
        if (PracticeConfig.enableHang && kind == ProjectileKind.ENDER_PEARL
                && snap != null && center.landed()) {
            hangRenderDistance = PearlHang.renderDistance(center.points, snap.playerChunkX, snap.playerChunkZ, snap.always);
        }

        if (trajectoryAim) ProjectileTracker.publishShown(kind, paths);
        active = true;
    }

    public double teleportOverlapFor(ProjectileTracker.Flight f) {
        return flightOverlaps.getOrDefault(f.entityId, 0D);
    }

    /** 今いるディメンションの「エンティティが動くチャンク」一覧(シングルプレイのみ) */
    public static ProjectileTracker.TickingSnapshot snapshotFor(MinecraftClient mc) {
        ProjectileTracker.TickingSnapshot s = ProjectileTracker.ticking();
        if (s == null || mc.world == null || mc.getServer() == null || !s.dimension.equals(mc.world.getRegistryKey())) {
            return null;
        }
        return s;
    }

    private LongPredicate tickingPredicate(MinecraftClient mc) {
        if (!PracticeConfig.enableHang || kind != ProjectileKind.ENDER_PEARL) {
            return null;
        }
        ProjectileTracker.TickingSnapshot s = snapshotFor(mc);
        return s == null ? null : s::isTicking;
    }

    private Vec3d velocity(Aim aim, float angle, double[] noise, boolean inertia) {
        if (aim.kind == ProjectileKind.FISHING_BOBBER) {
            return TrajectoryPhysics.bobber(state, noise); // 投げた人の速度は足さない
        }
        if (aim.crossbow) {
            return TrajectoryPhysics.crossbow(state, angle, aim.speed, noise);
        }
        return TrajectoryPhysics.fromRotation(state, aim.kind.pitchOffset, aim.speed, noise, inertia);
    }

    private static final class Aim {
        final ProjectileKind kind;
        final float speed;
        final float[] angles;
        final boolean crossbow;
        final float pull;
        ItemStack stack = ItemStack.EMPTY;

        Aim(ProjectileKind kind, float speed, float[] angles, boolean crossbow, float pull) {
            this.kind = kind;
            this.speed = speed;
            this.angles = angles;
            this.crossbow = crossbow;
            this.pull = pull;
        }
    }

    /**
     * 何を撃とうとしているか。
     * 弓・トライデントは構えている間だけ(引き具合はサーバー側の使用時間で計算)。クロスボウは装填中も。
     * 投げ物と装填済みクロスボウは持っているだけで出す(メインハンド優先)。
     */
    private static Aim resolveAim(ClientPlayerEntity player, LivingEntity source) {
        if (player.isUsingItem()) {
            ItemStack s = player.getActiveItem();
            Aim a = aimForUsing(s, source, player);
            if (a != null) {
                a.stack = s;
            }
            return a;
        }
        Aim a = aimForHeld(player.getMainHandStack());
        if (a != null) {
            a.stack = player.getMainHandStack();
            return a;
        }
        a = aimForHeld(player.getOffHandStack());
        if (a != null) {
            a.stack = player.getOffHandStack();
        }
        return a;
    }

    /** 弓・トライデント: 構えている間だけ(引き具合はサーバー側の使用時間で計算) */
    private static Aim aimForUsing(ItemStack s, LivingEntity source, ClientPlayerEntity player) {
        int useTicks = source.isUsingItem() ? source.getItemUseTime() : player.getItemUseTime();
        if (s.getItem() == Items.BOW) {
            float pull = BowItem.getPullProgress(useTicks);
            if ((double) pull < 0.1D) {
                return null;
            }
            return new Aim(ProjectileKind.BOW_ARROW, pull * 3.0F, SINGLE, false, pull);
        }
        if (s.getItem() == Items.TRIDENT) {
            if (useTicks < 10 || EnchantmentHelper.getRiptide(s) > 0) {
                return null;
            }
            return new Aim(ProjectileKind.TRIDENT, ProjectileKind.TRIDENT.speed, SINGLE, false, Float.NaN);
        }
        if (s.getItem() == Items.CROSSBOW && !CrossbowItem.isCharged(s)) {
            // 装填中: 装填し終わったら撃てる軌道を先に出す。オフハンドに花火があると花火が入るので出さない
            if (player.getOffHandStack().getItem() == Items.FIREWORK_ROCKET) {
                return null;
            }
            boolean multi = EnchantmentHelper.getLevel(Enchantments.MULTISHOT, s) > 0;
            return new Aim(ProjectileKind.CROSSBOW_ARROW, ProjectileKind.CROSSBOW_ARROW.speed,
                    multi ? MULTISHOT : SINGLE, true, Float.NaN);
        }
        return null;
    }

    private static Aim aimForHeld(ItemStack s) {
        Item item = s.getItem();
        ProjectileKind k = null;
        if (item == Items.ENDER_PEARL) {
            k = ProjectileKind.ENDER_PEARL;
        } else if (item == Items.SNOWBALL) {
            k = ProjectileKind.SNOWBALL;
        } else if (item == Items.EGG) {
            k = ProjectileKind.EGG;
        } else if (item == Items.SPLASH_POTION) {
            k = ProjectileKind.SPLASH_POTION;
        } else if (item == Items.LINGERING_POTION) {
            k = ProjectileKind.LINGERING_POTION;
        } else if (item == Items.EXPERIENCE_BOTTLE) {
            k = ProjectileKind.EXPERIENCE_BOTTLE;
        }
        if (k != null) {
            return new Aim(k, k.speed, SINGLE, false, Float.NaN);
        }
        // 釣り竿(ウキを出していないとき。出しているときに使うと巻き取る)
        if (item == Items.FISHING_ROD && MinecraftClient.getInstance().player != null
                && MinecraftClient.getInstance().player.fishHook == null) {
            return new Aim(ProjectileKind.FISHING_BOBBER, 0.0F, SINGLE, false, Float.NaN);
        }
        if (item == Items.CROSSBOW && CrossbowItem.isCharged(s)
                && !CrossbowItem.hasProjectile(s, Items.FIREWORK_ROCKET)) {
            boolean multi = EnchantmentHelper.getLevel(Enchantments.MULTISHOT, s) > 0;
            return new Aim(ProjectileKind.CROSSBOW_ARROW, ProjectileKind.CROSSBOW_ARROW.speed,
                    multi ? MULTISHOT : SINGLE, true, Float.NaN);
        }
        return null;
    }

    /** シングルプレイなら統合サーバー上の自分。実際の発射はこの値で計算されるため */
    private static ServerPlayerEntity serverPlayer(MinecraftClient mc, ClientPlayerEntity player) {
        IntegratedServer server = mc.getServer();
        if (server != null && server.getPlayerManager() != null) {
            return server.getPlayerManager().getPlayer(player.getUuid());
        }
        return null;
    }

    private double[][] spreadNoise() {
        int n = PracticeConfig.dispersionSamples;
        if (spreadNoise.length != n) {
            Random r = new Random(0x5EED5EEDL);
            spreadNoise = new double[n][];
            for (int i = 0; i < n; i++) {
                spreadNoise[i] = new double[]{r.nextGaussian(), r.nextGaussian(), r.nextGaussian()};
            }
        }
        return spreadNoise;
    }

    private void handleKeys(MinecraftClient mc) {
        while (KeyBinds.OPEN_SETTINGS.wasPressed()) {
            if (mc.currentScreen == null) {
                mc.openScreen(new dev.acedia.mcsrpractice.gui.ui.PracticeUi(null));
            }
        }
        while (KeyBinds.TRAJECTORY_MODE.wasPressed()) {
            PracticeConfig.trajectory = !PracticeConfig.trajectory;
            PracticeConfig.save();
            say(mc, Lang.t("§b軌道予測: §f%s", PracticeConfig.trajectory ? "ON" : "OFF"));
        }
    }

    private static void say(MinecraftClient mc, String msg) {
        if (mc.player != null) {
            mc.player.sendMessage(new LiteralText(msg), true);
        }
    }
}
