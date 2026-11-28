package dev.acedia.mcsrpractice.speed;

import dev.acedia.mcsrpractice.Lang;
import dev.acedia.mcsrpractice.config.PracticeConfig;
import net.minecraft.client.MinecraftClient;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.integrated.IntegratedServer;
import net.minecraft.text.LiteralText;

/**
 * スローモーション。ゲームの中の時間の進み方はそのままで、1 tick にかける実際の時間だけを長くする(TAS のスローと同じ考え方)。
 *
 * <pre>
 * - 1 tick の中身(動き・当たり判定・入力の読み方)は変えない。変えるのは「次の tick までの待ち時間」だけ
 *   クライアント: RenderTickCounter の 1 tick の長さ(50ms)を 50 / 速さ にする(RenderTickCounterMixin)
 *   サーバー:   シングルプレイの中のサーバー(IntegratedServer)の tick の間隔 50ms を同じだけ長くする(MinecraftServerMixin)
 * - 両方が同じだけ遅くならないと、クライアントとサーバーの tick がずれて巻き戻りなどが起きる。
 *   なので両方の差し込みが実際に動いているのを確かめてから遅くする(どちらかが他の mod に潰されていたら等速のまま)
 * - シングルプレイで今遊んでいるワールドだけ。マルチ・LAN に公開中・裏で作っているワールド(シード確認用・SeedQueue など)には効かない
 * - 視点(マウス)は毎フレーム動くのでいつも通りの速さで回る。音・ミリ秒で測っている表示(タイマーなど)は実時間のまま
 * </pre>
 */
public final class GameSpeed {
    /** スローモーション中か(キーで切り替え。保存しない = 起動したときは等速) */
    public static boolean slow = false;

    /** 今かかっている速さ(1 = 等速)。描画スレッドが毎フレーム決め、サーバーのスレッドが読む */
    private static volatile float factor = 1.0F;
    /** 差し込みが動いたか(どちらかが動いていなければ遅くしない) */
    private static volatile boolean clientHooked;
    private static volatile boolean serverHooked;

    private GameSpeed() {
    }

    /** 今の速さ(1 = 等速) */
    public static float factor() {
        return factor;
    }

    /** RenderTickCounter の 1 tick の長さ(ms)。毎フレーム呼ばれるので、ここで速さを決め直す */
    public static float clientTickTime(float vanilla) {
        clientHooked = true;
        factor = decide();
        return factor == 1.0F ? vanilla : vanilla / factor;
    }

    /** MinecraftServer.runServer の tick の間隔(ms)。シングルプレイのサーバーだけ遅くする */
    public static long serverTickMs(MinecraftServer server, long vanilla) {
        // 今遊んでいるワールドのサーバーだけ(SeedQueue などが裏で作っているワールドのサーバーは等速のまま)
        if (!(server instanceof IntegratedServer) || MinecraftClient.getInstance().getServer() != server) {
            return vanilla;
        }
        serverHooked = true;
        float f = factor;
        return f == 1.0F ? vanilla : Math.round(vanilla / f);
    }

    /** 遅くできるか(できないときの理由。できるなら null) */
    public static String unavailableReason() {
        MinecraftClient mc = MinecraftClient.getInstance();
        IntegratedServer server = mc.getServer();
        if (mc.world == null) {
            return Lang.t("ワールドに入っていません");
        }
        if (server == null || !mc.isIntegratedServerRunning()) {
            return Lang.t("シングルプレイだけで使えます");
        }
        if (server.isRemote()) {
            return Lang.t("LAN に公開している間は使えません");
        }
        if (!clientHooked || !serverHooked) {
            return Lang.t("ほかの Mod と重なっていて使えません");
        }
        return null;
    }

    private static float decide() {
        if (!slow || unavailableReason() != null) {
            return 1.0F;
        }
        return Math.max(5, Math.min(100, PracticeConfig.slowSpeed)) / 100.0F;
    }

    /** キーで切り替え(クライアントの tick から) */
    public static void toggle(MinecraftClient mc) {
        String why = unavailableReason();
        if (!slow && why != null) {
            message(mc, Lang.t("§7ゲームスピード: %s", why));
            return;
        }
        slow = !slow;
        message(mc, slow ? Lang.t("§bゲームスピード: §f×%s", label(PracticeConfig.slowSpeed)) : Lang.t("§bゲームスピード: §f×1"));
    }

    /** 速さの表示(25 → 0.25) */
    public static String label(int percent) {
        return String.format(java.util.Locale.ROOT, "%.2f", percent / 100.0D);
    }

    private static void message(MinecraftClient mc, String s) {
        if (mc.player != null) {
            mc.player.sendMessage(new LiteralText(s), true);
        }
    }
}
