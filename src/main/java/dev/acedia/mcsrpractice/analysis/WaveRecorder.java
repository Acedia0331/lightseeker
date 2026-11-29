package dev.acedia.mcsrpractice.analysis;

import dev.acedia.mcsrpractice.McsrPracticeClient;
import dev.acedia.mcsrpractice.state.DamageWaveHud;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.entity.boss.dragon.EnderDragonEntity;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.Date;
import java.util.Locale;

/**
 * One Cycle の判定の見本に使う、本物の波の記録。
 *
 * <pre>
 * One Cycle の判定(爆破ダメージの波)が ON のとき、ドラゴンが降下(LANDING)を始めてから、降下・着地のフェーズを抜けて
 * 60tick たつまでを、.minecraft/mcsrpractice/wave-record/wave-日時.jsonl に1回の降下につき1ファイルで書き出す。
 * 降下の前の 60tick も最初に入れる(波の過去の部分を埋めるため)。
 * 1行1つ:
 *   {"n":サーバーの tick の通し番号,"ph":フェーズ,"ok":中心が決まっているか,"raw":ダメージ,"eff":無敵時間を入れたダメージ,
 *    "inv":無敵時間,"mark":▲の位置,"x","y","z","yaw":ドラゴン,"cx","cy","cz":爆発の中心,"fut":[先の100tick]}
 *   {"n":…,"boom":true}                  ベッド・アンカーの爆発
 *   {"n":…,"judge":"PERFECT","off":ずれ,"dmg":ダメージ,"ms":ずれ(ms),"plus":+1か}   判定(爆発の10tick後に出る)
 * </pre>
 */
public final class WaveRecorder {
    public static final WaveRecorder INSTANCE = new WaveRecorder();

    private static final int LANDING = 3;
    private static final int BEFORE = 60;
    private static final int AFTER = 60;
    private static final int MAX_LINES = 3000;

    private final ArrayDeque<String> before = new ArrayDeque<>();
    private StringBuilder cur;
    private int lines;
    private int idle;
    private long n;

    private WaveRecorder() {
    }

    private static boolean descending(int phase) {
        return phase == LANDING || phase == 5 || phase == 6 || phase == 7;
    }

    /** DamageWave.onServerTick の最後(サーバーのスレッド) */
    public synchronized void tick(EnderDragonEntity d, int phase, boolean ok, float raw, float eff, int invul, int mark,
                                  float[] fut, double[] center) {
        if (!dev.acedia.mcsrpractice.DevHooks.logs()) {
            return;
        }
        n++;
        StringBuilder sb = new StringBuilder(800);
        sb.append("{\"n\":").append(n).append(",\"ph\":").append(phase).append(",\"ok\":").append(ok)
                .append(",\"raw\":").append(f(raw)).append(",\"eff\":").append(f(eff)).append(",\"inv\":").append(invul)
                .append(",\"mark\":").append(mark);
        if (d != null) {
            sb.append(",\"x\":").append(f(d.getX())).append(",\"y\":").append(f(d.getY())).append(",\"z\":").append(f(d.getZ()))
                    .append(",\"yaw\":").append(f(d.yaw));
        }
        if (center != null) {
            sb.append(",\"cx\":").append(f(center[0])).append(",\"cy\":").append(f(center[1])).append(",\"cz\":").append(f(center[2]));
        }
        if (fut != null) {
            sb.append(",\"fut\":[");
            int k = Math.min(fut.length, DamageWaveHud.SHOW);
            for (int i = 0; i < k; i++) {
                if (i > 0) {
                    sb.append(',');
                }
                sb.append(f(fut[i]));
            }
            sb.append(']');
        }
        sb.append("}\n");
        String line = sb.toString();
        if (cur == null) {
            if (d != null && phase == LANDING) {
                cur = new StringBuilder();
                lines = 0;
                idle = 0;
                for (String b : before) {
                    cur.append(b);
                }
                before.clear();
            } else {
                before.addLast(line);
                while (before.size() > BEFORE) {
                    before.removeFirst();
                }
                return;
            }
        }
        cur.append(line);
        lines++;
        idle = d != null && descending(phase) ? 0 : idle + 1;
        if (idle >= AFTER || lines >= MAX_LINES) {
            flush();
        }
    }

    /** ベッド・アンカーの爆発(DamageWave.onExplosion) */
    public synchronized void boom() {
        if (cur != null) {
            cur.append("{\"n\":").append(n).append(",\"boom\":true}\n");
        }
    }

    /** One Cycle の判定が出た */
    public synchronized void judge(OneCycleJudge.Result r) {
        if (cur != null) {
            cur.append("{\"n\":").append(n).append(",\"judge\":\"").append(r.grade.label).append("\",\"off\":").append(r.offset)
                    .append(",\"dmg\":").append(f(r.damage)).append(",\"ms\":").append(r.msOffset)
                    .append(",\"plus\":").append(r.plusOne).append("}\n");
        }
    }

    private void flush() {
        StringBuilder data = cur;
        cur = null;
        before.clear();
        try {
            Path dir = FabricLoader.getInstance().getGameDir().resolve("mcsrpractice").resolve("wave-record");
            Files.createDirectories(dir);
            String name = "wave-" + new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(new Date()) + ".jsonl";
            Files.write(dir.resolve(name), data.toString().getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            McsrPracticeClient.LOGGER.warn("Failed to write wave record", e);
        }
    }

    private static String f(double v) {
        return String.format(Locale.ROOT, "%.3f", v);
    }
}
