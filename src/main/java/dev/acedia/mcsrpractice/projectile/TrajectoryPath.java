package dev.acedia.mcsrpractice.projectile;

import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

import java.util.BitSet;
import java.util.Collections;
import java.util.List;

/**
 * 1回分のシミュレーション結果。不変オブジェクトなのでスレッド間で渡してよい。
 */
public final class TrajectoryPath {
    public enum End {
        PORTAL(null),
        BLOCK("着弾"),
        ENTITY("エンティティに命中"),
        VOID("奈落"),
        UNLOADED("未ロード"),
        TIMEOUT("時間切れ"),
        /** 釣り竿のウキが持ち主から 32 ブロックより離れて消える */
        TOO_FAR("糸が届かない");

        public final String label;

        End(String label) {
            this.label = label;
        }
    }

    public final ProjectileKind kind;
    /** 各tick開始時の位置。最後の要素は衝突点。記録しない場合は空。 */
    public final List<Vec3d> points;
    /** points[i] -> points[i+1] の区間が水中の減速を受けたか */
    public final BitSet waterSegments;
    public final End end;
    /** ブロック/エンティティの当たり判定に当たった点 */
    public final Vec3d hitPos;
    /**
     * 衝突したtickの「移動前」の位置。衝突判定は移動の前に行われるため、
     * パールのテレポート先・ポーションの割れる位置はここになる。
     * 予測と実際の比較(モデル誤差)はすべての種類でこの点を使う。
     */
    public final Vec3d endPos;
    public final Direction hitSide;
    public final Box hitEntityBox;
    public final String hitEntityKey;
    public final int ticks;
    /**
     * パールハング: エンティティが動かないチャンクに入って止まるtick(なければ -1)。
     * 止まった後も、あとで動くチャンクになれば同じ軌道の続きを飛ぶので、軌道自体は最後まで計算してある
     */
    public final int hangTick;
    /** 止まる位置 */
    public final Vec3d hangPos;
    /** points のうち止まる位置の番号(なければ -1) */
    public final int hangIndex;

    public TrajectoryPath(ProjectileKind kind, List<Vec3d> points, BitSet waterSegments, End end, Vec3d hitPos,
                          Vec3d endPos, Direction hitSide, Box hitEntityBox, String hitEntityKey, int ticks) {
        this(kind, points, waterSegments, end, hitPos, endPos, hitSide, hitEntityBox, hitEntityKey, ticks, -1, null, -1);
    }

    public TrajectoryPath(ProjectileKind kind, List<Vec3d> points, BitSet waterSegments, End end, Vec3d hitPos,
                          Vec3d endPos, Direction hitSide, Box hitEntityBox, String hitEntityKey, int ticks,
                          int hangTick, Vec3d hangPos, int hangIndex) {
        this.kind = kind;
        this.points = points == null ? Collections.<Vec3d>emptyList() : Collections.unmodifiableList(points);
        this.waterSegments = waterSegments;
        this.end = end;
        this.hitPos = hitPos;
        this.endPos = endPos;
        this.hitSide = hitSide;
        this.hitEntityBox = hitEntityBox;
        this.hitEntityKey = hitEntityKey;
        this.ticks = ticks;
        this.hangTick = hangTick;
        this.hangPos = hangPos;
        this.hangIndex = hangIndex;
    }

    public boolean hangs() {
        return hangTick >= 0;
    }

    public boolean landed() {
        return (end == End.BLOCK || end == End.ENTITY) && endPos != null;
    }

    public boolean hitEntity() {
        return end == End.ENTITY;
    }

    /**
     * 画面に出す「落ちる場所」。パールはテレポート先、ポーションは割れる位置、
     * 矢・雪玉などは当たった点。
     */
    public Vec3d landingPos() {
        if (!landed()) {
            return null;
        }
        if (kind == ProjectileKind.ENDER_PEARL || kind.isPotion()) {
            return endPos;
        }
        return hitPos;
    }
}
