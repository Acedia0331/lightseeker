package dev.acedia.mcsrpractice.projectile;

import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/**
 * 発射時の初期条件。デコンパイル済みソースの計算を、同じ float/double の型で再現している。
 */
public final class TrajectoryPhysics {
    /** ProjectileEntity.setVelocity のガウス乱数の係数 */
    public static final double NOISE_SCALE = 0.007499999832361937D;
    /** ThrownEntity / PersistentProjectileEntity のコンストラクタ: owner.getEyeY() - 0.10000000149011612D */
    public static final double SPAWN_BELOW_EYE = 0.10000000149011612D;

    private static final float DEG_TO_RAD = 0.017453292F;

    private TrajectoryPhysics() {
    }

    public static Vec3d spawnPos(ThrowerState s) {
        return new Vec3d(s.x, s.eyeY - SPAWN_BELOW_EYE, s.z);
    }

    /**
     * ProjectileEntity.setProperties(user, pitch, yaw, roll, speed, 1.0F) の再現。
     * 雪玉・卵・パール・ポーション・経験値瓶・弓・トライデント。
     *
     * @param gaussian       3成分の標準正規乱数。null なら乱数なし
     * @param includeInertia false にすると投げた人の速度を足さない(慣性の影響を比較する用)
     */
    public static Vec3d fromRotation(ThrowerState s, float roll, float speed, double[] gaussian, boolean includeInertia) {
        float pitch = s.pitch;
        float yaw = s.yaw;
        float f = -MathHelper.sin(yaw * DEG_TO_RAD) * MathHelper.cos(pitch * DEG_TO_RAD);
        float g = -MathHelper.sin((pitch + roll) * DEG_TO_RAD);
        float h = MathHelper.cos(yaw * DEG_TO_RAD) * MathHelper.cos(pitch * DEG_TO_RAD);
        Vec3d v = shoot(f, g, h, speed, gaussian);
        if (includeInertia) {
            Vec3d u = s.velocity;
            v = v.add(u.x, s.onGround ? 0.0D : u.y, u.z);
        }
        return v;
    }

    /**
     * CrossbowItem.shoot の再現(プレイヤーが撃つ場合)。
     * 視線ベクトルを「上方向ベクトル」の軸まわりに angleDeg 回して撃つ。投げた人の速度は足されない。
     * マルチショットは 0°, -10°, +10° の3本。
     */
    public static Vec3d crossbow(ThrowerState s, float angleDeg, float speed, double[] gaussian) {
        Vec3d view = rotationVector(s.pitch, s.yaw);
        Vec3d up = rotationVector(s.pitch - 90.0F, s.yaw);
        Vec3d dir = rotate(view, up, angleDeg);
        return shoot((float) dir.x, (float) dir.y, (float) dir.z, speed, gaussian);
    }

    /** FishingBobberEntity の乱数の係数(各成分の倍率に nextGaussian × 0.0045 を足す) */
    public static final double BOBBER_NOISE = 0.0045D;

    /** 釣り竿のウキが出る位置(FishingBobberEntity のコンストラクタ: 目の高さ、向きの逆へ 0.3 ずらす) */
    public static Vec3d bobberSpawn(ThrowerState s) {
        float h = MathHelper.cos(-s.yaw * DEG_TO_RAD - (float) Math.PI);
        float i = MathHelper.sin(-s.yaw * DEG_TO_RAD - (float) Math.PI);
        return new Vec3d(s.x - (double) i * 0.3D, s.eyeY, s.z - (double) h * 0.3D);
    }

    /**
     * 釣り竿のウキの初速(FishingBobberEntity のコンストラクタの再現)。投げた人の速度は足さない。
     * 向き(縦は -5〜5 で頭打ち)を、長さ m に対して 0.6/m + 0.5(+ 乱数 × 0.0045)倍する
     */
    public static Vec3d bobber(ThrowerState s, double[] gaussian) {
        float h = MathHelper.cos(-s.yaw * DEG_TO_RAD - (float) Math.PI);
        float i = MathHelper.sin(-s.yaw * DEG_TO_RAD - (float) Math.PI);
        float j = -MathHelper.cos(-s.pitch * DEG_TO_RAD);
        float k = MathHelper.sin(-s.pitch * DEG_TO_RAD);
        Vec3d v = new Vec3d(-i, MathHelper.clamp(-(k / j), -5.0F, 5.0F), -h);
        double m = v.length();
        double base = 0.6D / m + 0.5D;
        double gx = gaussian == null ? 0 : gaussian[0] * BOBBER_NOISE;
        double gy = gaussian == null ? 0 : gaussian[1] * BOBBER_NOISE;
        double gz = gaussian == null ? 0 : gaussian[2] * BOBBER_NOISE;
        return v.multiply(base + gx, base + gy, base + gz);
    }

    /** ProjectileEntity.setVelocity(x, y, z, speed, divergence=1.0F) */
    private static Vec3d shoot(double x, double y, double z, float speed, double[] gaussian) {
        Vec3d v = new Vec3d(x, y, z).normalize();
        if (gaussian != null) {
            double d = NOISE_SCALE * ProjectileKind.DIVERGENCE;
            v = v.add(gaussian[0] * d, gaussian[1] * d, gaussian[2] * d);
        }
        return v.multiply(speed);
    }

    /** Entity.getRotationVector(pitch, yaw) */
    static Vec3d rotationVector(float pitch, float yaw) {
        float f = pitch * DEG_TO_RAD;
        float g = -yaw * DEG_TO_RAD;
        float h = MathHelper.cos(g);
        float i = MathHelper.sin(g);
        float j = MathHelper.cos(f);
        float k = MathHelper.sin(f);
        return new Vec3d(i * j, -k, h * j);
    }

    /** v を単位ベクトル axis のまわりに deg 度回す(右手系。Quaternion(axis, deg, true) と同じ向き) */
    static Vec3d rotate(Vec3d v, Vec3d axis, float deg) {
        if (deg == 0.0F) {
            return v;
        }
        double a = Math.toRadians(deg);
        double c = Math.cos(a);
        double s = Math.sin(a);
        double dot = axis.x * v.x + axis.y * v.y + axis.z * v.z;
        double cx = axis.y * v.z - axis.z * v.y;
        double cy = axis.z * v.x - axis.x * v.z;
        double cz = axis.x * v.y - axis.y * v.x;
        return new Vec3d(
                v.x * c + cx * s + axis.x * dot * (1 - c),
                v.y * c + cy * s + axis.y * dot * (1 - c),
                v.z * c + cz * s + axis.z * dot * (1 - c));
    }
}
