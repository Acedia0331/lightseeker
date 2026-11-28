package dev.acedia.mcsrpractice.analysis;

import dev.acedia.mcsrpractice.mixin.BrainAccessor;
import dev.acedia.mcsrpractice.mixin.MemoryAccessor;
import dev.acedia.mcsrpractice.record.RunRecorder;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.brain.Brain;
import net.minecraft.entity.ai.brain.Memory;
import net.minecraft.entity.ai.brain.MemoryModuleType;
import net.minecraft.entity.mob.PiglinEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;

import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * ピグリンの状態と交易(⑤)。サーバースレッドで読んで、クライアントには写しを渡す。
 *
 * <pre>
 * PiglinBrain (1.16.1):
 * - 金を拾うと ADMIRING_ITEM を 120tick(6秒)覚える。この記憶が切れた瞬間に交易(doBarter)して物を落とす
 * - 敵対: ANGRY_AT(相手の UUID)。原因は
 *     チェスト・樽などを開けた / 金ブロックなどを壊した → onGuardedBlockBroken(プレイヤー, 開けたか)
 *     攻撃された → onAttacked(仲間にも伝わる)
 *   いずれも最後は becomeAngryWith で ANGRY_AT を付ける
 * - 金の防具を着けていないプレイヤーは、ANGRY_AT なしで攻撃対象(ATTACK_TARGET)になる
 * </pre>
 */
public final class PiglinMonitor {
    public static final PiglinMonitor INSTANCE = new PiglinMonitor();
    public static final int ADMIRE_TICKS = 120;

    public enum Cause {
        CHEST("チェスト等を開けた"),
        GOLD_BLOCK("金のブロックを壊した"),
        ATTACKED("攻撃した"),
        NO_GOLD("金の防具なし"),
        OTHER("その他");

        public final String label;

        Cause(String label) {
            this.label = label;
        }
    }

    public static final class Info {
        /** 金を眺めている残り tick。眺めていなければ -1 */
        public int admireLeft = -1;
        /** プレイヤーに敵対しているか */
        public boolean angry;
        /** 金を渡しても気がそれない(プレイヤーに殴られて ADMIRING_DISABLED を覚えている。バニラは 400 tick) */
        public boolean goldBlocked;
        public Cause cause;
    }

    /** クライアントのエンティティ id → 状態 */
    public volatile Map<Integer, Info> snapshot = Collections.emptyMap();
    public volatile ServerWorld snapshotWorld;
    /** 今眺めている数 */
    public volatile int admiringNow;
    /** 直近60秒の交易回数 */
    public volatile int bartersLastMinute;
    /** このワールド(セーブデータ)での交易回数の合計(ディメンションを移っても数え直さない) */
    public volatile int bartersTotal;
    /** 眺めている中で、交易品を落とすまでの残りが一番短いもの(tick。-1 = 誰も眺めていない) */
    public volatile int soonestAdmireLeft = -1;

    // サーバースレッドだけで触る
    private Cause pendingCause;
    /** 怒った理由。エンティティ id ではなく UUID で覚える(読み込み直し・クイックロードで id が変わっても残る) */
    private final Map<UUID, Cause> causes = new HashMap<>();
    private final Deque<Long> barterTimes = new ArrayDeque<>();
    private int cooldown;
    private ServerWorld lastWorld;
    private Object lastServer;

    private PiglinMonitor() {
    }

    // ---- PiglinBrainMixin から(サーバースレッド)

    public void onGuardedBlock(boolean opened) {
        pendingCause = opened ? Cause.CHEST : Cause.GOLD_BLOCK;
    }

    public void onAttacked() {
        pendingCause = Cause.ATTACKED;
    }

    public void clearPending() {
        pendingCause = null;
    }

    public void onBecomeAngry(PiglinEntity piglin) {
        if (causes.size() > 512) {
            causes.clear(); // 長く遊んでも増え続けないように
        }
        causes.put(piglin.getUuid(), pendingCause != null ? pendingCause : Cause.OTHER);
    }

    /** クイックセーブ用(サーバースレッド) */
    public Map<UUID, Cause> copyCauses() {
        return new HashMap<>(causes);
    }

    /** クイックロードで作り直したピグリンに、セーブした時の理由を付け直す(restored: セーブした時の UUID → 作り直したエンティティ) */
    public void restoreCauses(Map<UUID, Cause> saved, Map<UUID, ? extends net.minecraft.entity.Entity> restored) {
        if (saved == null) {
            return;
        }
        for (Map.Entry<UUID, ? extends net.minecraft.entity.Entity> en : restored.entrySet()) {
            Cause c = saved.get(en.getKey());
            if (c != null) {
                causes.put(en.getValue().getUuid(), c);
            }
        }
    }

    public void onBarter(PiglinEntity piglin, List<ItemStack> items) {
        long t = piglin.world.getTime();
        barterTimes.addLast(t);
        bartersTotal++;
        StringBuilder sb = new StringBuilder();
        for (ItemStack s : items) {
            if (sb.length() > 0) {
                sb.append('+');
            }
            sb.append(s.getCount()).append('x').append(net.minecraft.util.registry.Registry.ITEM.getId(s.getItem()).getPath());
        }
        RunRecorder.INSTANCE.serverEvent("barter", sb.toString(), piglin.getUuidAsString(), ""); // 交易したピグリン(2回以上交易したピグリンの数)
    }

    /** ServerWorldMixin から毎tick(サーバースレッド) */
    public void onServerTick(ServerWorld world, ServerPlayerEntity player) {
        if (player == null || player.world != world) {
            return;
        }
        if (world.getServer() != lastServer) {
            lastServer = world.getServer();
            bartersTotal = 0;
            causes.clear(); // 理由はディメンションを移っても残し、別のワールドに入ったら消す
        }
        if (world != lastWorld) {
            lastWorld = world;
            barterTimes.clear();
        }
        long now = world.getTime();
        while (!barterTimes.isEmpty() && now - barterTimes.peekFirst() > 1200L) {
            barterTimes.removeFirst();
        }
        bartersLastMinute = barterTimes.size();
        if (--cooldown > 0) {
            return;
        }
        cooldown = 2;
        Map<Integer, Info> map = new HashMap<>();
        int admiring = 0;
        int soonest = -1;
        UUID me = player.getUuid();
        for (PiglinEntity p : world.getEntities(EntityType.PIGLIN, player.getBoundingBox().expand(32.0D), e -> e.isAlive())) {
            Info in = new Info();
            Brain<?> brain = p.getBrain();
            try {
                Optional<? extends Memory<?>> admire = ((BrainAccessor) brain).mcsrpractice$getMemories()
                        .get(MemoryModuleType.ADMIRING_ITEM);
                if (admire != null && admire.isPresent()) {
                    long left = ((MemoryAccessor) admire.get()).mcsrpractice$getExpiry();
                    in.admireLeft = left > Integer.MAX_VALUE ? ADMIRE_TICKS : (int) left;
                    admiring++;
                    soonest = soonest < 0 ? in.admireLeft : Math.min(soonest, in.admireLeft);
                }
                Optional<UUID> angryAt = brain.getOptionalMemory(MemoryModuleType.ANGRY_AT);
                Optional<LivingEntity> target = brain.getOptionalMemory(MemoryModuleType.ATTACK_TARGET);
                in.goldBlocked = brain.hasMemoryModule(MemoryModuleType.ADMIRING_DISABLED);
                if (angryAt.isPresent() && angryAt.get().equals(me)) {
                    in.angry = true;
                    in.cause = causes.getOrDefault(p.getUuid(), Cause.OTHER);
                } else if (target.isPresent() && target.get() == player) {
                    in.angry = true;
                    in.cause = Cause.NO_GOLD;
                } else {
                    causes.remove(p.getUuid());
                }
            } catch (RuntimeException ignored) {
                // 記憶の中身が想定と違う場合は、その個体を飛ばす
            }
            if (in.admireLeft >= 0 || in.angry) {
                map.put(p.getEntityId(), in);
            }
        }
        snapshot = map;
        snapshotWorld = world;
        admiringNow = admiring;
        soonestAdmireLeft = soonest;
    }
}
