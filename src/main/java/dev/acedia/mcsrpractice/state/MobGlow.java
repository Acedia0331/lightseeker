package dev.acedia.mcsrpractice.state;

import dev.acedia.mcsrpractice.analysis.PiglinMonitor;
import dev.acedia.mcsrpractice.config.PracticeConfig;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;

import java.util.Map;

/**
 * モブを光らせる色。バニラの発光の輪郭を、見た目だけ付ける。
 *
 * <pre>
 * - 無敵時間の表示: 無敵時間が 10 より大きいモブ(ドラゴンは体力バーの縁で出すので入れない) = 水色
 * - ピグリンと交易の「怒り状態の表示」: 自分に怒っているピグリン = オレンジ(金を渡せば気がそれる) / 赤(殴った後で気がそれない)
 * - 両方に当たるときは、無敵時間の水色を先に出し、無敵時間が終わったら怒りの色に戻る
 * </pre>
 *
 * MinecraftClientMixin(輪郭を描くか)と EntityGlowMixin(輪郭の色)から、描くエンティティごとに呼ばれる。
 */
public final class MobGlow {
    public static final int INVUL = 0x30D8FF;
    public static final int ANGRY = 0xFF8C00;
    public static final int ANGRY_NO_GOLD = 0xFF2828;

    private MobGlow() {
    }

    /** このエンティティを光らせる色(0xRRGGBB)。光らせないなら -1 */
    public static int color(Entity e) {
        try {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc == null || mc.world == null || e == null || e.world != mc.world
                    || dev.acedia.mcsrpractice.prenav.PrenavCalibration.isActive() || PieGuard.quiet()) {
                return -1;
            }
            int id = e.getEntityId();
            if (PracticeConfig.mobInvulnerability) {
                Integer t = Internals.INSTANCE.nearbyInvul.get(id);
                if (t != null && t > 10) {
                    return INVUL;
                }
            }
            if (PracticeConfig.piglinDisplay && PracticeConfig.piglinAngryBox) {
                PiglinMonitor pm = PiglinMonitor.INSTANCE;
                if (pm.snapshotWorld != null && pm.snapshotWorld == ServerView.world(mc)) {
                    Map<Integer, PiglinMonitor.Info> snap = pm.snapshot;
                    PiglinMonitor.Info in = snap.get(id);
                    if (in != null && in.angry) {
                        return in.goldBlocked ? ANGRY_NO_GOLD : ANGRY;
                    }
                }
            }
        } catch (RuntimeException ignored) {
            // 描画を止めない
        }
        return -1;
    }
}
