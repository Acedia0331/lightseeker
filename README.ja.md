# lightseeker

[English](README.md) | **日本語**

![lightseeker](images/banner.png)

Lightseekerは、エンドラRTA(MCSR)の練習用Modです。対応バージョンはJava Edition 1.16.1です。\
練習専用のModのため、本番用のインスタンスには入れず、記録を申請するランでは使わないでください。

## 動作環境

- Minecraft Java Edition 1.16.1
- Fabric Loader 0.14.0 以上
- Fabric API は不要です

エンドラRTAでよく使うMod(SeedQueue、Atum、WorldPreview、Sodium、Lithium、Starlight、SpeedRunIGT など)と一緒に使えます。\
ゲーム内のサーバーの値を読む機能は、シングルプレイでのみ動作します。

## 導入

1. [Releases](../../releases) から `lightseeker-<バージョン>.jar` をダウンロードします。
2. 練習用インスタンスの `mods` フォルダに入れます。

## 設定

**設定 → lightseeker**(右上のボタン)から開きます。\
各機能のキーは、Mod の設定の **Controls → キー設定** で割り当てます。\
表示は日本語と英語を選べます(**Controls → 言語**)。

## 機能

### Arcsight
- 投げる・撃つ前の軌道予測。エンダーパール、弓、クロスボウ、ポーションなどに対応しています。
- ブレを含めた着弾地点の範囲、命中する対象、飛距離
- エンダーパールのテレポート先
- 投げた後の実際の軌道
- パールハング: 止めるのに必要な描画距離と、解除に必要な描画距離

### Mob Aura
- mob の残り体力と無敵時間
- ピグリンとの交易: 怒り状態と理由、残っている金の数、交易が終わるまでの時間

### Spawner ESP
- スポナーの湧き効率と、次に湧くまでの秒数
- preemptive navigation の補助: 視界内のスポナーとチェストを、F3 の円グラフと合わせて表示
- 基準値の自動測定: 自分の PC と設定での円グラフの値を、専用のワールドで測ります

### OmniHUD
- 隠し満腹度・消耗度・燃焼時間
- 攻撃を受けた後の無敵時間
- 攻撃のチャージ・クリティカル/ダッシュ攻撃/範囲攻撃・相手までの距離
- ブロックが壊れるまでの tick 数

### Boat Ninja
- 通常の測量とボート測量の切り替え
- 同期状態・ボートの角度・要塞の特定率・補正回数
- 投げたエンダーアイが落ちる(割れる)までの時間の変更
- 精密な角度の表示

### SaveQueue
- ワールド内でのリアルタイムのセーブ・ロード

### Tweakego
- ゴーストアイテムとゴーストブロック
- One Cycle のベッドの爆発のタイミング
- 炎の高さ、水と溶岩の透明度
- ゲームスピード(スローモーション)
- 効果音ごとの音量

### SeedPicker
- 条件に合うシードを探してワールドを作り、そのまま遊べます
- オーバーワールド: 村・埋もれた宝・沈没船・ピラミッド・廃ポータル(鉄・食料・海溝・溶岩湖の数など)
- ネザー: 廃要塞の種類とバリエーション、交易の最低保証、ネザー要塞までの距離、バイオーム
- エンド: ドラゴンの向き、zero cycle の塔の高さ、スポーンの地形
- **バニラ**はバニラのシードを探します。**カスタム**はディメンションごとに別のシードを使い、チェストの中身や地形を条件に合わせて変えます
- 「次のシードで遊ぶ」キーで、条件に合う次のシードへ移れます

### Pacemaker
- 練習の目標: 区間(開始 → ゴール)、成功率・平均タイムの目標、失敗条件を決めて挑戦し、進み具合を画面に表示します
- 移動ルートの表示: 通った道を線で表示します
- 練習の記録: ランごとの区間タイム、同じシードでもう一度プレイ、区切りの時点から練習(プレイヤーの位置やワールドの状態を巻き戻します。直近 20 回分までの通しのランに対応しています)

## 保存される場所

| 内容 | 場所 |
|---|---|
| 設定 | `.minecraft/config/mcsrpractice.properties` |
| SeedPicker の条件とシード | `.minecraft/config/mcsrpractice/seedpicker/` |
| 練習の目標 | `.minecraft/mcsrpractice/missions.properties` |
| 練習の記録 | `.minecraft/mcsrpractice/runs/` |

## ビルド

Gradle を動かすには JDK 17 以上が必要です。Mod 自体は Java 8 向けにビルドされます。

```sh
./gradlew build
```

jar は `build/libs/` にできます。

## ライセンス

[MIT](LICENSE) © Acedia0331

Gradle Wrapper のファイル(`gradlew`・`gradlew.bat`・`gradle/wrapper/`)は Gradle の一部で、Apache License 2.0 で配布されています。
