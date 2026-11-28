package dev.acedia.mcsrpractice.analysis;

import dev.acedia.mcsrpractice.Lang;
import dev.acedia.mcsrpractice.record.RunRecorder;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

import java.util.Optional;

/**
 * 攻撃の判定解析(④)。
 *
 * <pre>
 * 1.16.1 のソースより:
 * - 攻撃の強さ: PlayerEntity.attack で getAttackCooldownProgress(0.5) = p を取り、
 *   ダメージ × (0.2 + p² × 0.8)。エンチャントのダメージは × p
 * - クリティカル: p > 0.9 かつ 落下中(fallDistance > 0)・地面にいない・はしご等でない・水中でない・
 *   盲目でない・乗り物に乗っていない・走っていない
 * - ダッシュ攻撃(ノックバック +1): p > 0.9 かつ 走っている。当たるとダッシュが止まる
 * - 薙ぎ払い: p > 0.9 かつ クリティカルでもダッシュ攻撃でもない・地面にいる・
 *   このティックの移動量(horizontalSpeed - prevHorizontalSpeed)が移動速度未満・剣を持っている
 * - クリティカル・ダッシュ攻撃・薙ぎ払いは同時に起きない
 * - 届く距離: 目の位置から相手の当たり判定まで 3.0(サバイバル)。GameRenderer.updateTargetedEntity は
 *   4.5 まで探して、3.0 を超えた相手は狙っていないことにする
 * </pre>
 * 表示用に、最後の1回の攻撃(または空振り)を覚えておく。
 */
public final class AttackTracker {
    public static final AttackTracker INSTANCE = new AttackTracker();
    public static final double REACH = 3.0D;

    /** 最後の攻撃・空振り */
    public static final class Swing {
        public final long ms = System.currentTimeMillis();
        /** 当たったか(false = 空振り) */
        public boolean hit;
        /** 攻撃のチャージ 0〜1 */
        public float charge;
        /** ダメージの倍率 0.2 + p² × 0.8 */
        public float damageScale;
        public boolean crit;
        /** ダッシュ攻撃(ノックバック +1) */
        public boolean sprintHit;
        /** 剣の薙ぎ払い */
        public boolean sweep;
        /** クリティカルにならなかった理由(p > 0.9 のときだけ) */
        public String critReason = "";
        /** 相手の当たり判定までの距離。視線の先に誰もいなければ NaN */
        public double distance = Double.NaN;
        public String targetName = "";
    }

    public Swing last;

    private AttackTracker() {
    }

    /** ClientPlayerInteractionManager.attackEntity の最初(当たった) */
    public void onAttack(ClientPlayerEntity p, Entity target) {
        Swing s = base(p);
        s.crit &= target instanceof LivingEntity;
        s.sweep = s.charge > 0.9F && !s.crit && !s.sprintHit && p.isOnGround()
                && p.horizontalSpeed - p.prevHorizontalSpeed < p.getMovementSpeed()
                && p.getMainHandStack().getItem() instanceof net.minecraft.item.SwordItem;
        s.hit = true;
        s.targetName = target.getName().getString();
        s.distance = rayDistance(p, target);
        last = s;
        RunRecorder.INSTANCE.clientEvent("attack", s.targetName,
                String.format(java.util.Locale.ROOT, "%.3f", s.charge),
                Double.isNaN(s.distance) ? "" : String.format(java.util.Locale.ROOT, "%.3f", s.distance));
    }

    /** MinecraftClient.doAttack の最初。照準の先がエンティティでないとき = 空振り */
    public void onClick(MinecraftClient mc) {
        ClientPlayerEntity p = mc.player;
        if (p == null || mc.crosshairTarget == null || mc.crosshairTarget.getType() == HitResult.Type.ENTITY) {
            return;
        }
        if (mc.crosshairTarget.getType() == HitResult.Type.BLOCK) {
            return; // ブロックを掘っている
        }
        Swing s = base(p);
        s.hit = false;
        // 視線の先(6ブロックまで)で一番近い相手
        Vec3d eye = p.getCameraPosVec(1.0F);
        Vec3d end = eye.add(p.getRotationVec(1.0F).multiply(6.0D));
        double best = Double.NaN;
        String name = "";
        boolean livingTarget = false;
        for (Entity e : mc.world.getEntities(p, p.getBoundingBox().stretch(p.getRotationVec(1.0F).multiply(6.0D)).expand(1.0D),
                x -> !x.isSpectator() && x.collides())) {
            Box b = e.getBoundingBox().expand(e.getTargetingMargin());
            Optional<Vec3d> hit = b.rayTrace(eye, end);
            if (hit.isPresent()) {
                double d = eye.distanceTo(hit.get());
                if (Double.isNaN(best) || d < best) {
                    best = d;
                    name = e.getName().getString();
                    livingTarget = e instanceof LivingEntity;
                }
            }
        }
        if (Double.isNaN(best)) {
            return; // 誰もいない方向の空振りは記録しない
        }
        s.crit &= livingTarget;
        s.distance = best;
        s.targetName = name;
        last = s;
        RunRecorder.INSTANCE.clientEvent("attack_miss", name, String.format(java.util.Locale.ROOT, "%.3f", s.charge),
                String.format(java.util.Locale.ROOT, "%.3f", best));
    }

    private static Swing base(ClientPlayerEntity p) {
        Swing s = new Swing();
        s.charge = p.getAttackCooldownProgress(0.5F);
        s.damageScale = 0.2F + s.charge * s.charge * 0.8F;
        StringBuilder why = new StringBuilder();
        if (p.fallDistance <= 0.0F) {
            why.append(Lang.t("落下中でない")).append(" ");
        }
        if (p.isOnGround()) {
            why.append(Lang.t("地面")).append(" ");
        }
        if (p.isClimbing()) {
            why.append(Lang.t("はしご")).append(" ");
        }
        if (p.isTouchingWater()) {
            why.append(Lang.t("水中")).append(" ");
        }
        if (p.hasStatusEffect(StatusEffects.BLINDNESS)) {
            why.append(Lang.t("盲目")).append(" ");
        }
        if (p.hasVehicle()) {
            why.append(Lang.t("騎乗")).append(" ");
        }
        if (p.isSprinting()) {
            why.append(Lang.t("ダッシュ中")).append(" ");
        }
        s.crit = s.charge > 0.9F && why.length() == 0;
        s.sprintHit = s.charge > 0.9F && p.isSprinting();
        s.critReason = why.toString().trim();
        return s;
    }

    /** 目から、視線の方向に相手の当たり判定まで。視線が外れていれば一番近い点まで */
    private static double rayDistance(ClientPlayerEntity p, Entity target) {
        Vec3d eye = p.getCameraPosVec(1.0F);
        Vec3d end = eye.add(p.getRotationVec(1.0F).multiply(6.0D));
        Box b = target.getBoundingBox().expand(target.getTargetingMargin());
        Optional<Vec3d> hit = b.rayTrace(eye, end);
        if (hit.isPresent()) {
            return eye.distanceTo(hit.get());
        }
        double x = Math.max(b.minX, Math.min(eye.x, b.maxX));
        double y = Math.max(b.minY, Math.min(eye.y, b.maxY));
        double z = Math.max(b.minZ, Math.min(eye.z, b.maxZ));
        return eye.distanceTo(new Vec3d(x, y, z));
    }

    /** 表示する価値があるか(2秒以内) */
    public Swing recent() {
        Swing s = last;
        return s != null && System.currentTimeMillis() - s.ms < 2000L ? s : null;
    }

}
