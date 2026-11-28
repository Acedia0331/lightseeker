package dev.acedia.mcsrpractice.projectile;

import net.minecraft.util.math.Vec3d;

import java.util.Collections;
import java.util.List;

/**
 * 1発分の答え合わせ。サーバースレッドで作られ、volatile 経由で描画スレッドに渡される不変オブジェクト。
 */
public final class ShotResult {
    public final long createdMs;
    public final ProjectileKind kind;
    public final ThrowerState thrower;

    /** 実際に衝突したtickの移動前の位置(パールのテレポート先) */
    public final Vec3d actualEnd;
    public final Vec3d actualHit;
    /** 実際にエンティティに当たったなら、その種類の翻訳キー。ブロックなら null */
    public final String actualHitEntityKey;
    public final int actualTicks;
    /** 実際の各tickの位置 */
    public final List<Vec3d> actualPoints;

    /** 発射時のサーバー状態から乱数なしで計算した理論上の中心軌道 */
    public final TrajectoryPath ideal;
    /**
     * 実際に乗った乱数込みの初速から計算した軌道。
     * 物理モデルが正しければ実際と完全に一致する(= モデル誤差 0)。
     */
    public final TrajectoryPath model;
    /** 撃った瞬間に画面に出していた予測。取れなかったら null */
    public final TrajectoryPath shown;

    public ShotResult(long createdMs, ProjectileKind kind, ThrowerState thrower, Vec3d actualEnd, Vec3d actualHit,
                      String actualHitEntityKey, int actualTicks, List<Vec3d> actualPoints,
                      TrajectoryPath ideal, TrajectoryPath model, TrajectoryPath shown) {
        this.createdMs = createdMs;
        this.kind = kind;
        this.thrower = thrower;
        this.actualEnd = actualEnd;
        this.actualHit = actualHit;
        this.actualHitEntityKey = actualHitEntityKey;
        this.actualTicks = actualTicks;
        this.actualPoints = Collections.unmodifiableList(actualPoints);
        this.ideal = ideal;
        this.model = model;
        this.shown = shown;
    }

    public double errorVsIdeal() {
        return ideal != null && ideal.landed() ? actualEnd.distanceTo(ideal.endPos) : Double.NaN;
    }

    public double errorVsModel() {
        return model.landed() ? actualEnd.distanceTo(model.endPos) : Double.NaN;
    }

    public double errorVsShown() {
        return shown != null && shown.landed() ? actualEnd.distanceTo(shown.endPos) : Double.NaN;
    }
}
