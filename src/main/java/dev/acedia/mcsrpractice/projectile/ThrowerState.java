package dev.acedia.mcsrpractice.projectile;

import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;

/**
 * 投げる・撃つ瞬間に計算が参照する値のスナップショット。
 *
 * 1.16.1 では投擲・発射はサーバー側で処理され、サーバー側プレイヤーの
 * 位置・目の高さ・yaw/pitch・velocity・接地判定が使われる。
 */
public final class ThrowerState {
    public enum Source {
        /** 統合サーバー上のプレイヤーから読んだ値(シングルプレイ。実際に使われる値) */
        SERVER,
        /** クライアント側プレイヤーから読んだ推定値(マルチなど) */
        CLIENT
    }

    public final double x;
    public final double y;
    public final double z;
    public final double eyeY;
    public final float yaw;
    public final float pitch;
    public final Vec3d velocity;
    public final boolean onGround;
    public final Source source;

    public ThrowerState(double x, double y, double z, double eyeY, float yaw, float pitch,
                        Vec3d velocity, boolean onGround, Source source) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.eyeY = eyeY;
        this.yaw = yaw;
        this.pitch = pitch;
        this.velocity = velocity;
        this.onGround = onGround;
        this.source = source;
    }

    public static ThrowerState of(Entity e, Source source) {
        return new ThrowerState(e.getX(), e.getY(), e.getZ(), e.getEyeY(), e.yaw, e.pitch,
                e.getVelocity(), e.isOnGround(), source);
    }

    public Vec3d feetPos() {
        return new Vec3d(x, y, z);
    }
}
