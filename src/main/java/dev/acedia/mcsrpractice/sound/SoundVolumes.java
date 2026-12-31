package dev.acedia.mcsrpractice.sound;

import dev.acedia.mcsrpractice.config.PracticeConfig;
import net.minecraft.client.sound.Sound;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.AbstractSoundInstance;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.client.sound.SoundManager;
import net.minecraft.client.sound.WeightedSoundSet;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.Identifier;

import java.util.HashMap;
import java.util.Map;

/**
 * 音ごとの音量。リソースパック Silent Moon の sounds フォルダにある音と、実績の挑戦の達成の音を、音ごとに 0〜100% に下げる。
 *
 * <pre>
 * - 1つの音 = 同じ名前で番号だけ違うファイルのまとまり(click1〜click8 で1つ)。鍵はファイルの場所から番号を取ったもの
 *   (ambient/nether/basalt_deltas/click)。鳴らすときの Sound の id(= ファイルの場所)から同じように鍵を作って探す
 * - SoundSystem.getAdjustedVolume の結果に 設定% をかける(SoundSystemMixin)。0% だとバニラと同じく鳴らさない
 * - Minecraft は1つの音を 100% より大きくできないので、下げるだけ
 * - バニラの 1.16.1 が使っていないファイル(enderman / gurdian / random/door_*)は、調整しても変わらないので一覧に入れない
 * </pre>
 */
public final class SoundVolumes {
    private SoundVolumes() {
    }

    /** 見出しと、その下の音 {鍵, 画面の名前, ファイル, 試しに鳴らすファイル(バニラが使う最初の1つ)} */
    public static final class Category {
        public final String name;
        public final String[][] sounds;

        Category(String name, String[][] sounds) {
            this.name = name;
            this.sounds = sounds;
        }
    }

    public static final Category[] CATEGORIES = {
            new Category("環境・ポータル", new String[][]{
                    {"ambient/nether/basalt_deltas/click", "玄武岩デルタの環境音", "ambient/nether/basalt_deltas/click(8個)", "ambient/nether/basalt_deltas/click1"},
                    {"ambient/underwater/enter", "水に潜る", "ambient/underwater/enter(3個)", "ambient/underwater/enter1"},
                    {"ambient/underwater/exit", "水から出る", "ambient/underwater/exit(3個)", "ambient/underwater/exit1"},
                    {"ambient/weather/thunder", "雷鳴", "ambient/weather/thunder(3個)", "ambient/weather/thunder1"},
                    {"portal/trigger", "ネザーポータルに入る", "portal/trigger.ogg", "portal/trigger"},
                    {"portal/travel", "ネザーポータルでワープ", "portal/travel.ogg", "portal/travel"},
                    {"block/end_portal/endportal", "エンドポータルが開く", "block/end_portal/endportal.ogg", "block/end_portal/endportal"},
            }),
            new Category("ブロック", new String[][]{
                    {"block/wooden_door/open", "木のドアを開ける", "block/wooden_door/open(3個)", "block/wooden_door/open"},
                    {"block/wooden_door/close", "木のドアを閉める", "block/wooden_door/close(4個)", "block/wooden_door/close"},
                    {"dig/grass", "草・土を掘る・置く", "dig/grass(4個)", "dig/grass1"},
                    {"dig/gravel", "砂利を掘る・置く", "dig/gravel(4個)", "dig/gravel1"},
                    {"dig/sand", "砂を掘る・置く", "dig/sand(4個)", "dig/sand1"},
                    {"step/sand", "砂の上を歩く", "step/sand(5個)", "step/sand1"},
                    {"random/glass", "ガラスが割れる", "random/glass(3個)", "random/glass1"},
                    {"random/anvil_use", "金床を使う", "random/anvil_use.ogg", "random/anvil_use"},
                    {"random/anvil_land", "金床が落ちる・置く", "random/anvil_land.ogg", "random/anvil_land"},
                    {"random/anvil_break", "金床が壊れる", "random/anvil_break.ogg", "random/anvil_break"},
                    {"fire/ignite", "火打石で着火", "fire/ignite.ogg", "fire/ignite"},
                    {"random/fizz", "火が消える・溶岩が固まる", "random/fizz.ogg", "random/fizz"},
                    {"random/fuse", "TNT・クリーパーの着火", "random/fuse.ogg", "random/fuse"},
                    {"random/explode", "爆発", "random/explode(4個)", "random/explode1"},
            }),
            new Category("プレイヤー", new String[][]{
                    {"damage/hit", "ダメージを受ける", "damage/hit(3個)", "damage/hit1"},
                    {"damage/fallsmall", "低いところから落ちる", "damage/fallsmall.ogg", "damage/fallsmall"},
                    {"damage/fallbig", "高いところから落ちる", "damage/fallbig.ogg", "damage/fallbig"},
                    {"entity/player/hurt/fire_hurt", "燃えてダメージ", "entity/player/hurt/fire_hurt(3個)", "entity/player/hurt/fire_hurt1"},
                    {"entity/player/hurt/drown", "溺れる", "entity/player/hurt/drown(4個)", "entity/player/hurt/drown1"},
                    {"entity/player/hurt/berrybush_hurt", "スイートベリーで傷つく", "entity/player/hurt/berrybush_hurt(2個)", "entity/player/hurt/berrybush_hurt1"},
                    {"liquid/splash", "水しぶき", "liquid/splash(2個)", "liquid/splash"},
                    {"liquid/heavy_splash", "水しぶき(勢いよく)", "liquid/heavy_splash.ogg", "liquid/heavy_splash"},
                    {"random/drink", "飲む", "random/drink.ogg", "random/drink"},
                    {"item/shield/block", "盾で防ぐ", "item/shield/block(5個)", "item/shield/block1"},
                    {"item/totem/use_totem", "不死のトーテム", "item/totem/use_totem.ogg", "item/totem/use_totem"},
            }),
            new Category("実績", new String[][]{
                    {"ui/toast/challenge_complete", "挑戦の達成", "ui/toast/challenge_complete.ogg", "ui/toast/challenge_complete"},
            }),
            new Category("トライデント", new String[][]{
                    {"item/trident/throw", "投げる", "item/trident/throw(2個)", "item/trident/throw1"},
                    {"item/trident/pierce", "突き刺さる", "item/trident/pierce(3個)", "item/trident/pierce1"},
                    {"item/trident/ground_impact", "ブロックに刺さる", "item/trident/ground_impact(4個)", "item/trident/ground_impact1"},
                    {"item/trident/return", "戻ってくる", "item/trident/return(3個)", "item/trident/return1"},
                    {"item/trident/riptide", "激流", "item/trident/riptide(3個)", "item/trident/riptide1"},
                    {"item/trident/thunder", "雷", "item/trident/thunder(2個)", "item/trident/thunder1"},
            }),
            new Category("エンダードラゴン", new String[][]{
                    {"mob/enderdragon/growl", "唸る", "mob/enderdragon/growl(4個)", "mob/enderdragon/growl1"},
                    {"mob/enderdragon/wings", "羽ばたく", "mob/enderdragon/wings(6個)", "mob/enderdragon/wings1"},
                    {"mob/enderdragon/hit", "ダメージ", "mob/enderdragon/hit(4個)", "mob/enderdragon/hit1"},
                    {"mob/enderdragon/end", "死ぬ", "mob/enderdragon/end.ogg", "mob/enderdragon/end"},
            }),
            new Category("ピグリン・ホグリン", new String[][]{
                    {"mob/piglin/hurt", "ピグリンのダメージ", "mob/piglin/hurt(3個)", "mob/piglin/hurt1"},
                    {"mob/piglin/death", "ピグリンが死ぬ", "mob/piglin/death(4個)", "mob/piglin/death1"},
                    {"mob/piglin/converted", "ピグリンがゾンビ化", "mob/piglin/converted(2個)", "mob/piglin/converted1"},
                    {"mob/hoglin/attack", "ホグリンの攻撃", "mob/hoglin/attack(2個)", "mob/hoglin/attack1"},
                    {"mob/hoglin/death", "ホグリンが死ぬ", "mob/hoglin/death(3個)", "mob/hoglin/death1"},
            }),
            new Category("ガスト・ブレイズ", new String[][]{
                    {"mob/ghast/moan", "ガストが泣く", "mob/ghast/moan(7個)", "mob/ghast/moan1"},
                    {"mob/ghast/charge", "ガストの発射の前ぶれ", "mob/ghast/charge.ogg", "mob/ghast/charge"},
                    {"mob/ghast/fireball", "火の玉を発射", "mob/ghast/fireball4.ogg", "mob/ghast/fireball4"},
                    {"mob/ghast/scream", "ガストのダメージ", "mob/ghast/scream(5個)", "mob/ghast/scream1"},
            }),
            new Category("マグマキューブ・スライム", new String[][]{
                    {"mob/magmacube/jump", "マグマキューブが跳ねる", "mob/magmacube/jump(4個)", "mob/magmacube/jump1"},
                    {"mob/magmacube/big", "マグマキューブの着地(大)", "mob/magmacube/big(4個)", "mob/magmacube/big1"},
                    {"mob/magmacube/small", "マグマキューブの着地(小)", "mob/magmacube/small(5個)", "mob/magmacube/small1"},
                    {"mob/slime/attack", "スライムの攻撃", "mob/slime/attack(2個)", "mob/slime/attack1"},
                    {"mob/slime/big", "大スライム・ブロック", "mob/slime/big(4個)", "mob/slime/big1"},
                    {"mob/slime/small", "小スライム・ブロック", "mob/slime/small(5個)", "mob/slime/small1"},
            }),
            new Category("村人・アイアンゴーレム", new String[][]{
                    {"mob/villager/idle", "村人がつぶやく", "mob/villager/idle(3個)", "mob/villager/idle1"},
                    {"mob/villager/haggle", "村人の取引", "mob/villager/haggle(3個)", "mob/villager/haggle1"},
                    {"mob/villager/yes", "村人が取引に応じる・喜ぶ", "mob/villager/yes(3個)", "mob/villager/yes1"},
                    {"mob/villager/no", "村人が取引を断る", "mob/villager/no(3個)", "mob/villager/no1"},
                    {"mob/villager/hit", "村人のダメージ", "mob/villager/hit(4個)", "mob/villager/hit1"},
                    {"mob/villager/death", "村人が死ぬ", "mob/villager/death.ogg", "mob/villager/death"},
                    {"mob/irongolem/hit", "ゴーレムのダメージ", "mob/irongolem/hit(4個)", "mob/irongolem/hit1"},
                    {"mob/irongolem/damage", "ゴーレムにひびが入る", "mob/irongolem/damage(2個)", "mob/irongolem/damage1"},
                    {"mob/irongolem/death", "アイアンゴーレムが死ぬ", "mob/irongolem/death.ogg", "mob/irongolem/death"},
            }),
            new Category("ウィッチ・ウィザー", new String[][]{
                    {"entity/witch/celebrate", "ウィッチが喜ぶ", "entity/witch/celebrate.ogg", "entity/witch/celebrate"},
                    {"entity/witch/hurt", "ウィッチのダメージ", "entity/witch/hurt(3個)", "entity/witch/hurt1"},
                    {"entity/witch/death", "ウィッチが死ぬ", "entity/witch/death(3個)", "entity/witch/death1"},
                    {"mob/wither/spawn", "ウィザーの出現", "mob/wither/spawn.ogg", "mob/wither/spawn"},
                    {"mob/wither/idle", "ウィザーが鳴く", "mob/wither/idle(4個)", "mob/wither/idle1"},
                    {"mob/wither/shoot", "ウィザーの攻撃", "mob/wither/shoot.ogg", "mob/wither/shoot"},
                    {"mob/wither/hurt", "ウィザーのダメージ", "mob/wither/hurt(4個)", "mob/wither/hurt1"},
                    {"mob/wither/death", "ウィザーが死ぬ", "mob/wither/death.ogg", "mob/wither/death"},
            }),
            new Category("水の中のモブ", new String[][]{
                    {"mob/drowned/idle", "ドラウンドが鳴く", "mob/drowned/idle(5個)", "mob/drowned/idle1"},
                    {"mob/drowned/hurt", "ドラウンドのダメージ", "mob/drowned/hurt(3個)", "mob/drowned/hurt1"},
                    {"mob/drowned/death", "ドラウンドが死ぬ", "mob/drowned/death(2個)", "mob/drowned/death1"},
                    {"mob/drowned/water/hurt", "水中のドラウンドが傷つく", "mob/drowned/water/hurt(3個)", "mob/drowned/water/hurt1"},
                    {"mob/drowned/water/death", "ドラウンドが死ぬ(水中)", "mob/drowned/water/death(2個)", "mob/drowned/water/death1"},
                    {"mob/drowned/convert", "ゾンビがドラウンドになる", "mob/drowned/convert(3個)", "mob/drowned/convert1"},
                    {"mob/dolphin/blowhole", "イルカが鳴く", "mob/dolphin/blowhole(2個)", "mob/dolphin/blowhole1"},
                    {"mob/dolphin/attack", "イルカの攻撃", "mob/dolphin/attack(3個)", "mob/dolphin/attack1"},
                    {"mob/dolphin/eat", "イルカが食べる", "mob/dolphin/eat(3個)", "mob/dolphin/eat1"},
                    {"mob/dolphin/hurt", "イルカのダメージ", "mob/dolphin/hurt(3個)", "mob/dolphin/hurt1"},
                    {"mob/dolphin/death", "イルカが死ぬ", "mob/dolphin/death(2個)", "mob/dolphin/death1"},
                    {"entity/pufferfish/blow_up", "フグが膨らむ", "entity/pufferfish/blow_up(2個)", "entity/pufferfish/blow_up1"},
                    {"entity/pufferfish/blow_out", "フグが萎む", "entity/pufferfish/blow_out(2個)", "entity/pufferfish/blow_out1"},
                    {"entity/pufferfish/flop", "フグが跳ねる", "entity/pufferfish/flop(4個)", "entity/pufferfish/flop1"},
                    {"entity/pufferfish/sting", "フグが毒を刺す", "entity/pufferfish/sting(2個)", "entity/pufferfish/sting1"},
                    {"entity/pufferfish/hurt", "フグのダメージ", "entity/pufferfish/hurt(2個)", "entity/pufferfish/hurt1"},
                    {"entity/pufferfish/death", "フグが死ぬ", "entity/pufferfish/death(2個)", "entity/pufferfish/death1"},
            }),
            new Category("そのほかのモブ", new String[][]{
                    {"entity/shulker/ambient", "シュルカーが鳴く", "entity/shulker/ambient(7個)", "entity/shulker/ambient1"},
                    {"entity/shulker/open", "シュルカーが開く", "entity/shulker/open(5個)", "entity/shulker/open1"},
                    {"entity/shulker/close", "シュルカーが閉じる", "entity/shulker/close(5個)", "entity/shulker/close1"},
                    {"entity/shulker/shoot", "シュルカーの発射", "entity/shulker/shoot(4個)", "entity/shulker/shoot1"},
                    {"entity/shulker/hurt", "シュルカーのダメージ", "entity/shulker/hurt(4個)", "entity/shulker/hurt1"},
                    {"entity/shulker/hurt_closed", "閉じたシュルカーが傷つく", "entity/shulker/hurt_closed(5個)", "entity/shulker/hurt_closed1"},
                    {"entity/shulker/death", "シュルカーが死ぬ", "entity/shulker/death(4個)", "entity/shulker/death1"},
                    {"mob/phantom/bite", "ファントムが噛みつく", "mob/phantom/bite(2個)", "mob/phantom/bite1"},
                    {"mob/phantom/death", "ファントムが死ぬ", "mob/phantom/death(3個)", "mob/phantom/death1"},
                    {"mob/pig/death", "ブタが死ぬ", "mob/pig/death.ogg", "mob/pig/death"},
            }),
    };

    /** 鳴らす音の id の場所 → 鍵(番号を取ったもの)。毎回作り直さないように覚えておく */
    private static final Map<String, String> KEY_CACHE = new HashMap<>();

    /** SoundSystem.getAdjustedVolume の最後 */
    public static float adjust(SoundInstance instance, float volume) {
        if (!PracticeConfig.soundVolumesEnabled || PracticeConfig.soundVolumes.isEmpty() || instance == null) {
            return volume;
        }
        Sound sound = instance.getSound();
        if (sound == null || sound.getIdentifier() == null || !"minecraft".equals(sound.getIdentifier().getNamespace())) {
            return volume;
        }
        String key;
        synchronized (KEY_CACHE) {
            key = KEY_CACHE.computeIfAbsent(sound.getIdentifier().getPath(), SoundVolumes::keyOf);
        }
        Integer pct = PracticeConfig.soundVolumes.get(key);
        return pct == null ? volume : volume * Math.max(0, Math.min(100, pct)) / 100.0F;
    }

    /** ファイルの場所(拡張子なし)から鍵を作る: 終わりの数字を取る */
    static String keyOf(String path) {
        int i = path.length();
        while (i > 0 && Character.isDigit(path.charAt(i - 1))) {
            i--;
        }
        return path.substring(0, i);
    }

    public static int get(String key) {
        Integer v = PracticeConfig.soundVolumes.get(key);
        return v == null ? 100 : v;
    }

    /** 100% は覚えない(設定ファイルにも書かない) */
    public static void set(String key, int pct) {
        if (pct >= 100) {
            PracticeConfig.soundVolumes.remove(key);
        } else {
            PracticeConfig.soundVolumes.put(key, Math.max(0, pct));
        }
    }

    // ---- 試しに鳴らす。スライダーを離したとき、その音のファイルを今の大きさで1回鳴らす

    private static SoundInstance playing;

    /** バニラの sounds.json で、鳴らす大きさが 1 でないファイル(1.16.1)。試しに鳴らすときも同じ大きさにする */
    private static final Map<String, Float> FILE_VOLUME = new HashMap<>();

    static {
        Object[][] volumes = {
                {"ambient/nether/basalt_deltas/click1", 0.19F}, {"ambient/underwater/enter1", 0.8F}, {"ambient/underwater/exit1", 0.5F},
                {"ui/toast/challenge_complete", 0.6F},
                {"item/trident/ground_impact1", 0.9F}, {"item/trident/return1", 0.8F},
                {"mob/piglin/hurt1", 0.7F}, {"mob/piglin/death1", 0.7F}, {"mob/hoglin/attack1", 0.8F}, {"mob/hoglin/death1", 0.9F},
                {"mob/irongolem/damage1", 0.8F},
                {"mob/drowned/idle1", 0.9F}, {"mob/drowned/hurt1", 0.9F}, {"mob/drowned/death1", 0.9F},
                {"mob/drowned/water/hurt1", 0.9F}, {"mob/drowned/water/death1", 0.9F}, {"mob/dolphin/eat1", 0.75F},
                {"entity/pufferfish/blow_up1", 0.45F}, {"entity/pufferfish/blow_out1", 0.7F}, {"entity/pufferfish/flop1", 0.3F},
        };
        for (Object[] v : volumes) {
            FILE_VOLUME.put((String) v[0], (Float) v[1]);
        }
    }

    public static void play(String file) {
        try {
            SoundManager sm = MinecraftClient.getInstance().getSoundManager();
            if (playing != null) {
                sm.stop(playing);
            }
            playing = new Trial(file);
            sm.play(playing);
        } catch (RuntimeException ignored) {
            // 鳴らせなくても設定は変わっている
        }
    }

    /** 1つのファイルだけを、耳元で(距離で小さくならずに)鳴らす。音量は SoundSystemMixin で 設定% がかかる */
    private static final class Trial extends AbstractSoundInstance {
        private final Sound file;

        Trial(String path) {
            super(new Identifier("mcsrpractice", "sound_trial"), SoundCategory.MASTER);
            file = new Sound("minecraft:" + path, FILE_VOLUME.getOrDefault(path, 1.0F), 1.0F, 1, Sound.RegistrationType.FILE, false, false, 16);
            volume = 1.0F;
            pitch = 1.0F;
            looping = true; // 1.16.1 の yarn では looping が「耳元で鳴らす(relative)」
            attenuationType = SoundInstance.AttenuationType.NONE;
        }

        @Override
        public WeightedSoundSet getSoundSet(SoundManager manager) {
            sound = file;
            WeightedSoundSet set = new WeightedSoundSet(id, null);
            set.add(file);
            return set;
        }
    }
}
