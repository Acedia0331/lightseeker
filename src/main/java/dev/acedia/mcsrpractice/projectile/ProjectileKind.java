package dev.acedia.mcsrpractice.projectile;

import net.minecraft.entity.Entity;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.entity.projectile.TridentEntity;
import net.minecraft.entity.projectile.thrown.EggEntity;
import net.minecraft.entity.projectile.thrown.EnderPearlEntity;
import net.minecraft.entity.projectile.thrown.ExperienceBottleEntity;
import net.minecraft.entity.projectile.thrown.PotionEntity;
import net.minecraft.entity.projectile.thrown.SnowballEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;

/**
 * 対応する投射物と、1.16.1 のソースから取った物理パラメータ。
 *
 * <pre>
 *                 初速    ピッチ補正  重力        水中減速  投げた人の速度
 * エンダーパール   1.5     0          0.03F       0.8F      加算
 * 雪玉・卵         1.5     0          0.03F       0.8F      加算
 * ポーション       0.5     -20°       0.05F       0.8F      加算
 * 経験値瓶         0.7     -20°       0.07F       0.8F      加算
 * 弓の矢           引き×3  0          0.05        0.6F      加算
 * クロスボウの矢   3.15    0          0.05        0.6F      加算しない
 * トライデント     2.5     0          0.05        0.99F     加算
 * 釣り竿のウキ     向きから 0.6/長さ+0.5 倍  重力 0.03(移動の前)・減速 0.92  加算しない(TrajectorySimulator.simulateBobber)
 * </pre>
 */
public enum ProjectileKind {
    ENDER_PEARL("エンダーパール", 1.5F, 0.0F, 0.03F, 0.8F, Style.THROWN),
    SNOWBALL("雪玉", 1.5F, 0.0F, 0.03F, 0.8F, Style.THROWN),
    EGG("卵", 1.5F, 0.0F, 0.03F, 0.8F, Style.THROWN),
    SPLASH_POTION("スプラッシュポーション", 0.5F, -20.0F, 0.05F, 0.8F, Style.THROWN),
    LINGERING_POTION("残留ポーション", 0.5F, -20.0F, 0.05F, 0.8F, Style.THROWN),
    EXPERIENCE_BOTTLE("経験値瓶", 0.7F, -20.0F, 0.07F, 0.8F, Style.THROWN),
    /** 初速は引き具合 × 3.0 */
    BOW_ARROW("弓", 3.0F, 0.0F, 0.05F, 0.6F, Style.ARROW),
    CROSSBOW_ARROW("クロスボウ", 3.15F, 0.0F, 0.05F, 0.6F, Style.ARROW),
    TRIDENT("トライデント", 2.5F, 0.0F, 0.05F, 0.99F, Style.ARROW),
    /** 釣り竿のウキ(FishingBobberEntity)。物理はほかと違うので TrajectorySimulator.simulateBobber で計算する */
    FISHING_BOBBER("釣り竿", 0.0F, 0.0F, 0.03F, 0.92F, Style.BOBBER);

    public enum Style {
        /** ThrownEntity: 衝突したtickの移動前の位置で処理される(パールのテレポート先、ポーションの割れる位置) */
        THROWN,
        /** PersistentProjectileEntity: 当たった点に刺さる */
        ARROW,
        /** FishingBobberEntity: 普通のエンティティと同じようにブロックにぶつかって止まる(Entity.move) */
        BOBBER
    }

    public final String label;
    public final float speed;
    /** setProperties の roll 引数(上下方向の角度にだけ足される) */
    public final float pitchOffset;
    public final double gravity;
    public final double waterDrag;
    public final Style style;
    /** 当たり判定の大きさ(EntityType)。投擲物 0.25、矢・トライデント 0.5 */
    public final double size;

    ProjectileKind(String label, float speed, float pitchOffset, float gravity, float waterDrag, Style style) {
        this.label = label;
        this.speed = speed;
        this.pitchOffset = pitchOffset;
        this.gravity = gravity;
        this.waterDrag = waterDrag;
        this.style = style;
        this.size = style == Style.ARROW ? 0.5F : 0.25F;
    }

    public static final double DRAG_AIR = 0.99F;
    public static final float DIVERGENCE = 1.0F;

    public boolean isPotion() {
        return this == SPLASH_POTION || this == LINGERING_POTION;
    }

    /** 実際に生成されたエンティティから種類を判定する(サーバー側の追跡用) */
    public static ProjectileKind ofEntity(Entity e) {
        if (e instanceof EnderPearlEntity) {
            return ENDER_PEARL;
        }
        if (e instanceof SnowballEntity) {
            return SNOWBALL;
        }
        if (e instanceof EggEntity) {
            return EGG;
        }
        if (e instanceof PotionEntity) {
            return ofPotion(((PotionEntity) e).getStack());
        }
        if (e instanceof ExperienceBottleEntity) {
            return EXPERIENCE_BOTTLE;
        }
        if (e instanceof net.minecraft.entity.projectile.FishingBobberEntity) {
            return FISHING_BOBBER;
        }
        if (e instanceof TridentEntity) {
            return TRIDENT;
        }
        if (e instanceof PersistentProjectileEntity) {
            return ((PersistentProjectileEntity) e).isShotFromCrossbow() ? CROSSBOW_ARROW : BOW_ARROW;
        }
        return null;
    }

    /** ポーションの種類は、投げたときに入っているアイテムで決まる(PotionEntity.isLingering と同じ判定)。 */
    static ProjectileKind ofPotion(ItemStack stack) {
        return stack.getItem() == Items.LINGERING_POTION ? LINGERING_POTION : SPLASH_POTION;
    }

    /** 物理が同じなら同じ種類として扱う(予測と実際の対応づけ用) */
    public boolean samePhysics(ProjectileKind o) {
        if (o == null) {
            return false;
        }
        if (this == o) {
            return true;
        }
        return this.style == o.style && this.gravity == o.gravity && this.waterDrag == o.waterDrag;
    }
}
