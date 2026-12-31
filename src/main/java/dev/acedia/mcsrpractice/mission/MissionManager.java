package dev.acedia.mcsrpractice.mission;

import dev.acedia.mcsrpractice.Lang;
import dev.acedia.mcsrpractice.McsrPracticeClient;
import dev.acedia.mcsrpractice.record.Splits;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.options.KeyBinding;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.server.integrated.IntegratedServer;
import net.minecraft.text.LiteralText;

import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * ミッション(1つ)の挑戦を数える(クライアントのスレッド)。
 *
 * <pre>
 * できごと: ディメンションの移動(ネザーイン・ブラインド・エンドイン・クレジット)、進捗(廃要塞・フォートレス・
 *   ブレイズロッド・要塞)、統計 custom:deaths(死亡)、ドラゴンのフェーズが dying になった(討伐)。
 *   ネザーイン・ブラインド・エンドインは、同じワールドでは最初の1回だけ(入り直しても。ゲームを閉じるまで覚えておく)。
 *
 * ふつう: 開始のできごとが来たら挑戦が始まる(1ワールド1回)。ゴールで成功、ゴール前にワールドを出たら失敗
 *   (「ワールドリセット」OFF なら数えない)。開始前にワールドを出ても数えない。
 * 開始「前回のゴール」: ゴール・失敗の後(ワールドに入った直後も)、最初の入力で次の挑戦が始まる。
 *   入力 = キー割り当てのどれかを押した瞬間(キーボード・マウスのボタン)。視点の移動は入れない。押しっぱなしのキーは数えない。
 * タイム・制限時間は開始から(ポーズ中を除いた tick)。
 * 保存: .minecraft/mcsrpractice/missions.properties
 * </pre>
 */
public final class MissionManager {
    public static final MissionManager INSTANCE = new MissionManager();

    private final ConcurrentLinkedQueue<String[]> queue = new ConcurrentLinkedQueue<>();
    private Mission mission;
    /** 画面で直している途中の目標。「目標を設定する」を押すと mission に写す */
    private Mission draft;

    // ---- 今のワールド
    private IntegratedServer server;
    private String worldKey;
    private int tick;
    /** 挑戦が続いている(開始のできごとが来た後) */
    private boolean attempt;
    /** 開始の tick */
    private int startTick = -1;
    /** 開始「前回のゴール」で、次の入力を待っている */
    private boolean waitInput;
    /** ワールドに入ってから、まだキーかマウスのボタンを押していない(ワールド開始は最初の入力から) */
    private boolean waitWorldInput;
    /** キー割り当てごとの前の tick の押し具合(押した瞬間を取るため) */
    private boolean[] lastPressed = new boolean[0];
    /** このワールドで起きたできごとと、その tick(ミッションを途中で変えたときに今のワールドから数え直すため) */
    private final Map<String, Integer> seen = new HashMap<>();
    /** ワールドごとの、もう起きた「1回だけ」のできごと(ネザーイン・ブラインド・エンドイン) */
    private final Map<String, Set<String>> onceDone = new HashMap<>();

    /** 画面に出す直近の結果 */
    public volatile String flash;
    public volatile long flashMs;
    public volatile boolean flashGood;

    private MissionManager() {
    }

    /** どのスレッドからでも */
    public void event(String type, String key, String value, String extra) {
        queue.add(new String[]{type, key == null ? "" : key, value == null ? "" : value, extra == null ? "" : extra});
    }

    public Mission mission() {
        ensureLoaded();
        return mission;
    }

    // ------------------------------------------------------------ 毎tick

    public void tick(MinecraftClient mc) {
        ensureLoaded();
        IntegratedServer srv = mc.getServer();
        if (srv == null) {
            if (server != null) {
                endWorld();
            }
            queue.clear();
            return;
        }
        if (mc.player == null || mc.world == null) {
            return; // 読み込み中
        }
        if (srv != server) {
            if (server != null) {
                endWorld();
            }
            startWorld(srv);
        }
        if (mc.isPaused()) {
            return;
        }
        tick++;
        String[] e;
        while ((e = queue.poll()) != null) {
            handle(e);
        }
        boolean input = newInput(mc);
        Mission m = mission;
        if (waitWorldInput && input && mc.currentScreen == null) {
            waitWorldInput = false;
            on("start");
        }
        if (waitInput && input && m.counting() && m.afterGoal() && mc.currentScreen == null) {
            waitInput = false;
            begin();
        }
        if (attempt && m.useLimit && tick - startTick > m.limitSec * 20) {
            finish(false, "時間切れ");
        }
    }

    /** キー割り当てのどれかを、この tick で押し始めたか(キーボード・マウスのボタン。視点の移動は入らない) */
    private boolean newInput(MinecraftClient mc) {
        KeyBinding[] keys = mc.options.keysAll;
        if (lastPressed.length != keys.length) {
            lastPressed = new boolean[keys.length];
        }
        boolean any = false;
        for (int i = 0; i < keys.length; i++) {
            boolean p = keys[i].isPressed();
            if (p && !lastPressed[i]) {
                any = true;
            }
            lastPressed[i] = p;
        }
        return any;
    }

    private void startWorld(IntegratedServer srv) {
        server = srv;
        tick = 0;
        attempt = false;
        startTick = -1;
        seen.clear();
        queue.clear();
        String key;
        try {
            key = srv.getSaveProperties().getLevelName() + "#" + srv.getSaveProperties().getGeneratorOptions().getSeed();
        } catch (RuntimeException ex) {
            key = "world@" + System.identityHashCode(srv);
        }
        worldKey = key;
        waitInput = mission.afterGoal(); // まだゴールしていなくても、入ってから最初の入力で始める
        waitWorldInput = true; // ワールド開始は、入ってから最初の入力で起きる
    }

    private void endWorld() {
        if (attempt && mission.resetFails) {
            finish(false, "ワールドリセット");
        }
        attempt = false; // OFF ならその回は数えない
        startTick = -1;
        waitInput = false;
        waitWorldInput = false;
        server = null;
        worldKey = null;
    }

    private void handle(String[] e) {
        String type = e[0];
        if ("advancement".equals(type)) {
            Splits.Def d = Splits.byAdvancement(e[1]);
            if (d != null && !"nether".equals(d.key) && !"end".equals(d.key) && !"finish".equals(d.key)) {
                on(d.key); // ネザー・エンドはディメンションの移動、討伐はドラゴンのフェーズから取る
            }
        } else if ("split".equals(type)) {
            on(e[1]);
        } else if ("stat".equals(type)) {
            if ("custom:deaths".equals(e[1])) {
                on("death");
            }
        } else if ("dragon".equals(type)) {
            if ("dying".equals(e[1])) {
                on("kill");
            }
        }
    }

    /** 挑戦を始める */
    private void begin() {
        attempt = true;
        startTick = tick;
    }

    /** できごと1つ */
    private void on(String ev) {
        if (Mission.oncePerWorld(ev) && worldKey != null
                && !onceDone.computeIfAbsent(worldKey, k -> new HashSet<>()).add(ev)) {
            return; // 同じワールドで2回目
        }
        seen.put(ev, tick);
        Mission m = mission;
        if (!m.counting()) {
            return;
        }
        if (!attempt) {
            if (!m.afterGoal() && ev.equals(m.start) && worldKey != null && !m.worlds.contains(worldKey)) {
                m.rememberWorld(worldKey);
                save();
                begin();
            }
            return;
        }
        if (m.noDeath && "death".equals(ev)) {
            finish(false, "死亡");
            return;
        }
        if (ev.equals(m.goal)) {
            finish(true, "");
        }
    }

    private void finish(boolean success, String reason) {
        if (!attempt) {
            return;
        }
        attempt = false;
        Mission m = mission;
        waitInput = m.afterGoal(); // 前回のゴール: 次の入力で次の挑戦
        int took = tick - startTick;
        startTick = -1;
        if (success && m.useLimit && took > m.limitSec * 20) {
            success = false;
            reason = "時間切れ";
        }
        int before = m.streak;
        boolean nowAchieved = m.record(success, took);
        save();
        // 音: 達成 = 実績解除の音 / 成功 = レベルアップの音 / 成功が続いていたのに失敗 = リスポーンアンカーを使い切った音
        if (nowAchieved) {
            sound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE);
        } else if (success) {
            sound(SoundEvents.ENTITY_PLAYER_LEVELUP);
        } else if (before > 0) {
            sound(SoundEvents.BLOCK_RESPAWN_ANCHOR_DEPLETE, ANCHOR_VOLUME);
        }
        StringBuilder pr = new StringBuilder();
        if (m.useOfN) {
            pr.append(Lang.t("直近%s回で%s/%s", Math.min(m.ofN, m.attempts()), m.recentSuccesses(), m.ofNeed)).append(' ');
        }
        if (m.useAvg) {
            pr.append(Lang.t("平均 %s (%s/%s回)", Mission.time(m.recentAverage()), m.averageCount(), m.avgN));
        }
        String progress = pr.toString().trim();
        String text = Lang.t(success ? "§6成功" : "§c失敗") + " §f" + m.title()
                + (success ? " §7" + Mission.time(took) : " §7(" + Lang.t(reason) + ")") + " §f" + progress;
        if (nowAchieved) {
            text = Lang.t("§6§l目標達成!") + " §r§f" + m.title() + " " + m.goalText();
        }
        flash = text;
        flashMs = System.currentTimeMillis();
        flashGood = success;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player != null && nowAchieved) {
            mc.player.sendMessage(new LiteralText(text), false); // 達成はチャットに残す
        }
    }

    /**
     * 画面からミッションを変えたとき。中身(区間・失敗条件)が変わったら進み具合は別物なのでリセットし、
     * 今いるワールドから新しいルールで数え直す。
     * 開始のできごとがこのワールドで既に起きていれば、そこから測る。ゴールまで済んでいれば次の開始(練習マップならドラゴンの出し直し)を待つ。
     * 成功条件だけの変更なら進み具合は残す。
     */
    public void changed(boolean definition) {
        apply(definition);
        if (definition) {
            soundGoalSet();
        }
    }

    /** 画面で直す目標(押すまでは数えるほうに入らない) */
    public Mission draft() {
        ensureLoaded();
        if (draft == null) {
            draft = new Mission();
            draft.copyDefinition(mission);
        }
        return draft;
    }

    /** 画面の目標が、数えている目標と違う(まだ設定していない変更がある) */
    public boolean draftPending() {
        return !mission.defined || !draft().sameDefinition(mission);
    }

    /** 「目標を設定する」: 画面の目標を写して、進み具合を消して数え直す */
    public void commitDraft() {
        Mission m = mission();
        m.copyDefinition(draft());
        m.defined = true;
        apply(true);
        soundGoalSet();
    }

    /** 進み具合を消して、今いるワールドから数え直す(音は鳴らさない) */
    public void resetProgress() {
        apply(true);
    }

    /** リスポーンアンカーの音(目標を決めた・失敗した)の大きさ。ほかの音(0.25)の 2 倍 */
    private static final float ANCHOR_VOLUME = 0.5F;

    /** 目標を設定した・練習の目標を ON にした音(リスポーンアンカーでリスポーン地点を設定した時の音) */
    public void soundGoalSet() {
        sound(SoundEvents.BLOCK_RESPAWN_ANCHOR_SET_SPAWN, ANCHOR_VOLUME);
    }

    /** 目標の音(ON/OFF なし。いつも鳴らす) */
    private void sound(SoundEvent e) {
        sound(e, 0.25F);
    }

    private void sound(SoundEvent e, float volume) {
        try {
            MinecraftClient.getInstance().getSoundManager().play(PositionedSoundInstance.master(e, 1.0F, volume));
        } catch (RuntimeException ignored) {
            // 鳴らせなくても数えるのは続ける
        }
    }

    private void apply(boolean definition) {
        if (definition) {
            Mission m = mission;
            m.resetProgress();
            attempt = false;
            startTick = -1;
            waitInput = false;
            if (worldKey != null && m.counting()) {
                if (m.afterGoal()) {
                    waitInput = true; // 次の入力から
                } else {
                    Integer s = seen.get(m.start);
                    Integer g = seen.get(m.goal);
                    if (s != null) {
                        // 開始がこのワールドで既に起きていれば、そこから測る(ゴールまで済んでいればこのワールドはもう数えない)
                        m.rememberWorld(worldKey);
                        if (g == null || g < s) {
                            attempt = true;
                            startTick = s;
                        }
                    }
                }
            }
        }
        save();
    }

    // ------------------------------------------------------------ 保存

    private static Path file() {
        return FabricLoader.getInstance().getGameDir().resolve("mcsrpractice").resolve("missions.properties");
    }

    private void ensureLoaded() {
        if (mission != null) {
            return;
        }
        mission = new Mission();
        Path f = file();
        if (!Files.exists(f)) {
            save();
            return;
        }
        Properties p = new Properties();
        try (InputStream in = Files.newInputStream(f)) {
            p.load(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8));
        } catch (Exception ex) {
            McsrPracticeClient.LOGGER.warn("Failed to read missions", ex);
            return;
        }
        Mission m = mission;
        if (p.getProperty("start") == null) {
            return; // 0.10.x の形式(ミッションが複数)。中身が違うので引き継がない
        }
        m.name = p.getProperty("name", m.name);
        m.start = p.getProperty("start", m.start);
        m.goal = p.getProperty("goal", m.goal);
        m.defined = Boolean.parseBoolean(p.getProperty("defined", "true")); // defined がない古い設定は、決めてある目標として読む
        if ("none".equals(m.start)) {
            m.start = "prev_goal"; // 「なし」は「前回のゴール」に
        }
        if (!Mission.known(m.start) || Mission.goalOnly(m.start) || !Mission.known(m.goal) || Mission.startOnly(m.goal)) {
            Mission d = new Mission();
            m.start = d.start;
            m.goal = d.goal;
            m.defined = false;
        }
        int limit = parse(p.getProperty("limit"), 0);
        m.useLimit = p.getProperty("useLimit") != null ? Boolean.parseBoolean(p.getProperty("useLimit")) : limit > 0;
        m.limitSec = limit > 0 ? Math.max(15, Math.min(30 * 60, limit)) : new Mission().limitSec;
        m.noDeath = Boolean.parseBoolean(p.getProperty("noDeath", String.valueOf(new Mission().noDeath)));
        m.resetFails = Boolean.parseBoolean(p.getProperty("resetFails", "true"));
        if (p.getProperty("useStreak") != null) {
            boolean useStreak = Boolean.parseBoolean(p.getProperty("useStreak"));
            m.useOfN = Boolean.parseBoolean(p.getProperty("useOfN", "false"));
            m.useAvg = Boolean.parseBoolean(p.getProperty("useAvg", "false"));
            m.ofN = Math.max(1, parse(p.getProperty("ofN"), 5));
            m.ofNeed = Math.max(1, Math.min(m.ofN, parse(p.getProperty("ofNeed"), 4)));
            m.avgN = Math.max(1, parse(p.getProperty("avgN"), 5));
            if (useStreak && !m.useOfN) {
                // 連続成功は成功率の N回中N回に
                int n = Math.max(1, parse(p.getProperty("streakNeed"), 5));
                m.useOfN = true;
                m.ofN = n;
                m.ofNeed = n;
            }
        }
        m.ofN = Math.min(Mission.OF_N_MAX, m.ofN);
        m.avgN = Math.min(Mission.AVG_N_MAX, m.avgN);
        m.ofNeed = Math.min(m.ofN, m.ofNeed);
        m.avgSec = Math.max(5, parse(p.getProperty("avg"), new Mission().avgSec));
        m.active = Boolean.parseBoolean(p.getProperty("active", "true"));
        m.history = p.getProperty("history", "").replaceAll("[^01]", "");
        for (String t : p.getProperty("times", "").split(",")) {
            if (!t.trim().isEmpty()) {
                m.times.add(parse(t, 0));
            }
        }
        m.streak = parse(p.getProperty("streak"), 0);
        m.achieved = Boolean.parseBoolean(p.getProperty("achieved", "false"));
        m.achievedAt = parseLong(p.getProperty("achievedAt"));
        String w = p.getProperty("worlds", "");
        if (!w.isEmpty()) {
            Collections.addAll(m.worlds, w.split("\u001f"));
        }
    }

    public void save() {
        Mission m = mission;
        if (m == null) {
            return;
        }
        Properties p = new Properties();
        p.setProperty("name", m.name);
        p.setProperty("start", m.start);
        p.setProperty("goal", m.goal);
        p.setProperty("useLimit", String.valueOf(m.useLimit));
        p.setProperty("limit", String.valueOf(m.limitSec));
        p.setProperty("noDeath", String.valueOf(m.noDeath));
        p.setProperty("resetFails", String.valueOf(m.resetFails));
        p.setProperty("useOfN", String.valueOf(m.useOfN));
        p.setProperty("useAvg", String.valueOf(m.useAvg));
        p.setProperty("ofN", String.valueOf(m.ofN));
        p.setProperty("ofNeed", String.valueOf(m.ofNeed));
        p.setProperty("avgN", String.valueOf(m.avgN));
        p.setProperty("avg", String.valueOf(m.avgSec));
        p.setProperty("active", String.valueOf(m.active));
        p.setProperty("defined", String.valueOf(m.defined));
        p.setProperty("history", m.history);
        StringBuilder ts = new StringBuilder();
        for (int t : m.times) {
            if (ts.length() > 0) {
                ts.append(',');
            }
            ts.append(t);
        }
        p.setProperty("times", ts.toString());
        p.setProperty("streak", String.valueOf(m.streak));
        p.setProperty("achieved", String.valueOf(m.achieved));
        p.setProperty("achievedAt", String.valueOf(m.achievedAt));
        p.setProperty("worlds", String.join("\u001f", m.worlds));
        try {
            Path f = file();
            Files.createDirectories(f.getParent());
            try (OutputStream out = Files.newOutputStream(f)) {
                p.store(new java.io.OutputStreamWriter(out, java.nio.charset.StandardCharsets.UTF_8), "lightseeker mission");
            }
        } catch (Exception ex) {
            McsrPracticeClient.LOGGER.warn("Failed to save missions", ex);
        }
    }

    private static int parse(String s, int def) {
        try {
            return s == null ? def : Integer.parseInt(s.trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private static long parseLong(String s) {
        try {
            return s == null ? 0L : Long.parseLong(s.trim());
        } catch (NumberFormatException e) {
            return 0L;
        }
    }
}
