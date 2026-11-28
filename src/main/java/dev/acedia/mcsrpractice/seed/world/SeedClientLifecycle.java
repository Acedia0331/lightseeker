package dev.acedia.mcsrpractice.seed.world;

import dev.acedia.mcsrpractice.Lang;
import com.google.gson.*;

import dev.acedia.mcsrpractice.KeyBinds;
import dev.acedia.mcsrpractice.seed.*;

import net.minecraft.client.MinecraftClient;
import net.minecraft.server.MinecraftServer;
import net.minecraft.text.LiteralText;

import java.io.*;

/**
 * シード機能の、毎 tick の処理(MinecraftClientMixin から)。
 * <pre>
 * ワールドに入ったとき … 「探して遊ぶ」で作ったワールドなら、条件に合っていたかを見る(合わなければ SeedPlay が出て作り直す)。
 *                        合っていれば遊んだことにして、チャットに条件の名前とシードを1行出す
 * キー                … 次のシードで遊ぶ / 探している進み具合
 * </pre>
 * 遊んだことにするのは、実際にワールドに入ったときだけ(作っただけ・合わなかったものは数えない)。
 */
public final class SeedClientLifecycle {
    private static MinecraftServer announced;

    /** 裏で候補を確かめてよいのは、ワールドに入っていない間だけ */
    private static final java.util.function.BooleanSupplier OUTSIDE_WORLD = () -> {
        MinecraftClient c = MinecraftClient.getInstance();
        return c != null && c.world == null && c.getServer() == null;
    };

    public static void tick(MinecraftClient mc) {
        if (dev.acedia.mcsrpractice.seed.verify.BackgroundVerifier.gate != OUTSIDE_WORLD)
            dev.acedia.mcsrpractice.seed.verify.BackgroundVerifier.gate = OUTSIDE_WORLD;
        dev.acedia.mcsrpractice.seed.search.SeedEstimateService.worldTick(OUTSIDE_WORLD.getAsBoolean());
        SeedPlay.tick(mc);
        MinecraftServer server = mc.getServer();
        if (server == null) {
            announced = null;
        } else if (server != announced && mc.player != null && mc.world != null) {
            announced = server;
            JsonObject r = WorldSeeds.record(server);
            if (r != null && !SeedPlay.onJoin(mc, server, r)) joined(mc, server, r);
        }
        while (KeyBinds.SEED_NEXT.wasPressed()) {
            if (SeedPlay.active()) message(mc, Lang.t("§b[シード]§f %s", progressText(SeedPicker.game().progress())));
            else SeedPlay.next(mc);
        }
    }

    private static void joined(MinecraftClient mc, MinecraftServer server, JsonObject r) {
        if (r.has("played") && r.get("played").getAsBoolean()) return; // 前に入ったワールドを開き直しただけ
        try {
            // 古い版・手で作った記録には token が無いことがある(そのときは使用済みにする予約が無い)
            if (r.has("token")) SeedPicker.game().provider.played(r.get("token").getAsString());
            r.addProperty("played", true);
            server.execute(
                    () -> {
                        try {
                            WorldSeeds.update(server, r);
                        } catch (IOException e) {
                            log(e);
                        }
                    });
        } catch (Exception e) {
            log(e);
        }
        String v = r.has("verification") ? r.get("verification").getAsString() : "";
        String tail = "PASS".equals(v) ? "" : "  " + Lang.t("FAIL".equals(v) ? "§c条件に合っていません" : "§e条件を確かめきれませんでした");
        message(mc, Lang.t("§b[シード]§f %s", seedText(r)) + tail);
    }

    /** 「シード 123」か、次元ごとに別なら「オーバーワールド 1 / ネザー 2 / エンド 3」 */
    private static String seedText(JsonObject r) {
        try {
            SeedValues v = SeedValues.read(r.getAsJsonObject("seeds"));
            if (v.overworld == v.nether && v.nether == v.end) return Lang.t("シード %s", v.overworld);
            return Lang.t("オーバーワールド %s / ネザー %s / エンド %s", v.overworld, v.nether, v.end);
        } catch (RuntimeException e) {
            return String.valueOf(r.get("seeds"));
        }
    }

    /** 進み具合を1行で(調べた・見つけた・1秒に) */
    public static String progressText(JsonObject p) {
        if (p == null || p.entrySet().isEmpty()) return Lang.t("探索前");
        StringBuilder b = new StringBuilder();
        boolean running = p.has("running") && p.get("running").getAsBoolean();
        b.append(Lang.t(running ? "探索中" : "停止中"));
        if (p.has("examined"))
            b.append("  ").append(Lang.t("%s個", String.format(java.util.Locale.ROOT, "%,d", p.get("examined").getAsLong())));
        if (p.has("found")) b.append(Lang.t("・発見 %s個", p.get("found").getAsLong()));
        if (running && p.has("per_second"))
            b.append(Lang.t("(%s個/秒)", String.format(java.util.Locale.ROOT, "%,d", Math.round(p.get("per_second").getAsDouble()))));
        return b.toString();
    }

    private static void message(MinecraftClient mc, String s) {
        if (mc.player != null) mc.player.sendMessage(new LiteralText(s), false);
    }

    private static void log(Exception e) {
        org.apache.logging.log4j.LogManager.getLogger("MCSR SeedPicker").warn("シード", e);
    }

    private SeedClientLifecycle() {}
}
