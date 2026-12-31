package dev.acedia.mcsrpractice.gui.ui;

import dev.acedia.mcsrpractice.Lang;
import dev.acedia.mcsrpractice.KeyBinds;
import dev.acedia.mcsrpractice.config.PracticeConfig;
import dev.acedia.mcsrpractice.config.PracticeConfig.DisplayLevel;
import dev.acedia.mcsrpractice.gui.SettingDocs;
import dev.acedia.mcsrpractice.gui.ui.UiModel.Card;
import dev.acedia.mcsrpractice.gui.ui.UiModel.Chip;
import dev.acedia.mcsrpractice.gui.ui.UiModel.Group;
import dev.acedia.mcsrpractice.gui.ui.UiModel.Row;
import dev.acedia.mcsrpractice.mission.Mission;
import dev.acedia.mcsrpractice.mission.MissionManager;
import dev.acedia.mcsrpractice.record.RouteRenderer;
import dev.acedia.mcsrpractice.record.RunRecorder;
import dev.acedia.mcsrpractice.visual.LavaVision;
import dev.acedia.mcsrpractice.visual.WaterVision;
import dev.acedia.mcsrpractice.speed.GameSpeed;
import dev.acedia.mcsrpractice.sound.SoundVolumes;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.options.KeyBinding;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.potion.PotionUtil;
import net.minecraft.potion.Potions;
import net.minecraft.text.TranslatableText;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * 新しい設定画面に並べる中身。
 * 機能を増やすときは、ここのどこかのカードに行を足すか、カードを1枚足す。
 */
final class Catalog {
    /** ボート測量の標準偏差(0.0001〜0.0010 を 0.0001 刻み) */
    private static final double[] BOAT_STD = {0.0001D, 0.0002D, 0.0003D, 0.0004D, 0.0005D, 0.0006D, 0.0007D, 0.0008D, 0.0009D, 0.001D};
    /** 標準偏差(ボート測量でないとき) */
    private static final double[] NB_STD = {0.005D, 0.01D, 0.02D, 0.03D, 0.04D, 0.05D, 0.1D, 0.15D, 0.2D};
    /** カードのスイッチで OFF にする前の表示の段階(ON に戻すとき使う) */

    private Catalog() {
    }

    static List<Group> build() {
        List<Group> gs = new ArrayList<>();

        gs.add(new Group("Arcsight", "弓やエンパの軌道予測", icon(Items.BOW))
                .add(new Card("traj", "投射物の軌道予測", "投射物の軌道を表示する", icon(Items.BOW))
                        .preview(ProjectilePreviews.overview())
                        .master(() -> PracticeConfig.trajectory, v -> PracticeConfig.trajectory = v)
                        .doc(SettingDocs.MODE)
                        // 線 → 落ちる場所 → 数字 の順に個別の ON/OFF
                        // 小見出し(青い字)にカーソルを合わせても説明欄は変えない(説明は null)
                        .rows(Row.subhead("軌道線", null),
                                Row.toggle("予測の軌道線を表示する", () -> PracticeConfig.trajLine, v -> PracticeConfig.trajLine = v, SettingDocs.TRAJ_LINE).preview(ProjectilePreviews.predicted()),
                                Row.toggle("実際の軌道線を表示する", () -> PracticeConfig.showConfirmed, v -> PracticeConfig.showConfirmed = v, SettingDocs.CONFIRMED).preview(ProjectilePreviews.actual()),
                                Row.toggle("軌道線を壁越しに表示する", () -> PracticeConfig.seeThroughWalls, v -> PracticeConfig.seeThroughWalls = v, SettingDocs.SEE_THROUGH).preview(ProjectilePreviews.throughWalls()),
                                Row.subhead("着弾点", null),
                                Row.toggle("着弾地点の範囲を表示する", () -> PracticeConfig.dispersion, v -> PracticeConfig.dispersion = v, SettingDocs.DISPERSION).preview(ProjectilePreviews.spread()),
                                Row.toggle("命中する対象を表示する", () -> PracticeConfig.highlightEntity, v -> PracticeConfig.highlightEntity = v, SettingDocs.HIGHLIGHT).preview(ProjectilePreviews.entity()),
                                Row.toggle("エンダーパールのテレポート先を表示する", () -> PracticeConfig.showPearlTeleport, v -> PracticeConfig.showPearlTeleport = v, SettingDocs.PEARL_TELEPORT).preview(ProjectilePreviews.teleport()),
                                Row.subhead("数値", null),
                                Row.toggle("飛距離を表示する", () -> PracticeConfig.showDistance, v -> PracticeConfig.showDistance = v, SettingDocs.DISTANCE).preview(Previews.trajectoryDistance()),
                                Row.toggle("詳しい数値を表示する", () -> PracticeConfig.trajPanel, v -> PracticeConfig.trajPanel = v, SettingDocs.TRAJ_PANEL).preview(Previews.trajectoryPanel()),
                                Row.subhead("対象", null),
                                Row.chips(targetChips(), "対象", null)))
                .add(new Card("hang", "パールハングの状態表示", "パールが空中で止まるかを表示する", icon(Items.ENDER_PEARL))
                        .master(() -> PracticeConfig.enableHang, v -> PracticeConfig.enableHang = v)
                        .doc(SettingDocs.HANG)
                        .preview(ProjectilePreviews.hang()))); // 必要な描画距離の目安はいつも出す

        gs.add(new Group("Mob Aura", "残り体力・無敵時間・ピグリン交易", icon(Items.DIAMOND_SWORD))
                .add(new Card("mobhealth", "mobの残り体力の表示", "mobの残り体力を表示する",
                        () -> PotionUtil.setPotion(new ItemStack(Items.POTION), Potions.HEALING))
                        .preview(MobAuraPreviews.health())
                        .master(() -> PracticeConfig.mobHealth, v -> PracticeConfig.mobHealth = v)
                        .doc(SettingDocs.MOB_HEALTH))
                .add(new Card("invul", "無敵時間の表示", "無敵時間中のmobの表示を変更する。", icon(Items.SHIELD))
                        .preview(MobAuraPreviews.invul())
                        .master(() -> PracticeConfig.mobInvulnerability, v -> PracticeConfig.mobInvulnerability = v)
                        .doc(SettingDocs.MOB_INVUL))
                .add(new Card("piglin", "ピグリンと交易", "怒り状態と交易の進行状態を表示する", icon(Items.GOLD_INGOT))
                        .preview(MobAuraPreviews.card())
                        .master(() -> PracticeConfig.piglinDisplay, v -> PracticeConfig.piglinDisplay = v)
                        .doc(SettingDocs.PIGLIN)
                        .rows(Row.toggle("怒り状態の表示", () -> PracticeConfig.piglinAngryBox, v -> PracticeConfig.piglinAngryBox = v,
                                        SettingDocs.PIGLIN_ANGRY_BOX).preview(MobAuraPreviews.chase()),
                                Row.toggle("怒った理由の表示", () -> PracticeConfig.piglinAngryIcon, v -> PracticeConfig.piglinAngryIcon = v,
                                        SettingDocs.PIGLIN_ANGRY_ICON).preview(MobAuraPreviews.reasons()),
                                Row.toggle("交易の進行状態の表示", () -> PracticeConfig.piglinAdmireLine, v -> PracticeConfig.piglinAdmireLine = v,
                                        SettingDocs.PIGLIN_ADMIRE_LINE).preview(MobAuraPreviews.admire()))));

        gs.add(new Group("Spawner ESP", "スポナーの湧きとpreemptive navigation", icon(Items.SPAWNER))
                .add(levelCard("spawner", "スポナーの稼働状態の表示", "スポナーの状態を表示する", Items.SPAWNER, "スポナー",
                        () -> PracticeConfig.spawnerMode, v -> PracticeConfig.spawnerMode = v, SettingDocs.SPAWNER))
                .add(new Card("finder", "preemptive navigation", "スポナーと視界内のチェスト", icon(Items.END_PORTAL_FRAME))
                        .preview(SpawnerPreviews.card())
                        .master(() -> PracticeConfig.silverfishFinder, v -> PracticeConfig.silverfishFinder = v)
                        .doc(SettingDocs.SILVERFISH)
                        .rows(Row.toggle("スポナーを枠で囲んで表示する", () -> PracticeConfig.silverfishBox, v -> PracticeConfig.silverfishBox = v, SettingDocs.SILVERFISH_BOX).preview(SpawnerPreviews.box()),
                                Row.toggle("視界内のスポナーを表示する", () -> PracticeConfig.finderOnPie, v -> PracticeConfig.finderOnPie = v, SettingDocs.FINDER_PIE).preview(SpawnerPreviews.visible()),
                                Row.toggle("視界内のチェストを表示する", () -> PracticeConfig.finderChests, v -> PracticeConfig.finderChests = v, SettingDocs.FINDER_CHESTS).preview(SpawnerPreviews.chests()),
                                Row.toggle("円グラフを閉じている間もアイコンを表示する", () -> PracticeConfig.finderStrip, v -> PracticeConfig.finderStrip = v, SettingDocs.FINDER_STRIP).preview(SpawnerPreviews.strip()),
                                Row.toggle("円グラフを開いている間は他の表示を隠す", () -> PracticeConfig.hideAuxOnPie, v -> PracticeConfig.hideAuxOnPie = v, SettingDocs.PIE_HIDE).independent().preview(SpawnerPreviews.hide()),
                                // 軌道予測の「対象」と同じ、押して切り替えるチップ
                                Row.subhead("対象", null),
                                Row.chips(finderChips(), "対象", null)))
                .add(PrenavUi.card()));

        gs.add(new Group("OmniHUD", "プレイヤー情報の詳細表示", icon(Items.COOKED_BEEF))
                .add(levelCard("saturation", "隠し満腹度の表示", "隠し満腹度を表示する", Items.GOLDEN_CARROT, "隠し満腹度",
                        () -> PracticeConfig.saturationMode, v -> PracticeConfig.saturationMode = v, SettingDocs.SATURATION))
                .add(levelCard("exhaustion", "消耗度の表示", "次に満腹度が減るまでの消耗度を表示する", Items.COOKED_BEEF, "消耗度",
                        () -> PracticeConfig.exhaustionMode, v -> PracticeConfig.exhaustionMode = v, SettingDocs.EXHAUSTION))
                .add(levelCard("burntime", "燃焼時間の表示", "燃えている残り時間を表示する", Items.FIRE_CHARGE, "燃焼時間",
                        () -> PracticeConfig.fireMode, v -> PracticeConfig.fireMode = v, SettingDocs.FIRE,
                        new Row[0])) // 残り時間の数字はいつも出す
                .add(new Card("playerinvul", "無敵時間の表示", "攻撃された後の無敵時間中、ハートの色を変更する", icon(Items.GOLDEN_APPLE))
                        .preview(OmniPreviews.invul())
                        .master(() -> PracticeConfig.invulTint, v -> PracticeConfig.invulTint = v)
                        .doc(SettingDocs.INVUL_COLOR)) // 色は水色だけ
                .add(levelCard("attack", "攻撃の判定の表示", "攻撃のクールダウンと当たり判定を表示する", Items.IRON_SWORD, "攻撃",
                        () -> PracticeConfig.attackMode, v -> PracticeConfig.attackMode = v, SettingDocs.ATTACK))
                .add(levelCard("break", "ブロックの採掘時間の表示", "ブロックを掘り終わるまでの時間を表示する", Items.IRON_PICKAXE, "ブロックの採掘",
                        () -> PracticeConfig.breakMode, v -> PracticeConfig.breakMode = v, SettingDocs.BREAK)));

        // 測量方法(通常 / ボート測量)を最初に選び、ボート測量だけの設定はボート測量のときだけ出す
        gs.add(new Group("Boat Ninja", "エンド要塞の特定支援", icon(Items.OAK_BOAT))
                .add(new Card("measure", "測量方法の設定", "通常の測量かボート測量か・Ninjabrain Bot の設定", icon(Items.COMPARATOR))
                        .doc(SettingDocs.MEASURE_CARD)
                        .rows(Catalog::measureRows))
                // 並びを 同期 → 角度 → 特定率 → 補正回数 に。ボート測量のときだけ使う項目は、通常の測量では項目ごと灰色
                .add(new Card("sync", "同期状態の表示", "位置の同期がとれているかを表示する", icon(Items.IRON_BOOTS))
                        .preview(BoatPreviews.sync())
                        .doc(SettingDocs.SYNC_ICON)
                        .rows(Row.toggle("同期", () -> PracticeConfig.boatSyncCheck, v -> PracticeConfig.boatSyncCheck = v,
                                        SettingDocs.SYNC_ICON)))
                .add(new Card("boatangle", "視点の角度状態の表示", "ボートの角度を登録できているかを表示する", icon(Items.COMPASS))
                        .preview(BoatPreviews.boatAngle())
                        .doc(SettingDocs.BOAT_ANGLE)
                        .when(() -> PracticeConfig.boatMeasure)
                        .rows(Row.toggle("ボートの角度", () -> PracticeConfig.boatAngleCheck,
                                v -> PracticeConfig.boatAngleCheck = v, SettingDocs.BOAT_ANGLE)))
                .add(new Card("eyeprob", "要塞の特定率の表示", "アイを正しく測ったときに要塞を特定できる確率を表示する", icon(Items.ENDER_EYE))
                        .preview(BoatPreviews.certainty())
                        .master(() -> PracticeConfig.eyeCertainty, v -> PracticeConfig.eyeCertainty = v)
                        .doc(SettingDocs.EYE_CERTAINTY))
                .add(new Card("correction", "補正回数", "Ninjabrain Botで押す補正の回数を表示する", icon(Items.STONE_BUTTON))
                        .preview(BoatPreviews.correction())
                        .doc(SettingDocs.BOAT_CORRECTION)
                        .when(() -> PracticeConfig.boatMeasure)
                        .rows(Row.toggle("補正回数", () -> PracticeConfig.boatCorrection, v -> PracticeConfig.boatCorrection = v,
                                SettingDocs.BOAT_CORRECTION)))
                .add(new Card("eyelife", "アイが割れるまでの時間", "アイが落ちる・割れるまでの時間を変更する", icon(Items.BLAZE_POWDER))
                        .preview(BoatPreviews.eyeLife())
                        .master(() -> PracticeConfig.eyeLifetime, v -> PracticeConfig.eyeLifetime = v)
                        .doc(SettingDocs.EYE_LIFETIME)
                        .rows(Row.slider("秒数", () -> PracticeConfig.eyeLifetimeSec, v -> PracticeConfig.eyeLifetimeSec = v,
                                4, 20, 1, v -> Lang.t("%s秒", v), SettingDocs.EYE_LIFETIME)))
                .add(new Card("angle", "精密な角度の表示", "プレイヤーが向いている方向をより正確に表示する", icon(Items.COMPASS))
                        .preview(BoatPreviews.angle())
                        .master(() -> PracticeConfig.preciseAngle, v -> PracticeConfig.preciseAngle = v)
                        .doc(SettingDocs.PRECISE_ANGLE)
                        .rows(Row.slider("小数点以下の桁数", () -> PracticeConfig.angleDigits, v -> PracticeConfig.angleDigits = v, 1, 10, 1,
                                v -> Lang.t("%s桁", v), SettingDocs.ANGLE_DIGITS).preview(BoatPreviews.angle()))));

        gs.add(new Group("SaveQueue", "時間を巻き戻して繰り返しプレイする", icon(Items.ENDER_CHEST))
                .add(new Card("qs", "クイックセーブ&クイックロード", "現在の状態を保存し、キー1つで戻す", icon(Items.ENDER_CHEST))
                        .master(() -> PracticeConfig.quickSaveEnabled, v -> PracticeConfig.quickSaveEnabled = v)
                        .doc(SettingDocs.QUICK_SAVE)
                        .preview(QuickSavePreviews.card())
                        .rows(Row.toggle("ブロックを戻す", () -> PracticeConfig.qsBlocks, v -> PracticeConfig.qsBlocks = v, SettingDocs.QS_BLOCKS),
                                Row.toggle("エンティティを戻す", () -> PracticeConfig.qsEntities, v -> PracticeConfig.qsEntities = v, SettingDocs.QS_ENTITIES),
                                Row.toggle("別のディメンションも戻す", () -> PracticeConfig.qsOtherDims, v -> PracticeConfig.qsOtherDims = v, SettingDocs.QS_OTHER_DIMS),
                                Row.toggle("IGTのタイマーを戻す", () -> PracticeConfig.qsRestoreIgt, v -> PracticeConfig.qsRestoreIgt = v, SettingDocs.QS_IGT))));

        Card mission = new Card("mission", "練習の目標", "区間と達成の条件を決めて挑戦する", icon(Items.ENCHANTING_TABLE))
                .master(() -> MissionManager.INSTANCE.mission().active, v -> {
                    MissionManager.INSTANCE.mission().active = v;
                    MissionManager.INSTANCE.changed(false);
                    if (v) {
                        MissionManager.INSTANCE.sound(net.minecraft.sound.SoundEvents.BLOCK_RESPAWN_ANCHOR_CHARGE);
                    }
                })
                .doc(SettingDocs.MISSION)
                .rows(Catalog::missionRows);
        mission.mission = true;
        mission.preview = Previews.mission();
        gs.add(new Group("Tweakego", "便利機能詰め合わせ", icon(Items.BEACON))
                .add(new Card("ghostitem", "ゴーストアイテム", "見た目と実際が違うアイテムを紫の枠で表示する", icon(Items.CHEST))
                        .preview(PreviewAnims.ghostItem())
                        .master(() -> PracticeConfig.ghostItems, v -> PracticeConfig.ghostItems = v)
                        .doc(SettingDocs.GHOST_ITEM))
                .add(new Card("ghost", "ゴーストブロック", "ゴーストブロックを紫の枠で表示する", icon(Items.GLASS))
                        .preview(PreviewAnims.ghost())
                        .master(() -> PracticeConfig.ghostBlocks, v -> PracticeConfig.ghostBlocks = v)
                        .doc(SettingDocs.GHOST))
                .add(new Card("wave", "One Cycleの判定", "ベッド爆破のタイミングを表示する", icon(Items.RED_BED))
                        .preview(Previews.wave())
                        .master(() -> PracticeConfig.damageWave, v -> PracticeConfig.damageWave = v)
                        .doc(SettingDocs.DAMAGE_WAVE)
                        .rows(Row.toggle("音符ブロックの音で知らせる", () -> PracticeConfig.damageWaveSound,
                                        v -> PracticeConfig.damageWaveSound = v, SettingDocs.DAMAGE_WAVE_SOUND).preview(Previews.wave())))
                .add(new Card("fire", "炎の高さ", "", icon(Items.FLINT_AND_STEEL))
                        .preview(PreviewAnims.fireHeight())
                        .master(() -> PracticeConfig.fireEnabled, v -> PracticeConfig.fireEnabled = v)
                        .doc(SettingDocs.FIRE_HEIGHT)
                        .rows(Row.slider("炎の高さ", () -> PracticeConfig.fireHeight, v -> PracticeConfig.fireHeight = v, 0, 100, 1,
                                v -> v + "%", SettingDocs.FIRE_HEIGHT_PCT).mark(100)))
                .add(new Card("water", "水の透明度", "", icon(Items.WATER_BUCKET))
                        .doc(SettingDocs.WATER)
                        .preview(PreviewAnims.water())
                        .master(() -> PracticeConfig.waterEnabled, v -> {
                            PracticeConfig.waterEnabled = v;
                            WaterVision.refresh();
                        })
                        .rows(Row.slider("水の濃さ", () -> PracticeConfig.waterOpacity, v -> PracticeConfig.waterOpacity = v, 0, 100, 1,
                                                v -> v + "%", SettingDocs.WATER_OPACITY).mark(100).after(WaterVision::refresh),
                                Row.slider("水の中の霧", () -> PracticeConfig.waterFog, v -> PracticeConfig.waterFog = v, 0, 100, 1,
                                        v -> v + "%", SettingDocs.WATER_FOG).mark(100)))
                .add(new Card("lava", "溶岩の透明度", "", icon(Items.LAVA_BUCKET))
                        .doc(SettingDocs.LAVA)
                        .preview(PreviewAnims.lava())
                        .master(() -> PracticeConfig.lavaEnabled, v -> {
                            PracticeConfig.lavaEnabled = v;
                            LavaVision.refresh();
                        })
                        .rows(Row.slider("溶岩の濃さ", () -> PracticeConfig.lavaOpacity, v -> PracticeConfig.lavaOpacity = v, 0, 100, 1,
                                                v -> v + "%", SettingDocs.LAVA_OPACITY).mark(100).after(LavaVision::refresh),
                                Row.slider("溶岩の中の霧", () -> PracticeConfig.lavaFog, v -> PracticeConfig.lavaFog = v, 0, 100, 1,
                                        v -> v + "%", SettingDocs.LAVA_FOG).mark(100)))
                .add(new Card("slow", "ゲームスピードの変更", "", icon(Items.CLOCK))
                        .preview(GameSpeedPreview.preview())
                        .master(() -> GameSpeed.slow, v -> GameSpeed.slow = v)
                        .doc(SettingDocs.SLOW)
                        .rows(Row.slider("速さ", () -> PracticeConfig.slowSpeed, v -> PracticeConfig.slowSpeed = v, 5, 100, 5,
                                        v -> v + "%(×" + GameSpeed.label(v) + ")", SettingDocs.SLOW_SPEED),
                                Row.toggle("効果音もスロー再生にする", () -> PracticeConfig.slowSound, v -> PracticeConfig.slowSound = v,
                                        SettingDocs.SLOW_SOUND)))
                .add(new Card("sound", "音量の調整", "", icon(Items.NOTE_BLOCK))
                        .master(() -> PracticeConfig.soundVolumesEnabled, v -> PracticeConfig.soundVolumesEnabled = v)
                        .doc(SettingDocs.SOUND)
                        .rows(Catalog::soundRows)));

        Card keys = new Card("keys", "キー設定", "各機能のキーを割り当てる", icon(Items.LEVER)).doc(SettingDocs.KEYS);
        keys.rows(() -> {
            List<Row> rs = new ArrayList<>();
            // 大項目ごとに見出しを付けて並べる
            String[] groups = KeyBinds.groups();
            for (int i = 0; i < groups.length; i++) {
                rs.add(Row.subhead(groups[i], null).rule());
                for (KeyBinding k : KeyBinds.group(i)) {
                    rs.add(Row.key(k, "  " + Lang.keyName(k.getTranslationKey()), SettingDocs.key(k.getTranslationKey())));
                }
            }
            return rs;
        });
        gs.add(SeedPickerUi.group());
        gs.add(new Group("Pacemaker", "練習の目標設定", icon(Items.CLOCK))
                .add(mission)
                .add(new Card("route", "移動ルートの表示", "通った道を線で表示する", icon(Items.MAP))
                        .master(() -> PracticeConfig.routeShow, v -> PracticeConfig.routeShow = v)
                        .doc(SettingDocs.ROUTE).preview(LavaRoutePreview.preview())
                        .rows(Row.choice("表示するタイミング", RouteRenderer.When.values(), w -> w.label, () -> PracticeConfig.routeWhen,
                                        v -> PracticeConfig.routeWhen = v, SettingDocs.ROUTE_WHEN).arrows().preview(LavaRoutePreview.preview()), // 左右の矢印で選ぶ
                                Row.toggle("エンダーパールの軌道", () -> PracticeConfig.routePearl, v -> PracticeConfig.routePearl = v,
                                        SettingDocs.ROUTE_PEARL).preview(LavaRoutePreview.preview())))
                .add(new Card("practicelog", "練習の記録", "完走したランの区間タイムと記録", icon(Items.KNOWLEDGE_BOOK))
                        .master(() -> PracticeConfig.recordRuns, v -> PracticeConfig.recordRuns = v)
                        .doc(SettingDocs.PRACTICE_LOG)
                        .rows(PracticeLog.row())));

        final String[] langCodes = {"ja_jp", "en_us"};
        Card language = new Card("language", "言語", "", icon(Items.BOOK)).doc(SettingDocs.LANGUAGE)
                .rows(Row.choice("言語", new String[]{"日本語", "English"}, () -> Lang.japanese() ? 0 : 1, i -> {
                            PracticeConfig.modLanguage = langCodes[i];
                            PracticeUi.rebuild();
                        }, SettingDocs.LANGUAGE).arrows());
        gs.add(new Group("Controls", "キーの割り当てと言語の設定", icon(Items.LEVER)).add(language).add(keys));
        return gs;
    }

    // ------------------------------------------------------------ 目標

    /** 音量の調整: 見出しごとに音のスライダー。説明欄にはその音のファイル */
    private static List<Row> soundRows() {
        List<Row> rs = new ArrayList<>();
        for (SoundVolumes.Category c : SoundVolumes.CATEGORIES) {
            rs.add(Row.subhead(c.name, SettingDocs.SOUND));
            for (String[] snd : c.sounds) {
                String key = snd[0];
                rs.add(Row.slider(snd[1], () -> SoundVolumes.get(key), v -> SoundVolumes.set(key, v), 0, 100, 5,
                        v -> v + "%", Lang.t(SettingDocs.SOUND) + "\n§7" + snd[2].replaceAll("\\((\\d+)個\\)", Lang.t("(%s個)", "$1"))).mark(100).after(() -> SoundVolumes.play(snd[3])));
            }
        }
        return rs;
    }

    /**
     * 目標の行: 画面で直すのは下書き(MissionManager.draft)。「目標を設定する」を押して初めて数える目標になる。
     */
    private static List<Row> missionRows() {
        final MissionManager mm = MissionManager.INSTANCE;
        final Mission m = mm.draft();
        List<Row> rs = new ArrayList<>();
        rs.add(Row.header("区間"));
        rs.add(eventChoice("開始", true, m));
        rs.add(eventChoice("ゴール", false, m));
        rs.add(Row.header("成功条件"));
        rs.add(Row.toggle("成功率", () -> m.useOfN, v -> m.useOfN = v, SettingDocs.MISSION_MODE));
        rs.add(Row.slider("  直近", () -> m.ofN, v -> {
            m.ofN = v;
            m.ofNeed = Math.min(m.ofNeed, v);
        }, 1, Mission.OF_N_MAX, 1, v -> Lang.t("%s回中", v), SettingDocs.MISSION_MODE).when(() -> m.useOfN));
        rs.add(Row.slider("  成功", () -> m.ofNeed, v -> m.ofNeed = Math.min(v, m.ofN), 1, Mission.OF_N_MAX, 1, v -> Lang.t("%s回以上", v),
                SettingDocs.MISSION_MODE).when(() -> m.useOfN));
        rs.add(Row.toggle("平均タイム", () -> m.useAvg, v -> m.useAvg = v, SettingDocs.MISSION_MODE));
        rs.add(Row.slider("  回数", () -> m.avgN, v -> m.avgN = v, 1, Mission.AVG_N_MAX, 1, v -> Lang.t("直近%s回", v), SettingDocs.MISSION_MODE)
                .when(() -> m.useAvg));
        rs.add(Row.slider("  タイム", () -> m.avgSec, v -> m.avgSec = v, 5, 30 * 60, 5, v -> Lang.t("%s以下", Mission.time(v * 20)),
                SettingDocs.MISSION_MODE).when(() -> m.useAvg));
        rs.add(Row.header("失敗条件"));
        rs.add(Row.toggle("死亡", () -> m.noDeath, v -> m.noDeath = v, SettingDocs.MISSION_DEATH));
        rs.add(Row.toggle("ワールドリセット", () -> m.resetFails, v -> m.resetFails = v, SettingDocs.MISSION_RESET_FAIL));
        rs.add(Row.toggle("制限時間", () -> m.useLimit, v -> m.useLimit = v, SettingDocs.MISSION_LIMIT));
        rs.add(Row.slider("  タイム", () -> m.limitSec, v -> m.limitSec = v, 15, 30 * 60, 15, v -> Mission.time(v * 20),
                SettingDocs.MISSION_LIMIT).when(() -> m.useLimit));

        rs.add(Row.header("表示"));
        rs.add(Row.toggle("進捗を表示する", () -> PracticeConfig.missionHud, v -> PracticeConfig.missionHud = v, SettingDocs.MISSION_HUD));
        rs.add(Row.button("記録をリセット", "リセット", mm::resetProgress, SettingDocs.MISSION_RESET));
        // 「目標を設定する」は中項目の一番下の真ん中に
        rs.add(Row.action(() -> "目標を設定する", mm::commitDraft, SettingDocs.MISSION_SET).docFn(() -> mm.draft().describe())
                .when(() -> mm.draft().useOfN || mm.draft().useAvg) // 達成の条件が1つもなければ押せない
                .highlight(mm::draftPending)); // まだ設定していない変更があれば青く目立たせる
        return rs;
    }

    private static Row eventChoice(String label, boolean start, Mission m) {
        final List<String> keys = new ArrayList<>();
        List<String> names = new ArrayList<>();
        for (String[] e : Mission.EVENTS) {
            boolean ok = start ? !Mission.goalOnly(e[0]) : !Mission.startOnly(e[0]);
            if (ok) {
                keys.add(e[0]);
                names.add(e[1]);
            }
        }
        return Row.choice(label, names.toArray(new String[0]), () -> keys.indexOf(start ? m.start : m.goal), i -> {
            if (start) {
                m.start = keys.get(i);
            } else {
                m.goal = keys.get(i);
            }
        }, start ? SettingDocs.MISSION_START : SettingDocs.MISSION_GOAL);
    }

    // ------------------------------------------------------------ 部品

    /** preemptive navigation の円グラフの対象: mob の名前のボタン(押して切り替え) */
    private static List<Chip> finderChips() {
        // 1段目 シルバーフィッシュ / 2段目 ゾンビ・スケルトン・クモ・洞窟グモ / 3段目 ネザー(ブレイズ・マグマキューブ)。見つかったほかの mob はその後
        List<String> ids = new ArrayList<>(dev.acedia.mcsrpractice.analysis.SilverfishFinder.INSTANCE.targetIds());
        String[] order = {"minecraft:silverfish", "minecraft:zombie", "minecraft:skeleton", "minecraft:spider", "minecraft:cave_spider",
                "minecraft:blaze", "minecraft:magma_cube"};
        List<String> sorted = new ArrayList<>();
        for (String id : order) {
            if (ids.remove(id)) {
                sorted.add(id);
            }
        }
        sorted.addAll(ids);
        List<Chip> cs = new ArrayList<>();
        for (String id : sorted) {
            String label = dev.acedia.mcsrpractice.analysis.SilverfishFinder.targetLabel(id);
            Chip c = new Chip(label, null, () -> PracticeConfig.finderTargetEnabled(id),
                    () -> PracticeConfig.setFinderTarget(id, !PracticeConfig.finderTargetEnabled(id)));
            if (id.equals("minecraft:zombie") || id.equals("minecraft:blaze")) {
                c.newLine();
            }
            UiModel.IconPainter p = MobModels.mobPainter(id); // mob の見た目
            if (p != null) {
                c.painter(p);
            }
            cs.add(c);
        }
        return cs;
    }

    private static List<Chip> targetChips() {
        List<Chip> cs = new ArrayList<>();
        cs.add(new Chip("エンダーパール", null, () -> PracticeConfig.enablePearl, () -> PracticeConfig.enablePearl = !PracticeConfig.enablePearl).icon(icon(Items.ENDER_PEARL)));
        cs.add(new Chip("弓", null, () -> PracticeConfig.enableBow, () -> PracticeConfig.enableBow = !PracticeConfig.enableBow).icon(icon(Items.BOW)));
        cs.add(new Chip("クロスボウ", null, () -> PracticeConfig.enableCrossbow, () -> PracticeConfig.enableCrossbow = !PracticeConfig.enableCrossbow).icon(icon(Items.CROSSBOW)));
        cs.add(new Chip("ポーション", null, () -> PracticeConfig.enablePotion, () -> PracticeConfig.enablePotion = !PracticeConfig.enablePotion).icon(icon(Items.SPLASH_POTION)));
        cs.add(new Chip("雪玉", null, () -> PracticeConfig.enableSnowball, () -> PracticeConfig.enableSnowball = !PracticeConfig.enableSnowball).icon(icon(Items.SNOWBALL)).newLine());
        cs.add(new Chip("卵", null, () -> PracticeConfig.enableEgg, () -> PracticeConfig.enableEgg = !PracticeConfig.enableEgg).icon(icon(Items.EGG)));
        cs.add(new Chip("トライデント", null, () -> PracticeConfig.enableTrident, () -> PracticeConfig.enableTrident = !PracticeConfig.enableTrident).icon(icon(Items.TRIDENT)));
        cs.add(new Chip("釣り竿", null, () -> PracticeConfig.enableFishingRod, () -> PracticeConfig.enableFishingRod = !PracticeConfig.enableFishingRod).icon(icon(Items.FISHING_ROD)));
        cs.add(new Chip("経験値瓶", null, () -> PracticeConfig.enableXpBottle, () -> PracticeConfig.enableXpBottle = !PracticeConfig.enableXpBottle).icon(icon(Items.EXPERIENCE_BOTTLE)));
        return cs;
    }

    /** OFF / アイコンを切り替えるカード(続けて extra の行を持つ) */
    private static Card levelCard(String id, String name, String desc, Item item, String rowLabel,
                                  Supplier<DisplayLevel> get, Consumer<DisplayLevel> set, String doc, Row... extra) {
        // OmniHUD はアイコンだけ。カードのスイッチで ON(アイコン)/OFF
        return new Card(id, name, desc, icon(item))
                .master(() -> get.get() != DisplayLevel.OFF, v -> set.accept(v ? DisplayLevel.ICON : DisplayLevel.OFF))
                .doc(doc)
                .preview(previewFor(id))
                .rows(extra);
    }

    private static UiModel.Preview previewFor(String id) {
        switch (id) {
            case "spawner":
                return SpawnerPreviews.status();
            case "saturation":
                return OmniPreviews.saturation();
            case "exhaustion":
                return OmniPreviews.exhaustion();
            case "burntime":
                return OmniPreviews.fire();
            case "attack":
                return OmniPreviews.attack();
            case "break":
                return OmniPreviews.breaking();
            default:
                return null;
        }
    }

    /** 測量方法の行。標準偏差は選んだ測量方法のものだけ出す */
    private static List<Row> measureRows() {
        List<Row> rs = new ArrayList<>();
        rs.add(Row.choice("測量方法", new String[]{"通常", "ボート測量"}, () -> PracticeConfig.boatMeasure ? 1 : 0,
                i -> PracticeConfig.boatMeasure = i == 1, SettingDocs.MEASURE_METHOD).arrows()); // 左右の矢印で切り替え
        // 標準偏差は両方出し、今の測量方法で使わないほうを灰色に
        rs.add(Row.slider("通常の測量の標準偏差", () -> nearest(NB_STD, PracticeConfig.nbStd), i -> PracticeConfig.nbStd = NB_STD[i],
                0, NB_STD.length - 1, 1, i -> String.format(Locale.ROOT, "%.3f", NB_STD[i]), SettingDocs.NB_STD_NORMAL)
                .when(() -> !PracticeConfig.boatMeasure));
        rs.add(Row.slider("ボート測量の標準偏差", () -> stdIndex(PracticeConfig.nbBoatStd), i -> PracticeConfig.nbBoatStd = BOAT_STD[i],
                0, BOAT_STD.length - 1, 1, i -> String.format(Locale.ROOT, "%.4f", BOAT_STD[i]), SettingDocs.NB_STD)
                .when(() -> PracticeConfig.boatMeasure));
        rs.add(Row.choice("測量画面の縦解像度", new String[]{"16384", "8192"}, () -> PracticeConfig.nbResolutionHeight == 8192 ? 1 : 0,
                i -> PracticeConfig.nbResolutionHeight = i == 1 ? 8192 : 16384, SettingDocs.NB_RES).arrows());
        return rs;
    }

    private static int nearest(double[] values, double cur) {
        int best = 0;
        for (int i = 1; i < values.length; i++) {
            if (Math.abs(values[i] - cur) < Math.abs(values[best] - cur)) {
                best = i;
            }
        }
        return best;
    }

    private static int stdIndex(double cur) {
        int best = 0;
        for (int i = 1; i < BOAT_STD.length; i++) {
            if (Math.abs(BOAT_STD[i] - cur) < Math.abs(BOAT_STD[best] - cur)) {
                best = i;
            }
        }
        return best;
    }

    private static Supplier<ItemStack> icon(Item item) {
        final ItemStack[] cache = new ItemStack[1];
        return () -> {
            if (cache[0] == null) {
                cache[0] = new ItemStack(item);
            }
            return cache[0];
        };
    }

    static MinecraftClient mc() {
        return MinecraftClient.getInstance();
    }
}
