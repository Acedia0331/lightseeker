package dev.acedia.mcsrpractice.state;

import dev.acedia.mcsrpractice.config.PracticeConfig;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;


/**
 * F3+B の当たり判定の枠そのものの色を変える。
 *   投げたエンダーアイ: 投げた瞬間に同期していたか(緑 = 同期 / 黄 = わずか / 赤 = デシンク)
 *   (無敵時間中のモブは 発光で出す。MobGlow)
 * F3+B が ON のときは EntityRenderDispatcher の当たり判定の枠の色を差し替え、
 * OFF のときだけ StateRenderer が同じ色の枠を自分で描く(二重にならないように)。
 */
public final class HitboxColors {

    private HitboxColors() {
    }

    /** F3+B の当たり判定が出ているか */
    public static boolean vanillaHitboxes() {
        try {
            return MinecraftClient.getInstance().getEntityRenderManager().shouldRenderHitboxes();
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** この当たり判定に付ける色(0〜255 の rgb)。null = バニラのまま(白) */
    public static int[] colorFor(Entity e) {
        if (PracticeConfig.eyeSyncOutline) {
            BoatEye.Target t = BoatEye.eyeTargetFor(MinecraftClient.getInstance(), e);
            if (t != null) {
                return t.sync.rgb;
            }
        }
        return null;
    }
}
