package dev.acedia.mcsrpractice.state;

import dev.acedia.mcsrpractice.mixin.EntityAccessor;
import dev.acedia.mcsrpractice.mixin.HungerManagerAccessor;
import dev.acedia.mcsrpractice.mixin.LivingEntityAccessor;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.boss.dragon.EnderDragonEntity;
import net.minecraft.entity.boss.dragon.EnderDragonPart;
import net.minecraft.entity.player.HungerManager;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.world.World;

/**
 * 内部値(⑥)。シングルプレイではサーバー側の本当の値を読む。
 *
 * <pre>
 * 無敵時間 (LivingEntity.damage, 1.16.1):
 * - 普通に当たると timeUntilRegen = 20、lastDamageTaken = ダメージ量、ノックバックあり
 * - timeUntilRegen > 10 の間(当たってから最初の10tick)に当たると:
 *     ダメージ ≦ lastDamageTaken → 無効
 *     ダメージ > lastDamageTaken → 差分だけ入る。ノックバックなし・無敵時間は延びない
 * - 10 以下になれば普通に当たる(ノックバックもある)
 * ドラゴンも部位ごとの処理(頭以外は ダメージ/4 + min(ダメージ, 1))のあと同じ処理を通る。
 * </pre>
 */
public final class Internals {
    public static final Internals INSTANCE = new Internals();

    // プレイヤー
    public boolean hasPlayer;
    public boolean fromServer;
    public int food;
    public float saturation;
    public float exhaustion = Float.NaN;
    public int fireTicks;
    public int invul;
    public int air;
    public int maxAir;

    // モブ
    public boolean hasMob;
    public String mobName = "";
    public int mobInvul;
    public float mobLastDamage;
    public float mobHealth;
    public float mobMaxHealth;
    public String dragonPhase;

    /** 周り(32ブロック)の生き物の無敵時間 (クライアントのエンティティid → 無敵時間)。0 のものは入れない */
    public java.util.Map<Integer, Integer> nearbyInvul = java.util.Collections.emptyMap();
    /** ドラゴン(エンド、150ブロック以内)の無敵時間。いなければ -1 */
    public int dragonInvul = -1;
    public String dragonName = "";

    private Internals() {
    }

    public void tick(MinecraftClient mc) {
        ClientPlayerEntity p = mc.player;
        hasPlayer = p != null;
        hasMob = false;
        if (p == null) {
            return;
        }
        PlayerEntity src = ServerView.player(mc);
        fromServer = src != null;
        if (src == null) {
            src = p;
        }
        try {
            HungerManager hm = src.getHungerManager();
            food = hm.getFoodLevel();
            saturation = hm.getSaturationLevel();
            exhaustion = fromServer ? ((HungerManagerAccessor) hm).mcsrpractice$getExhaustion() : Float.NaN;
            fireTicks = Math.max(0, src.getFireTicks());
            invul = ((EntityAccessor) src).mcsrpractice$getTimeUntilRegen();
            air = src.getAir();
            maxAir = src.getMaxAir();
        } catch (RuntimeException ignored) {
            // サーバースレッドと競合したとき。次のtickで読み直す
        }

        scanNearby(mc, p);

        LivingEntity target = mobTarget(mc);
        if (target == null) {
            return;
        }
        Entity se = ServerView.entity(mc, target);
        if (!(se instanceof LivingEntity)) {
            return; // マルチでは無敵時間が送られてこないので出さない
        }
        LivingEntity le = (LivingEntity) se;
        hasMob = true;
        mobName = target.getName().getString();
        mobInvul = ((EntityAccessor) le).mcsrpractice$getTimeUntilRegen();
        mobLastDamage = ((LivingEntityAccessor) le).mcsrpractice$getLastDamageTaken();
        mobHealth = le.getHealth();
        mobMaxHealth = le.getMaxHealth();
        dragonPhase = null;
        if (le instanceof EnderDragonEntity) {
            try {
                dragonPhase = String.valueOf(((EnderDragonEntity) le).getPhaseManager().getCurrent().getType());
            } catch (RuntimeException ignored) {
                dragonPhase = null;
            }
        }
    }

    private void scanNearby(MinecraftClient mc, ClientPlayerEntity p) {
        dragonInvul = -1;
        if (ServerView.world(mc) == null) {
            nearbyInvul = java.util.Collections.emptyMap();
            return;
        }
        java.util.Map<Integer, Integer> map = new java.util.HashMap<>();
        for (Entity e : mc.world.getEntities()) {
            if (!(e instanceof LivingEntity) || e == p) {
                continue;
            }
            boolean dragon = e instanceof EnderDragonEntity;
            double r = dragon ? 150.0D : 32.0D;
            if (e.squaredDistanceTo(p) > r * r) {
                continue;
            }
            Entity se = ServerView.entity(mc, e);
            if (se == null) {
                continue;
            }
            int t = ((EntityAccessor) se).mcsrpractice$getTimeUntilRegen();
            if (dragon) {
                dragonInvul = t;
                dragonName = e.getDisplayName().getString();
            } else if (t > 0) {
                map.put(e.getEntityId(), t);
            }
        }
        nearbyInvul = map;
    }

    private LivingEntity remembered;
    private long rememberedMs;

    /** エンドではドラゴン(150ブロック以内)、それ以外は照準の先の生き物(外してから3秒は覚えておく) */
    private LivingEntity mobTarget(MinecraftClient mc) {
        Entity t = mc.targetedEntity;
        if (t instanceof EnderDragonPart) {
            return ((EnderDragonPart) t).owner;
        }
        if (mc.world.getRegistryKey() == World.END) {
            for (Entity e : mc.world.getEntities()) {
                if (e instanceof EnderDragonEntity && e.squaredDistanceTo(mc.player) < 150.0D * 150.0D) {
                    return (LivingEntity) e;
                }
            }
        }
        if (t instanceof LivingEntity) {
            remembered = (LivingEntity) t;
            rememberedMs = System.currentTimeMillis();
            return remembered;
        }
        if (remembered != null && !remembered.removed && remembered.world == mc.world
                && System.currentTimeMillis() - rememberedMs < 3000L) {
            return remembered;
        }
        remembered = null;
        return null;
    }
}
