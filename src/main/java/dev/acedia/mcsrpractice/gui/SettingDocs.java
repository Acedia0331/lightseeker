package dev.acedia.mcsrpractice.gui;

/**
 * 設定画面の右側に出す説明。機能を変えたら、ここも一緒に直す。
 *
 * <pre>
 * 書き方:
 * - 1行目に「これで何が分かる・何ができるか」を短く(名前だけで分かるものは書かない)
 * - 次に表示の見方。色の意味は、その色で色の名前を書いて行の頭に付ける(§ の色コード)
 * - 最後に、知らないと失敗・勘違いすること(シングルプレイのみ、など)
 * - 仕組み(tick・計算のしかた・保存のしかた)は、使う人の判断に要るときだけ1行で
 * 改行: 文の切れ目は \n。空行(\n\n)は、色付きの名前やアイコンの一覧の前後だけ。括弧は半角。
 * 左右の矢印で選ぶ項目の名前は <> で囲む(選択肢の行の説明は、矢印で出すときに自動で付く)。
 * 画面の幅に合わせて折り返す。
 * </pre>
 */
public final class SettingDocs {
    public static final String SEED_RAVINE_ASSIST = "条件の数に足りない分の海溝を足します。";
    public static final String SEED_FIX_RAMPARTS = "指定した塁壁を作ります。\n"
            + "周囲の部品やチェストも変わることがあります。";

    private SettingDocs() {
    }

    // ---- 軌道予測
    public static final String MODE = "弓やエンダーパールを投げる前に、プレイヤーの角度や慣性から計算した投射物の軌道を表示します。";
    public static final String TRAJ_LINE = "投げる前に、投射物の予測の軌道を白い線で表示します。";
    public static final String TRAJ_PANEL = "着弾までの時間・距離・座標や、プレイヤーの移動による着弾点のずれを表示します。\n"
            + "弓の引き具合、予測に使う位置・速度の取得元、クライアントとサーバーの位置ずれも確認できます。";
    public static final String DISPERSION = "乱数によるずれを考慮した場合の、おおよその着弾点の範囲を表示します。";
    public static final String DISTANCE = "ホットバーの右に、横方向の飛距離を表示します。\nエンティティを狙っているときは、当たる確率も表示します。";
    public static final String CONFIRMED = "投げた後、着弾するまで、投射物が通った所を白い線で表示します。";
    public static final String HIGHLIGHT = "今の狙いで当たるエンティティを赤い枠で囲みます。\n"
            + "当たる確率が高いほど赤色が濃くなります。";
    public static final String SEE_THROUGH = "壁の向こうに続く線も薄く表示します。";

    // ---- 対象

    // ---- パール
    public static final String PEARL_TELEPORT = "エンダーパールでテレポートした直後の、自分の当たり判定を表示します。\n体がブロックに埋まる割合が高いほど赤色が濃くなります。";
    public static final String HANG = "パールが空中で止まる現象(パールハング)が起きているかと、描画距離をどこまで上げれば解除されるかを表示します。";

    // ---- 角度・ボート
    public static final String PRECISE_ANGLE = "F3のFacingの角度を、指定した桁数まで表示します。\n"
            + "バニラは小数点以下1桁です。";
    public static final String ANGLE_DIGITS = "F3のFacingの角度を、指定した桁数まで表示します。\n"
            + "バニラは小数点以下1桁です。";
    public static final String MEASURE_CARD = "測量の方法と、Ninjabrain Botの設定を変更します。";
    public static final String MEASURE_METHOD = "ボートを使わない通常の測量か、ボート測量かを選択します。\n"
            + "「視点の角度状態の表示」と「補正回数」は、ボート測量のときだけ使えます。";
    public static final String BOAT_ANGLE = "{icon:compass_green}正確な角度を出せる\n"
            + "{icon:compass_red}出せない → ボートに乗り直す\n\n"
            + "マウス以外で向きが変わると(ボートをA/Dで回すなど)赤になります。\n"
            + "ボート測量のときだけ使えます。";
    public static final String SYNC_ICON = "クライアント側とサーバー側のプレイヤーの位置が同期されているかを表示します。\n"
            + "アイを投げた後は、アイを投げた瞬間に同期されていたかと、測るまで位置がずれなかったかの表示に切り替わります。\n\n"
            + "{icon:boots_green}同期されている\n"
            + "{icon:boots_red}位置がずれている";
    public static final String BOAT_CORRECTION = "Ninjabrain Botに入力する補正の回数を表示します。\n"
            + "ボート測量のときだけ使えます。";
    public static final String EYE_LIFETIME = "アイを投げてから割れるまでの時間を変更します。\n"
            + "バニラは4秒です。\n"
            + "シングルプレイのみ対応。";
    public static final String EYE_CERTAINTY = "その瞬間にアイを投げて正しく測ったときに、要塞を特定できる確率を表示します。\n"
            + "2投目以降は「55%→98%」のように並べます。\n"
            + "動いている間など、同期がとれていない時は灰色で表示します。\n"
            + "シングルプレイのみ対応。";
    public static final String NB_STD_NORMAL = "ボート測量を使わずに測るときの設定値です。\n"
            + "Ninjabrain BotのStandard deviationと同じ値にしてください。";
    public static final String NB_STD = "ボート測量で測るときの誤差です。\n"
            + "Ninjabrain BotのStandard deviation for boat throwsと同じ値にしてください。";
    public static final String NB_RES = "補正1回分の角度計算に使います。\n"
            + "Ninjabrain BotのResolution heightと同じ高さに設定してください。";

    // ---- 同期
    public static final String GHOST = "見えているのに実際にはないブロック(またはその逆)を紫の枠で囲みます。\n"
            + "置いた直後や壊した直後のずれと見分けるため、約0.5秒以上食い違った場合のみ表示します。\n"
            + "シングルプレイのみ、自分の周りだけ対応。";

    public static final String GHOST_ITEM = "画面上のインベントリと実際のインベントリが約0.5秒以上食い違った場合、そのアイテムの欄を紫の枠で囲みます。\n"
            + "シングルプレイのみ対応。";
    public static final String FIRE_HEIGHT = "プレイヤーが燃えている時の画面の炎の高さを変更します。";
    public static final String FIRE_HEIGHT_PCT = FIRE_HEIGHT;

    // ---- 内部値
    public static final String SATURATION = "隠し満腹度を金色の縁で表示します。";
    public static final String EXHAUSTION = "次に満腹度(または隠し満腹度)が減るまでの消耗度を表示します。";
    public static final String FIRE = "プレイヤーが燃えている残り時間を、ホットバーの左にtick単位で表示します。";
    public static final String MOB_HEALTH = "ダメージを受けたmobの頭の上に残り体力を表示します。";
    public static final String MOB_INVUL = "ダメージを受けた直後のモブを水色に発光させます。\n"
            + "この時間中はノックバックせず、前より強い攻撃との差分だけが入ります。\n"
            + "エンダードラゴンはHPバーの色を水色に変更します。";
    public static final String INVUL_COLOR = "ダメージを受けた後の無敵時間中、自分のハートを水色で表示します。\n"
            + "この間は、もう一度ダメージを受けても前より強い攻撃との差分だけが入ります。";
    public static final String DAMAGE_WAVE = "ベッドやアンカーを爆破したときのダメージを予測し、波形で表示します。\n\n"
            + "§e▲§r  理想の爆破タイミング\n"
            + "§c×§r  ベッドが壊されるタイミング\n"
            + "§c赤い点線§r  ドラゴンの残り体力\n"
            + "§7灰色§r  無敵で削られた分\n\n"
            + "爆破した直後に、PERFECTなどの判定を表示します。\n"
            + "シングルプレイのみ対応。";
    public static final String DAMAGE_WAVE_SOUND = "爆破するタイミングを音符ブロックの音で知らせます。\n"
            + "低い音が3回鳴った後の高い音が理想のタイミングです。";
    // ---- アイコンに添える数字
    // 行の頭の {icon:名前} は、説明文の中でアイコンに置き換わる(DocIcons)
    public static final String PIGLIN_ANGRY_BOX = "怒っているピグリンを発光させます。\n\n"
            + "{icon:piglin_angry}金を渡せば気がそれる\n"
            + "{icon:piglin_angry_no_gold}金を渡しても気がそれない";
    public static final String PIGLIN_ANGRY_ICON = "ピグリンの頭の上に、怒った理由をアイコンで表示します。\n\n"
            + "{icon:chest}チェストを開けた・壊した\n"
            + "{icon:gold_block}金を壊した\n"
            + "{icon:iron_sword}攻撃した\n"
            + "{icon:golden_helmet}金の防具を着けていない";
    public static final String PIGLIN_ADMIRE_LINE = "残っている金の数と、交易が終わるまでの時間を表示します。";

    // ---- 判定・状態
    public static final String ATTACK = "攻撃の溜め具合と、相手までの距離をホットバーの左に2秒間表示します。\n"
            + "上の数字はチャージの割合(%)、下の数字は相手までの距離を表します。\n\n"
            + "✦  クリティカル\n"
            + "»  ダッシュ攻撃\n"
            + "☽  薙ぎ払い";
    public static final String BREAK = "ブロックが壊れるまでの残り時間をtick単位で表示します。\n"
            + "CDはブロックを壊した後のクールダウンを表します。";
    public static final String SPAWNER = "近くのスポナーの湧き効率と、次にモブが湧くまでの秒数を表示します。\n\n"
            + "{icon:seconds_green}動いている\n"
            + "{icon:seconds_red}周りが満杯で湧かない\n"
            + "{icon:seconds_gray}遠すぎて止まっている\n\n"
            + "シングルプレイのみ対応。";
    public static final String BARTER = "交易の進み具合を表示します。\n\n"
            + "上の数字  金を眺めているピグリンの数\n"
            + "下のバー  交易品を落とすまでの残り時間(一番早いもの)\n\n"
            + "シングルプレイのみ対応。";
    public static final String PIGLIN = "ピグリンの怒り状態と、交易の進行状態を表示します。";

    // ---- ルート(自分の線)
    public static final String ROUTE = "プレイヤーの通過したルートを白い線で表示します。\n"
            + "死亡・クイックロード・テレポートをした時は、その場所から線が引き直されます。\n"
            + "シングルプレイのみ対応。";
    public static final String ROUTE_WHEN = "線を表示するタイミングを選択します。";
    public static final String ROUTE_PEARL = "エンダーパールで移動した部分も線を表示します。";
    public static final String PRACTICE_LOG = "ワールドに入ってから出るまでのランを記録し、タイムラインで表示します。\n\n"
            + "§f<通し>§r  新しいワールドで最初から始めたラン\n"
            + "§f<区間練習>§r  作成済みのワールドで途中から始めたラン\n\n"
            + "「もう一度プレイする」を押すと、同じシードで練習し直せます。\n"
            + "「〇〇から練習」で、その時点での状態から再開できます。\n"
            + "(通しのランのみ対応、直近20回まで保存。)\n"
            + "シングルプレイのみ対応。";

    // ---- クイックセーブ・ロード
    public static final String QUICK_SAVE = "今のワールドやプレイヤーの状態を保存して、同じ場面を繰り返し練習できます。\n"
            + "エンダードラゴン、時刻・天気、交易などの乱数は対象外です。\n"
            + "(交易の最低保証を使った SeedPicker のワールドでは、ピグリンとの交易のみ固定になります。)\n"
            + "ワールドを書き換えるため、練習用ワールドでのみ使用してください。\n"
            + "シングルプレイのみ対応。";
    public static final String QS_ENTITIES = "モブ・アイテム・ボート・エンダーパールなども戻します。\n"
            + "エンダードラゴンは戻りません。";
    public static final String QS_OTHER_DIMS = "今居る以外のディメンションの状態も戻します。";
    public static final String QS_BLOCKS = "ブロックをセーブ前の状態に戻します。";
    public static final String QS_IGT = "SpeedRunIGT のタイマーも、セーブ時の時間に戻します。";

    // ---- preemptive navigation
    private static final String FINDER_VISIBLE_DOC = "プレイヤーから64ブロック以内にスポナーのあるサブチャンクが視界内に入ったとき、そのスポナーの種類を円グラフの上に表示します。\n"
            + "チャンクカリングによって、視界内でも描画されていない場合は半透明で表示します。";
    public static final String SILVERFISH = "エンド要塞のスポナーやチェストの表示を切り替えます。";
    public static final String PRENAV = "prenavに用いる円グラフの値を自動で測定します。\n"
            + "PCや設定などによって値が変わるため、自分の環境で測定してください。";
    public static final String PRENAV_GROUP_PIGS = "画面に映らない豚の数だけを変えた測定です。\n"
            + "豚が多いほど、円グラフの割合が変わります。";
    public static final String PRENAV_SETTINGS = "自動測定に用いる設定値です。\n"
            + "普段のprenavの時と同じ値にして下さい。";
    public static final String PRENAV_ROUNDS = "すべての項目を測定する回数です。\n"
            + "多いほど平均が安定しますが、時間も長くなります。";
    public static final String PRENAV_START = "測定用のワールドを作り、自動で測定します。\n"
            + "終了後はこの画面に戻ります。\n"
            + "測定中はマウスやキーに触れないでください。\n"
            + "Escで中止できます(それまでの結果は残ります)。\n"
            + "他のワールドは変更しません。";
    public static final String PRENAV_IN_WORLD = "ワールド内では始められません。\n"
            + "タイトル画面から測定を始めてください。";
    public static final String PRENAV_MODE = "円グラフを読むときの画面状態を選びます。\n\n"
            + "§f何もしない§r  照準は空中\n"
            + "§fブロックに照準§r  ブロックに照準\n"
            + "§fF3+B§r  当たり判定を表示\n"
            + "§f照準とF3+B§r  当たり判定を表示した状態でブロックに照準\n\n"
            + "ブロックに照準を合わせると、unspecifiedの値が大きく下がります。\n"
            + "スポナーがある場合、F3+Bでblockentitiesの値が大きく上がります。";
    public static final String PRENAV_IMAGE = "結果を1枚の画像に保存して開きます。";
    public static final String PRENAV_REPORT = "すべての数値を表で確認できます。";
    public static final String PRENAV_FOLDER = "画像・表・測定値が入ったフォルダを開きます。";

    public static final String SILVERFISH_BOX = "プレイヤーの近くのスポナーを枠で囲んで表示します。\n\n"
            + "{icon:spawner_silverfish}{icon:silverfish}シルバーフィッシュ\n"
            + "{icon:spawner_blaze}{icon:blaze}ブレイズ\n"
            + "{icon:spawner_magma_cube}{icon:magma_cube}マグマキューブ\n"
            + "{icon:spawner_other}{icon:zombie}その他";
    public static final String FINDER_PIE = FINDER_VISIBLE_DOC;
    public static final String PIE_HIDE = "円グラフを開いている間、このModのアイコン・文字・軌道線・枠などの表示を止め、円グラフの値がずれる事を防ぎます。";
    public static final String FINDER_STRIP = "円グラフを閉じている間も、視界内のスポナーのアイコンをホットバーの左に表示します。";
    public static final String FINDER_CHESTS = "プレイヤーから64ブロック以内にチェストのあるサブチャンクが視界内に入ったとき、円グラフの上にチェストのアイコンを表示します。";

    // ---- 見た目
    public static final String LAVA = "溶岩の表面と溶岩の中の霧の濃さを変更します。";
    public static final String LAVA_OPACITY = LAVA;
    public static final String LAVA_FOG = LAVA;
    public static final String WATER = "水の表面と水中の霧の濃さを変更します。";
    public static final String WATER_OPACITY = WATER;
    public static final String WATER_FOG = WATER;
    public static final String SLOW = "ゲーム全体の動きを遅くして、スローモーションでプレイできます。\n"
            + "待ち時間が延びるだけで、普段できない動きができるようにはなりません。\n"
            + "シングルプレイのみ対応。";
    public static final String SLOW_SPEED = SLOW;
    public static final String SLOW_SOUND = "ゲームスピードに合わせて、効果音もゆっくり再生します。\n"
            + "BGMは対象外です。";
    public static final String SOUND = "効果音の種類ごとに音量を調整します。";
    public static final String KEYS = "このModの各機能に使うキーを割り当てます。\n"
            + "項目を選んでから割り当てたいキーを押すと選択でき、Escで解除できます。";
    public static final String LANGUAGE = "このModの表示の言語を選択します。";

    /** キー設定の各項目の説明(翻訳キーごと) */
    public static String key(String translationKey) {
        switch (translationKey) {
            case "key.mcsrpractice.trajectory_mode": return "弓やエンダーパールなどの軌道予測の表示をON/OFFします。";
            case "key.mcsrpractice.measure_mode": return "測量方法を、通常とボート測量で切り替えます。";
            case "key.mcsrpractice.open_settings": return "この設定画面を開きます。";
            case "key.mcsrpractice.open_review": return "練習の記録の設定画面を開きます。";
            case "key.mcsrpractice.quick_save": return "今の状態を保存します。";
            case "key.mcsrpractice.quick_load": return "クイックセーブした状態に戻ります。";
            case "key.mcsrpractice.open_missions": return "練習の目標の設定画面を開きます。";
            case "key.mcsrpractice.seed_next": return SEED_NEXT_KEY;
            case "key.mcsrpractice.slow_motion": return "ゲームスピードを、設定した速さと通常の速さで切り替えます。";
            default: return KEYS;
        }
    }

    // ---- 目標
    public static final String MISSION = "練習の目標を設定して挑戦できます。\n"
            + "1つのワールドにつき1回挑戦できます。\n"
            + "(開始を<前回のゴール>にすると、同じワールドで繰り返し挑戦できます。)";
    public static final String MISSION_START = "区間の開始条件を設定します。\n\n"
            + "§f<ワールド開始>§r  ワールドに入った後、最初の入力で計測を開始します。\n"
            + "§f<前回のゴール>§r  ゴールや失敗の後、最初の入力で計測を開始します。";
    public static final String MISSION_GOAL = "区間の達成条件を設定します。";
    public static final String MISSION_LIMIT = "開始から制限時間を過ぎると失敗です。\n"
            + "ポーズ中は時間が止まります。";
    public static final String MISSION_MODE = "ONにした条件をすべて満たすと達成です。\n\n"
            + "§f成功率§r  直近の挑戦のうち成功した回数\n"
            + "§f平均タイム§r  直近の成功した回の、タイムの平均";
    public static final String MISSION_DEATH = "死亡すると失敗です。";
    public static final String MISSION_RESET_FAIL = "ゴールする前にワールドをリセットすると失敗です。\n"
            + "OFFの場合、その回は記録しません。";
    public static final String MISSION_SET = "この内容を目標に設定します。\n"
            + "進み具合を消し、今いるワールドから記録し直します。";
    public static final String MISSION_HUD = "画面の右上に、直近の挑戦の結果を表示します。";
    public static final String MISSION_RESET = "成功・失敗・平均タイムの記録をリセットし、今いるワールドから記録し直します。";

    // ---- SeedPicker


    public static final String SEED_PLAY = "条件に合うシードを探索し、見つかったシードのワールドに自動で入ります。";
    public static final String SEED_IN_WORLD = "ワールド内では開始できません。\n"
            + "代わりにキー「次のシードで遊ぶ」を使います。";
    public static final String SEED_OW_EDIT = "ONにした構造物から1つをランダムに選び、その条件に合うシードを探します。";
    public static final String SEED_BARTER = "廃要塞の金(チェスト内含む)を全て交易し、チェスト内のアイテムを全て回収した時の最低保証を設定します。\n"
            + "(金塊とトレジャーの宝物庫の金ブロックは含みません。)\n"
            + "この条件が有効な場合、交易品の順番が固定され、どのピグリンと交易しても同じアイテムが出ます。";
    public static final String SEED_END_BURIED = "エンドのスポーン地点の地形を選択します。\n\n"
            + "§fなし§r  周囲に何もない\n"
            + "§fオーバーハング§r  周囲は空いていて、上の地形が覆われている\n"
            + "§fo56 など§r  周囲が埋まっている(一番上のエンドストーンの y座標)\n\n"
            + "複数選択した場合はランダムで一つ選ばれます。";
    public static final String SEED_DRAGON = "エンドに入ったとき、エンダードラゴンの飛ぶ方向を選択します。\n\n"
            + "§fフロント§r  エンダードラゴンが手前側に飛ぶ\n"
            + "§fバック§r  エンダードラゴンが奥側へ飛ぶ\n"
            + "§fダイアグナル§r  エンダードラゴンが対角線の塔へ飛ぶ\n"
            + "§fストレート§r  エンダードラゴンが直線上の塔へ飛ぶ";
    public static final String SEED_ZERO_TOWER = "ドラゴンが最初に向かう塔の高さです。\n"
            + "複数選択した場合はランダムで一つ選ばれます。";
    public static final String SEED_MODE = "§fバニラ§r  バニラのシードを探索します。\n"
            + "§fカスタム§r  ディメンションごとに別のシードを使い、チェストの中身や溶岩湖・海溝の数、廃要塞のパーツなどを条件に合わせて改変します。";
    public static final String SEED_BASTION = "ONにした廃要塞から1つをランダムに選び、その条件に合うシードを探します。";
    public static final String SEED_BASTION_TREASURE = "トレジャーのON/OFFを切り替えます。";

    /** ステーブルのレフト・ミドル・ライト */
    public static String stableRampart(String side) {
        return dev.acedia.mcsrpractice.Lang.t("ステーブルの%sのパーツの種類を選択します。", dev.acedia.mcsrpractice.Lang.t(side.equals("left") ? "左上" : side.equals("middle") ? "真ん中上" : "右上"));
    }

    /** ステーブルのボトムレフト・ボトムライト */
    public static String stableBottom(String side) {
        return dev.acedia.mcsrpractice.Lang.t("ステーブルの%sのパーツの種類を選択します。", dev.acedia.mcsrpractice.Lang.t(side.equals("bottom_left") ? "左下" : "右下"));
    }

    /** ブリッジのレフト・ライト */
    public static String bridge(String side) {
        return dev.acedia.mcsrpractice.Lang.t("ブリッジの%sのパーツの種類を選択します。", dev.acedia.mcsrpractice.Lang.t(side.equals("left") ? "左側" : "右側"));
    }

    public static final String SEED_HOUSING_LEFT = "ハウジングの左上のパーツの種類を選択します。";
    public static final String SEED_NEXT_KEY = "今のワールドを出て、同じ条件の次のシードで遊びます。\n"
            + "リセットの代わりに使えます。\n"
            + "シードを探している間に押すと、進み具合を表示します。";
    public static final String SEED_WORLDS = "シードの確認で同時に生成するワールドの数を変更します。\n"
            + "増やすと探索は速くなりますが、ゲームが重くなります。";
    public static final String SEED_THREADS = "探索に使うCPUスレッド数を変更します。\n"
            + "増やすと探索は速くなりますが、ゲームが重くなります。";
}
