package dev.acedia.mcsrpractice.config;

import dev.acedia.mcsrpractice.McsrPracticeClient;
import net.fabricmc.loader.api.FabricLoader;

import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * config/mcsrpractice.properties に保存される設定。
 */
public final class PracticeConfig {
    /** 軌道予測の表示(OFF で線も数値も出さない) */
    public static boolean trajectory = true;
    /** 着弾範囲の赤い円を表示するか */
    public static boolean dispersion = true;
    /** ホットバーの右にアイコンと飛距離を出すか */
    public static boolean showDistance = true;
    /** 撃った後の確定弾道(白い線)を出すか */
    public static boolean showConfirmed = true;
    /** 当たるエンティティを箱で囲むか */
    public static boolean highlightEntity = true;
    /** 壁の向こうの線も薄く描くか */
    public static boolean seeThroughWalls = false;
    // 線・落ちる場所・数字は個別の ON/OFF
    /** 軌道線(OFF なら着弾点だけ) */
    public static boolean trajLine = true;
    /** 画面右上の数値 */
    public static boolean trajPanel;

    /** パールのテレポート直後の体の箱 */
    public static boolean showPearlTeleport = false;
    /** パールハング判定(エンティティが動かないチャンクで止まる) */
    public static boolean enableHang = true;

    // 投射物ごとの ON/OFF
    public static boolean enablePearl = true;
    public static boolean enableSnowball = false;
    public static boolean enableEgg = false;
    public static boolean enableXpBottle = false;
    public static boolean enablePotion = false;
    public static boolean enableBow = true;
    public static boolean enableCrossbow = true;
    public static boolean enableTrident = false;
    /** 釣り竿のウキ */
    public static boolean enableFishingRod = false;

    public static boolean isEnabled(dev.acedia.mcsrpractice.projectile.ProjectileKind k) {
        if (k == null) {
            return false;
        }
        switch (k) {
            case ENDER_PEARL:
                return enablePearl;
            case SNOWBALL:
                return enableSnowball;
            case EGG:
                return enableEgg;
            case SPLASH_POTION:
            case LINGERING_POTION:
                return enablePotion;
            case EXPERIENCE_BOTTLE:
                return enableXpBottle;
            case BOW_ARROW:
                return enableBow;
            case CROSSBOW_ARROW:
                return enableCrossbow;
            case TRIDENT:
                return enableTrident;
            case FISHING_BOBBER:
                return enableFishingRod;
            default:
                return true;
        }
    }
    // --- 状態表示  ---
    public enum DisplayLevel {
        OFF("OFF"),
        /** ホットバーの左のアイコン・バニラのバーへの重ね描き */
        ICON("アイコン");

        public final String label;

        DisplayLevel(String label) {
            this.label = label;
        }

        static DisplayLevel parse(String s, DisplayLevel def) {
            for (DisplayLevel m : values()) {
                if (m.name().equals(s)) {
                    return m;
                }
            }
            return def;
        }
    }

    /** 同期(デシンク)表示 */
    /** 周りのブロックをサーバーと比べて、幽霊ブロックを枠で表示 */
    public static boolean ghostBlocks = true;
    /** ゴーストアイテム: 見た目と実際(サーバー)で食い違うインベントリの欄を紫の枠で囲む。GhostItems */
    public static boolean ghostItems = true;
    /** 左上に yaw / pitch を小数5桁で常に表示 */
    public static boolean preciseAngle = true;
    /** 精密角度の小数の桁数 */
    public static int angleDigits = 1;
    /** ボート測量のアイコン(ボートに乗っている間・アイを投げた後)。OFF / ICON */
    public static DisplayLevel boatMode = DisplayLevel.ICON;
    /** 測量方法: true = ボート測量 / false = 通常の測量 */
    public static boolean boatMeasure = true;
    /** Ninjabrain Bot で押す補正の回数を、ボート(アイ)のアイコンの上に出す(「投げるタイミング」から分けた。ボート測量のときだけ) */
    public static boolean boatCorrection = true;
    /** 「投げるタイミング」を 2 つに分けた。ボートの角度を登録できているか(ボート測量のときだけ) */
    public static boolean boatAngleCheck = true;
    /** 投げる前に、位置の同期がとれているか(動いている・位置を送っていないと赤) */
    public static boolean boatSyncCheck = true;

    /** ボート(アイ)のアイコンの色で何かを見せるか(ボートの角度・同期のどちらか) */
    public static boolean boatIcon() {
        return (boatMeasure && boatAngleCheck) || boatSyncCheck;
    }

    /** 補正回数を出すか(通常の測量では出さない) */
    public static boolean boatCorrectionShown() {
        return boatMeasure && boatCorrection;
    }
    /** アイが落ちる・割れるまでの秒数(標準 4 秒 = 80 tick) */
    public static int eyeLifetimeSec = 4;
    // アイコンの上に小さく添える数字(「アイコンの数字」を項目ごとに分けた)
    /** 測れるか黄色のときの予測のずれ(px)(ボート測量) */
    public static boolean iconNumBoat = true;
    /** 投げたエンダーアイを、投げた瞬間に同期していたかで色分けして囲む */
    public static boolean eyeSyncOutline = false;
    /** プレイヤーの内部値(3つに分けた): 隠し満腹度 / 消耗度 / 燃焼時間 */
    public static DisplayLevel saturationMode = DisplayLevel.ICON;
    public static DisplayLevel exhaustionMode = DisplayLevel.OFF;
    public static DisplayLevel fireMode = DisplayLevel.OFF;

    /** 内部値のどれかを出しているか */
    public static boolean anyInternals() {
        return saturationMode != DisplayLevel.OFF || exhaustionMode != DisplayLevel.OFF || fireMode != DisplayLevel.OFF;
    }
    /** ダメージを受けた mob の頭の上に残り体力 */
    public static boolean mobHealth = false;
    /** モブの当たり判定の枠・ドラゴンの体力バーの縁で無敵時間を表示 */
    public static boolean mobInvulnerability = true;
    // --- ④⑤
    /** 攻撃のチャージ・クリティカル・届いた距離 */
    public static DisplayLevel attackMode = DisplayLevel.ICON;
    /** ブロック破壊の残り tick */
    public static DisplayLevel breakMode = DisplayLevel.ICON;
    /** 近くのスポナーの状態 */
    public static DisplayLevel spawnerMode = DisplayLevel.ICON;
    /** ピグリンに直接付ける表示(敵対の枠と原因のアイコン)と、交易の表示 */
    public static boolean piglinDisplay = true;
    /** ピグリンの表示の中身: 怒っているときの枠 / 怒っている理由のアイコン / 交易の進行状態 */
    public static boolean piglinAngryBox = true;
    public static boolean piglinAngryIcon = true;
    public static boolean piglinAdmireLine = true;
    /** スポナー探知(preemptive navigation の練習): スポナーを含むサブチャンクが視界に入るか */
    public static boolean silverfishFinder = true;
    /** 64ブロック以内のスポナーを壁越しに枠で囲む */
    public static boolean silverfishBox = false;
    /** 探す種類 */
    public static boolean finderSilverfish = true;
    public static boolean finderBlaze = true;
    public static boolean finderMagma = false;
    public static boolean finderOther = false;
    /** 円グラフ(Shift+F3)を閉じているときもホットバーの左に出す */
    public static boolean finderStrip = false;
    /** 視界内スポナーのアイコン表示。円グラフと通常HUDに共通し、壁越しの枠とは独立。 */
    public static boolean finderOnPie = true;
    /** Independent of the finder master switch; default OFF, including old config files. */
    public static boolean hideAuxOnPie = false;
    public static final java.util.Map<String, Boolean> finderMobTargets = new java.util.concurrent.ConcurrentHashMap<>();
    /** 視界に入っているサブチャンクのチェストの数も出す */
    public static boolean finderChests = false;
    /** prenav基準値の自動測定で使う値(測っている間だけ使う)。0 = まだ決めていない(今のビデオ設定の値から始める) */
    public static int prenavFov = 0;
    public static int prenavRd = 0;
    /** エンティティ表示距離(%) */
    public static int prenavEd = 0;
    /** 最大フレームレート(260 = 無制限) */
    public static int prenavFps = 0;
    /** 測るときの mob の総数(F3 の E: の右の数。0 = 合わせない)。足りない分は見えない豚で埋める */
    public static int prenavMobTotal = 70;
    /** 測定する周数(すべての項目を測定する回数) */
    public static int prenavRounds = 3;

    // --- ミッション。ミッションの中身と進み具合は mcsrpractice/missions.properties
    public static boolean missionHud = true;

    // --- 溶岩・水の見え方。全部「バニラを 100% とした割合」で、初期値 100% = バニラのまま。
    public static boolean fireEnabled = true;
    public static boolean waterEnabled = true;
    public static boolean lavaEnabled = true;

    public static int fireHeightNow() {
        return fireEnabled ? fireHeight : 100;
    }

    public static int waterOpacityNow() {
        return waterEnabled ? waterOpacity : 100;
    }

    public static int waterFogNow() {
        return waterEnabled ? waterFog : 100;
    }

    public static int lavaOpacityNow() {
        return lavaEnabled ? lavaOpacity : 100;
    }

    public static int lavaFogNow() {
        return lavaEnabled ? lavaFog : 100;
    }

    /** 溶岩の表面の濃さ(バニラの何%。0〜100。バニラは不透明なので 100 より上はない) */
    public static int lavaOpacity = 100;
    /** 溶岩の中の霧の濃さ(バニラの何%。0〜200。0 = 霧なし) */
    public static int lavaFog = 100;
    /** 燃えているとき一人称で画面に出る炎の高さ(バニラの何%。0〜100。0 = 出さない) */
    public static int fireHeight = 100;
    /** 水の表面の濃さ(バニラの何%。0〜140。140% でほぼ不透明) */
    public static int waterOpacity = 100;
    /** 水の中の霧の濃さ(バニラの何%。0〜300。0 = 霧なし) */
    public static int waterFog = 100;

    // --- スローモーション。GameSpeed。ON/OFF はキーで切り替えて保存しない
    /** スローモーションのときの速さ(%。25 = ×0.25) */
    public static int slowSpeed = 25;
    /** ゲームスピードを遅くしている間、効果音もその速さでゆっくり鳴らす */
    public static boolean slowSound = true;

    /** 音ごとの音量(SoundVolumes): 鍵 → 0〜99%。100% のものは入れない。保存は sound.volume.<鍵>=% */
    public static final java.util.Map<String, Integer> soundVolumes = new java.util.concurrent.ConcurrentHashMap<>();
    /** 音量の調整を使う(OFF の間はバニラの音量。値は残す) */
    public static boolean soundVolumesEnabled = true;

    /** HUD の配置: 表示の id → 初期位置からのずれ {dx, dy}(HudLayout)。保存は hud.<id>=dx,dy */
    public static final java.util.Map<String, int[]> hudOffsets = new java.util.HashMap<>();
    /** One cycle の判定: 今ベッド・アンカーを爆破したらドラゴンに何ダメージ入るかの波と、爆破したときの判定 */
    public static boolean damageWave = true;
    /** 爆破ダメージの波: 一番強い瞬間を音符ブロックの音で知らせる */
    public static boolean damageWaveSound = false;
    /** 無敵時間の最初の10tick、ハートとドラゴンの体力バーの中身を色で塗る */
    public static boolean invulTint = true;
    /** 無敵時間の色(水色) */
    public static final int INVUL_COLOR = 0xFF30D8FF;

    // --- 記録・ルート
    /** シングルプレイの試行を .minecraft/mcsrpractice/runs/ に記録する */
    public static boolean recordRuns = true;
    /** このmodの表示の言語(ja_jp / en_us。。auto = まだ選んでいない: ゲームの言語に合わせる) */
    public static String modLanguage = "auto";
    /** ルート(自分の通った道の線) */
    public static boolean routeShow = true;
    public static dev.acedia.mcsrpractice.record.RouteRenderer.When routeWhen = dev.acedia.mcsrpractice.record.RouteRenderer.When.SPECTATOR;
    /** エンダーパールで移動した部分も線でつなぐ */
    public static boolean routePearl = false;

    // --- ⑦クイックセーブ・ロード
    public static boolean quickSaveEnabled = true;
    /** セーブするエンティティ・ブロックエンティティの範囲(水平の半径、ブロック) */
    public static boolean qsEntities = true;
    public static boolean qsBlocks = true;
    /** ロードしたとき SpeedRunIGT のタイマー(IGT・RTA)もセーブした時の値に戻す */
    public static boolean qsRestoreIgt = false;
    /** 別のディメンションも戻す: 読み込まれているチャンクのエンティティ・ブロックエンティティと、ブロックの変更 */
    public static boolean qsOtherDims = false;

    /** Ninjabrain の設定に合わせる値 */
    public static int nbResolutionHeight = 16384;
    public static double nbBoatStd = 0.0007D;
    /** Ninjabrain Bot の標準偏差(ボート測量でないとき。要塞の特定率の計算用) */
    public static double nbStd = 0.03D;
    /** 要塞の特定率(Boat Ninja) */
    public static boolean eyeCertainty = true;
    public static double nbBoatErrorLimit = 0.03D;

    /** ばらつき計算のサンプル数 */
    public static int dispersionSamples = 32;
    /** 予測を打ち切るtick数 */
    public static int maxSimTicks = 400;
    /** 発射ごとの記録を .minecraft/mcsrpractice/trajectory_log.csv に書くか */
    public static boolean csvLog = true;

    /** シード選別は明示的にONにした新規ワールドだけに適用する。 */
    /** 探して遊ぶで作るワールドの難易度 0=ピースフル 1=イージー 2=ノーマル 3=ハード(Atum の初期値に合わせてイージー) */
    public static int seedPlayDifficulty = 1;
    public static int seedPickerThreads = Math.max(1, Runtime.getRuntime().availableProcessors() / 2); // 半分
    /** シードの確認で同時に作るワールドの数の上限と、選んだ数。実際の数は CPU スレッド数を超えない(seedWorlds) */
    public static final int SEED_WORLDS_MAX = 8;
    public static int seedPickerWorlds = 4;

    /** 探索に使う CPU スレッド数 */
    public static int seedThreads() {
        return Math.max(1, Math.min(seedPickerThreads, Runtime.getRuntime().availableProcessors()));
    }

    /** シードの確認で同時に作るワールドの数 */
    public static int seedWorlds() {
        return Math.max(1, Math.min(Math.min(seedPickerWorlds, SEED_WORLDS_MAX), seedThreads()));
    }
    public static int seedPickerLimit = 100000;
    /** 探すシードの並びの乱数種。0 なら初めて探すときに PC ごとの乱数にして保存する(SeedPicker.ensureRandomSeed) */
    public static long seedPickerRandomSeed = 0L;

    private PracticeConfig() {
    }

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("mcsrpractice.properties");
    }

    public static void load() {
        Path f = file();
        if (!Files.exists(f)) {
            save();
            return;
        }
        Properties p = new Properties();
        try (InputStream in = Files.newInputStream(f)) {
            p.load(in);
        } catch (Exception e) {
            McsrPracticeClient.LOGGER.warn("Failed to read config, using defaults", e);
            return;
        }
        seedPlayDifficulty = intProp(p, "seedpicker.difficulty", seedPlayDifficulty, 0, 3);
        seedPickerThreads = intProp(p, "seedpicker.threads", seedPickerThreads, 1, 64);
        seedPickerWorlds = intProp(p, "seedpicker.worlds", seedPickerWorlds, 1, SEED_WORLDS_MAX);
        seedPickerLimit = intProp(p, "seedpicker.limit", seedPickerLimit, 1, Integer.MAX_VALUE);
        try { seedPickerRandomSeed = Long.parseLong(p.getProperty("seedpicker.randomSeed", "0").trim()); }
        catch (NumberFormatException e) { seedPickerRandomSeed = 0L; }
        trajectory = !"OFF".equals(get(p, "mode", "NORMAL"));
        trajLine = bool(p, "line", true);
        trajPanel = bool(p, "panel", false);
        dispersion = Boolean.parseBoolean(get(p, "dispersion", String.valueOf(dispersion)));
        dispersionSamples = trajIntProp(p, "dispersionSamples", dispersionSamples, 4, 256);
        maxSimTicks = trajIntProp(p, "maxSimTicks", maxSimTicks, 20, 2000);
        csvLog = Boolean.parseBoolean(get(p, "csvLog", String.valueOf(csvLog)));
        showDistance = bool(p, "showDistance", showDistance);
        showConfirmed = bool(p, "showConfirmed", showConfirmed);
        highlightEntity = bool(p, "highlightEntity", highlightEntity);
        seeThroughWalls = bool(p, "seeThroughWalls", seeThroughWalls);
        showPearlTeleport = bool(p, "pearlTeleport", showPearlTeleport);
        enableHang = bool(p, "pearlHang", enableHang);
        enablePearl = bool(p, "enable.pearl", enablePearl);
        enableSnowball = bool(p, "enable.snowball", enableSnowball);
        enableEgg = bool(p, "enable.egg", enableEgg);
        enableXpBottle = bool(p, "enable.xpBottle", enableXpBottle);
        enablePotion = bool(p, "enable.potion", enablePotion);
        enableBow = bool(p, "enable.bow", enableBow);
        enableCrossbow = bool(p, "enable.crossbow", enableCrossbow);
        enableTrident = bool(p, "enable.trident", enableTrident);
        enableFishingRod = bool(p, "enable.fishingRod", enableFishingRod);
        ghostBlocks = Boolean.parseBoolean(p.getProperty("state.ghostBlocks", String.valueOf(ghostBlocks)));
        ghostItems = Boolean.parseBoolean(p.getProperty("state.ghostItems", String.valueOf(ghostItems)));
        preciseAngle = Boolean.parseBoolean(p.getProperty("state.preciseAngle", String.valueOf(preciseAngle)));
        angleDigits = intProp(p, "state.angleDigits", angleDigits, 1, 10);
        boatMode = DisplayLevel.parse(p.getProperty("state.boatMode"), boatMode);
        eyeSyncOutline = false;
        saturationMode = DisplayLevel.parse(p.getProperty("state.saturationMode"), saturationMode);
        exhaustionMode = DisplayLevel.parse(p.getProperty("state.exhaustionMode"), exhaustionMode);
        fireMode = DisplayLevel.parse(p.getProperty("state.fireMode"), fireMode);
        eyeLifetimeSec = intProp(p, "state.eyeLifetimeSec", eyeLifetimeSec, 4, 20);
        boatMeasure = Boolean.parseBoolean(p.getProperty("ninjabrain.boatMeasure", String.valueOf(boatMeasure)));
        boatCorrection = Boolean.parseBoolean(p.getProperty("state.boatCorrection", String.valueOf(boatCorrection)));
        boolean timingOn = boatMode != DisplayLevel.OFF;
        boatAngleCheck = Boolean.parseBoolean(p.getProperty("state.boatAngleCheck", String.valueOf(timingOn)));
        boatSyncCheck = Boolean.parseBoolean(p.getProperty("state.boatSyncCheck", String.valueOf(timingOn)));
        attackMode = DisplayLevel.parse(p.getProperty("analysis.attackMode"), attackMode);
        breakMode = DisplayLevel.parse(p.getProperty("analysis.breakMode"), breakMode);
        spawnerMode = DisplayLevel.parse(p.getProperty("analysis.spawnerMode"), spawnerMode);
        piglinDisplay = Boolean.parseBoolean(p.getProperty("analysis.piglinDisplay", String.valueOf(piglinDisplay)));
        piglinAngryBox = Boolean.parseBoolean(p.getProperty("analysis.piglin.angryBox", String.valueOf(piglinAngryBox)));
        piglinAngryIcon = Boolean.parseBoolean(p.getProperty("analysis.piglin.angryIcon", String.valueOf(piglinAngryIcon)));
        piglinAdmireLine = Boolean.parseBoolean(p.getProperty("analysis.piglin.admireLine", String.valueOf(piglinAdmireLine)));
        silverfishFinder = Boolean.parseBoolean(p.getProperty("analysis.silverfishFinder", String.valueOf(silverfishFinder)));
        silverfishBox = Boolean.parseBoolean(p.getProperty("analysis.silverfishBox", String.valueOf(silverfishBox)));
        loadFinderTargets(p);
        finderOnPie = Boolean.parseBoolean(p.getProperty("finder.onPie", "true"));
        hideAuxOnPie = Boolean.parseBoolean(p.getProperty("display.hideAuxOnPie", "false"));
        finderStrip = Boolean.parseBoolean(p.getProperty("finder.strip", String.valueOf(finderStrip)));
        finderChests = Boolean.parseBoolean(p.getProperty("finder.chests", String.valueOf(finderChests)));
        prenavFov = intProp(p, "prenav.fov", prenavFov, 0, 110);
        prenavRd = intProp(p, "prenav.renderDistance", prenavRd, 0, 32);
        prenavEd = intProp(p, "prenav.entityDistance", prenavEd, 0, 500);
        prenavFps = intProp(p, "prenav.maxFps", prenavFps, 0, 260);
        prenavMobTotal = intProp(p, "prenav.mobTotal", prenavMobTotal, 0, 200);
        prenavRounds = intProp(p, "prenav.rounds", prenavRounds, 1, 10);
        missionHud = Boolean.parseBoolean(p.getProperty("mission.hud", String.valueOf(missionHud)));
        lavaOpacity = intProp(p, "lava.opacityPct", lavaOpacity, 0, 100);
        lavaFog = intProp(p, "lava.fogPct", lavaFog, 0, 100);
        waterOpacity = intProp(p, "water.opacityPct", waterOpacity, 0, 100);
        fireHeight = intProp(p, "fire.heightPct", fireHeight, 0, 100);
        waterFog = intProp(p, "water.fogPct", waterFog, 0, 100);
        fireEnabled = Boolean.parseBoolean(p.getProperty("fire.enabled", "true"));
        waterEnabled = Boolean.parseBoolean(p.getProperty("water.enabled", "true"));
        lavaEnabled = Boolean.parseBoolean(p.getProperty("lava.enabled", "true"));
        slowSpeed = intProp(p, "slow.speed", slowSpeed, 5, 100);
        slowSound = bool(p, "slow.sound", slowSound);
        damageWave = Boolean.parseBoolean(p.getProperty("onecycle.wave", String.valueOf(damageWave)));
        damageWaveSound = Boolean.parseBoolean(p.getProperty("onecycle.waveSound", String.valueOf(damageWaveSound)));
        soundVolumes.clear();
        hudOffsets.clear();
        for (String key : p.stringPropertyNames()) {
            if (key.startsWith("sound.volume.")) {
                try {
                    int v = Math.max(0, Integer.parseInt(p.getProperty(key).trim()));
                    if (v < 100) {
                        soundVolumes.put(key.substring("sound.volume.".length()), v);
                    }
                } catch (RuntimeException ignored) {
                    // 読めない行は 100% のまま
                }
            }
            if (key.startsWith("hud.")) {
                try {
                    String[] xy = p.getProperty(key).split(",");
                    hudOffsets.put(key.substring(4), new int[]{Integer.parseInt(xy[0].trim()), Integer.parseInt(xy[1].trim())});
                } catch (RuntimeException ignored) {
                    // 読めない行は初期位置のまま
                }
            }
        }
        invulTint = Boolean.parseBoolean(p.getProperty("invul.tint", String.valueOf(invulTint)));
        soundVolumesEnabled = Boolean.parseBoolean(p.getProperty("sound.enabled", String.valueOf(soundVolumesEnabled)));
        recordRuns = Boolean.parseBoolean(p.getProperty("record.enabled", String.valueOf(recordRuns)));
        quickSaveEnabled = Boolean.parseBoolean(p.getProperty("quicksave.enabled", String.valueOf(quickSaveEnabled)));
        qsEntities = Boolean.parseBoolean(p.getProperty("quicksave.entities", String.valueOf(qsEntities)));
        qsBlocks = Boolean.parseBoolean(p.getProperty("quicksave.blocks", String.valueOf(qsBlocks)));
        qsRestoreIgt = Boolean.parseBoolean(p.getProperty("quicksave.restoreIgt", String.valueOf(qsRestoreIgt)));
        qsOtherDims = Boolean.parseBoolean(p.getProperty("quicksave.otherDimensions", String.valueOf(qsOtherDims)));
        // 前の「ルート」(OFF / 今の試行 / 比較 / 比較+ゴースト)は、OFF だけ引き継ぐ
        routeShow = Boolean.parseBoolean(p.getProperty("route.show", String.valueOf(!"OFF".equals(p.getProperty("record.routeMode")))));
        for (dev.acedia.mcsrpractice.record.RouteRenderer.When w : dev.acedia.mcsrpractice.record.RouteRenderer.When.values()) {
            if (w.name().equals(p.getProperty("route.when"))) {
                routeWhen = w;
            }
        }
        routePearl = Boolean.parseBoolean(p.getProperty("route.pearl", String.valueOf(routePearl)));
        modLanguage = p.getProperty("language", modLanguage);
        iconNumBoat = Boolean.parseBoolean(p.getProperty("state.iconNum.boat", String.valueOf(iconNumBoat)));
        mobHealth = Boolean.parseBoolean(p.getProperty("state.mobHealth", String.valueOf(mobHealth)));
        mobInvulnerability = Boolean.parseBoolean(p.getProperty("state.mobInvulnerability", String.valueOf(mobInvulnerability)));
        nbResolutionHeight = (int) doubleProp(p, "ninjabrain.resolutionHeight", nbResolutionHeight, 1, 16384);
        nbBoatStd = doubleProp(p, "ninjabrain.boatStd", nbBoatStd, 1.0E-4D, 1.0E-3D); // 設定画面の選択肢(0.0001〜0.001)に合わせる
        nbStd = doubleProp(p, "ninjabrain.std", nbStd, 1.0E-4D, 1.0D);
        eyeCertainty = Boolean.parseBoolean(p.getProperty("state.eyeCertainty", String.valueOf(eyeCertainty)));
        nbBoatErrorLimit = doubleProp(p, "ninjabrain.boatErrorLimit", nbBoatErrorLimit, 0.0D, 1.0D);
    }

    private static double doubleProp(Properties p, String key, double def, double min, double max) {
        try {
            return Math.max(min, Math.min(max, Double.parseDouble(p.getProperty(key, String.valueOf(def)).trim())));
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private static boolean bool(Properties p, String key, boolean def) {
        return Boolean.parseBoolean(get(p, key, String.valueOf(def)));
    }

    public static void save() {
        if (dev.acedia.mcsrpractice.prenav.PrenavCalibration.isActive()) {
            // prenav基準値の自動測定中は設定を一時的に全部 OFF にしているので、それをファイルに書かない
            return;
        }
        Properties p = new Properties();
        p.setProperty("seedpicker.difficulty", String.valueOf(seedPlayDifficulty));
        p.setProperty("seedpicker.threads", String.valueOf(seedPickerThreads));
        p.setProperty("seedpicker.worlds", String.valueOf(seedPickerWorlds));
        p.setProperty("seedpicker.limit", String.valueOf(seedPickerLimit));
        p.setProperty("seedpicker.randomSeed", String.valueOf(seedPickerRandomSeed));
        p.setProperty("trajectory.mode", trajectory ? "NORMAL" : "OFF");
        p.setProperty("trajectory.dispersion", String.valueOf(dispersion));
        p.setProperty("trajectory.dispersionSamples", String.valueOf(dispersionSamples));
        p.setProperty("trajectory.maxSimTicks", String.valueOf(maxSimTicks));
        p.setProperty("trajectory.csvLog", String.valueOf(csvLog));
        p.setProperty("trajectory.showDistance", String.valueOf(showDistance));
        p.setProperty("trajectory.showConfirmed", String.valueOf(showConfirmed));
        p.setProperty("trajectory.highlightEntity", String.valueOf(highlightEntity));
        p.setProperty("trajectory.seeThroughWalls", String.valueOf(seeThroughWalls));
        p.setProperty("trajectory.line", String.valueOf(trajLine));
        p.setProperty("trajectory.panel", String.valueOf(trajPanel));
        p.setProperty("trajectory.pearlTeleport", String.valueOf(showPearlTeleport));
        p.setProperty("trajectory.pearlHang", String.valueOf(enableHang));
        p.setProperty("trajectory.enable.pearl", String.valueOf(enablePearl));
        p.setProperty("trajectory.enable.snowball", String.valueOf(enableSnowball));
        p.setProperty("trajectory.enable.egg", String.valueOf(enableEgg));
        p.setProperty("trajectory.enable.xpBottle", String.valueOf(enableXpBottle));
        p.setProperty("trajectory.enable.potion", String.valueOf(enablePotion));
        p.setProperty("trajectory.enable.bow", String.valueOf(enableBow));
        p.setProperty("trajectory.enable.crossbow", String.valueOf(enableCrossbow));
        p.setProperty("trajectory.enable.trident", String.valueOf(enableTrident));
        p.setProperty("trajectory.enable.fishingRod", String.valueOf(enableFishingRod));
        p.setProperty("state.ghostBlocks", String.valueOf(ghostBlocks));
        p.setProperty("state.ghostItems", String.valueOf(ghostItems));
        p.setProperty("state.preciseAngle", String.valueOf(preciseAngle));
        p.setProperty("state.angleDigits", String.valueOf(angleDigits));
        p.setProperty("state.boatMode", boatMode.name());
        p.setProperty("state.eyeSyncOutline", String.valueOf(eyeSyncOutline));
        p.setProperty("state.saturationMode", saturationMode.name());
        p.setProperty("state.exhaustionMode", exhaustionMode.name());
        p.setProperty("state.fireMode", fireMode.name());
        p.setProperty("state.eyeLifetimeSec", String.valueOf(eyeLifetimeSec));
        p.setProperty("ninjabrain.boatMeasure", String.valueOf(boatMeasure));
        p.setProperty("state.boatCorrection", String.valueOf(boatCorrection));
        p.setProperty("state.boatAngleCheck", String.valueOf(boatAngleCheck));
        p.setProperty("state.boatSyncCheck", String.valueOf(boatSyncCheck));
        p.setProperty("analysis.attackMode", attackMode.name());
        p.setProperty("analysis.breakMode", breakMode.name());
        p.setProperty("analysis.spawnerMode", spawnerMode.name());
        p.setProperty("analysis.piglinDisplay", String.valueOf(piglinDisplay));
        p.setProperty("analysis.piglin.angryBox", String.valueOf(piglinAngryBox));
        p.setProperty("analysis.piglin.angryIcon", String.valueOf(piglinAngryIcon));
        p.setProperty("analysis.piglin.admireLine", String.valueOf(piglinAdmireLine));
        p.setProperty("analysis.silverfishFinder", String.valueOf(silverfishFinder));
        p.setProperty("analysis.silverfishBox", String.valueOf(silverfishBox));
        saveFinderTargets(p);
        p.setProperty("finder.onPie", String.valueOf(finderOnPie));
        p.setProperty("display.hideAuxOnPie", String.valueOf(hideAuxOnPie));
        p.setProperty("finder.strip", String.valueOf(finderStrip));
        p.setProperty("finder.chests", String.valueOf(finderChests));
        p.setProperty("prenav.fov", String.valueOf(prenavFov));
        p.setProperty("prenav.renderDistance", String.valueOf(prenavRd));
        p.setProperty("prenav.entityDistance", String.valueOf(prenavEd));
        p.setProperty("prenav.maxFps", String.valueOf(prenavFps));
        p.setProperty("prenav.mobTotal", String.valueOf(prenavMobTotal));
        p.setProperty("prenav.rounds", String.valueOf(prenavRounds));
        p.setProperty("mission.hud", String.valueOf(missionHud));
        p.setProperty("lava.opacityPct", String.valueOf(lavaOpacity));
        p.setProperty("lava.fogPct", String.valueOf(lavaFog));
        p.setProperty("water.opacityPct", String.valueOf(waterOpacity));
        p.setProperty("fire.heightPct", String.valueOf(fireHeight));
        p.setProperty("water.fogPct", String.valueOf(waterFog));
        p.setProperty("fire.enabled", String.valueOf(fireEnabled));
        p.setProperty("water.enabled", String.valueOf(waterEnabled));
        p.setProperty("lava.enabled", String.valueOf(lavaEnabled));
        p.setProperty("slow.speed", String.valueOf(slowSpeed));
        p.setProperty("slow.sound", String.valueOf(slowSound));
        p.setProperty("onecycle.wave", String.valueOf(damageWave));
        p.setProperty("onecycle.waveSound", String.valueOf(damageWaveSound));
        for (java.util.Map.Entry<String, Integer> en : soundVolumes.entrySet()) {
            p.setProperty("sound.volume." + en.getKey(), String.valueOf(en.getValue()));
        }
        for (java.util.Map.Entry<String, int[]> en : hudOffsets.entrySet()) {
            p.setProperty("hud." + en.getKey(), en.getValue()[0] + "," + en.getValue()[1]);
        }
        p.setProperty("invul.tint", String.valueOf(invulTint));
        p.setProperty("sound.enabled", String.valueOf(soundVolumesEnabled));
        p.setProperty("record.enabled", String.valueOf(recordRuns));
        p.setProperty("quicksave.enabled", String.valueOf(quickSaveEnabled));
        p.setProperty("quicksave.entities", String.valueOf(qsEntities));
        p.setProperty("quicksave.blocks", String.valueOf(qsBlocks));
        p.setProperty("quicksave.restoreIgt", String.valueOf(qsRestoreIgt));
        p.setProperty("quicksave.otherDimensions", String.valueOf(qsOtherDims));
        p.setProperty("route.show", String.valueOf(routeShow));
        p.setProperty("route.when", routeWhen.name());
        p.setProperty("route.pearl", String.valueOf(routePearl));
        p.setProperty("language", modLanguage);
        p.setProperty("state.iconNum.boat", String.valueOf(iconNumBoat));
        p.setProperty("state.mobHealth", String.valueOf(mobHealth));
        p.setProperty("state.mobInvulnerability", String.valueOf(mobInvulnerability));
        p.setProperty("ninjabrain.resolutionHeight", String.valueOf(nbResolutionHeight));
        p.setProperty("ninjabrain.boatStd", String.valueOf(nbBoatStd));
        p.setProperty("ninjabrain.std", String.valueOf(nbStd));
        p.setProperty("state.eyeCertainty", String.valueOf(eyeCertainty));
        p.setProperty("ninjabrain.boatErrorLimit", String.valueOf(nbBoatErrorLimit));
        try {
            Files.createDirectories(file().getParent());
            try (OutputStream out = Files.newOutputStream(file())) {
                p.store(out, "lightseeker");
            }
        } catch (Exception e) {
            McsrPracticeClient.LOGGER.warn("Failed to save config", e);
        }
    }

    /** Per-mob selection; legacy switches are the default for unconfigured types. */
    public static boolean finderTargetEnabled(String id) {
        if("minecraft:pig".equals(id)||"pig".equals(id))return false;
        Boolean value=finderMobTargets.get(id);
        if(value!=null)return value;
        switch(id) {
            case "minecraft:silverfish": return finderSilverfish;
            case "minecraft:blaze": return finderBlaze;
            case "minecraft:magma_cube": return finderMagma;
            default: return finderOther;
        }
    }
    public static void setFinderTarget(String id, boolean enabled) {
        id=new net.minecraft.util.Identifier(id).toString();
        if(id.equals("minecraft:pig")){finderMobTargets.remove(id);return;}
        finderMobTargets.put(id,enabled);
        switch(id) {
            case "minecraft:silverfish": finderSilverfish=enabled;break;
            case "minecraft:blaze": finderBlaze=enabled;break;
            case "minecraft:magma_cube": finderMagma=enabled;break;
            default: break;
        }
    }
    public static void loadFinderTargets(Properties p) {
        finderSilverfish=Boolean.parseBoolean(p.getProperty("finder.silverfish",String.valueOf(finderSilverfish)));
        finderBlaze=Boolean.parseBoolean(p.getProperty("finder.blaze",String.valueOf(finderBlaze)));
        finderMagma=Boolean.parseBoolean(p.getProperty("finder.magma",String.valueOf(finderMagma)));
        finderOther=Boolean.parseBoolean(p.getProperty("finder.other",String.valueOf(finderOther)));
        finderMobTargets.clear();
        for(String key:p.stringPropertyNames())if(key.startsWith("finder.mob.")) {
            String id=key.substring("finder.mob.".length());
            try {setFinderTarget(id,Boolean.parseBoolean(p.getProperty(key)));}
            catch(RuntimeException ignored){}
        }
    }
    public static void saveFinderTargets(Properties p) {
        p.setProperty("finder.silverfish",String.valueOf(finderSilverfish));
        p.setProperty("finder.blaze",String.valueOf(finderBlaze));
        p.setProperty("finder.magma",String.valueOf(finderMagma));
        p.setProperty("finder.other",String.valueOf(finderOther));
        for(java.util.Map.Entry<String,Boolean> e:finderMobTargets.entrySet())p.setProperty("finder.mob."+e.getKey(),e.getValue().toString());
    }

    /** trajectory.* を読む */
    private static String get(Properties p, String key, String def) {
        return p.getProperty("trajectory." + key, def);
    }

    /** trajectory.* の整数。trajectory 以外の設定には使わない */
    private static int trajIntProp(Properties p, String key, int def, int min, int max) {
        try {
            return Math.max(min, Math.min(max, Integer.parseInt(get(p, key, String.valueOf(def)).trim())));
        } catch (NumberFormatException e) {
            return def;
        }
    }

    /**
     * 書いたときと同じキーをそのまま読む整数(seedpicker.* / prenav.* など)。
     */
    private static int intProp(Properties p, String key, int def, int min, int max) {
        try {
            return Math.max(min, Math.min(max, Integer.parseInt(p.getProperty(key, String.valueOf(def)).trim())));
        } catch (NumberFormatException e) {
            return def;
        }
    }
}
