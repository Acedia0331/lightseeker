package dev.acedia.mcsrpractice.gui.ui;

import dev.acedia.mcsrpractice.Lang;
import static dev.acedia.mcsrpractice.gui.ui.ProjectileScene.*;
import static dev.acedia.mcsrpractice.gui.ui.PreviewScene.clamp;
import static dev.acedia.mcsrpractice.gui.ui.PreviewScene.span;
import static dev.acedia.mcsrpractice.gui.ui.PreviewScene.argb;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.acedia.mcsrpractice.gui.ui.MobModels.Who;
import dev.acedia.mcsrpractice.gui.ui.UiModel.Preview;
import dev.acedia.mcsrpractice.projectile.ProjectileColors;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawableHelper;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.texture.SpriteAtlasTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Matrix4f;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Projectile Projection の見本(軌道線・着弾点)。横から見た 2D で、1 ブロック = 8px(16 × 12 ブロック)。
 * 投射物の飛び方はゲームと同じ計算: 毎 tick 「今の位置から位置+速さ」の線分で当たりを調べ、当たらなければ進んで
 * 速さ ×0.99・下向きに重力(パール 0.03、矢 0.05)。パールは目の 0.1 下から 1.5、引き切った矢は 3.0 で飛ぶ。
 * パールのテレポート先は、当たった tick の動く前の位置(EnderPearlEntity.onCollision)。
 * 線・枠の色は TrajectoryRenderer と同じ。
 */
final class ProjectilePreviews {
    private ProjectilePreviews() {
    }

    // ------------------------------------------------------------ カードの見本(軌道予測)

    /**
     * 川を越えて向こうの丘へ(シード 20261102 のオーバーワールド、x = -1291 の z 103〜139・高さ 58〜85)。
     * 向こう岸にトウヒが 1 本(幹を通る断面なので、木の形はそのまま)。草・花は描かない。地下の空洞は埋める。
     * 窓のすぐ右の、幹だけが長く上だけに葉のあるトウヒは、断面だと形が崩れて見えるので入れない
     */
    static final String[] RIVER = {
            ".....................................",
            ".....................................",
            ".....................................",
            ".....................................",
            ".....................................",
            ".....................................",
            ".....................................",
            ".....................................",
            ".....................................",
            ".....................................",
            ".....................................",
            ".....................................",
            "..........................eee........",
            "...........................e.........",
            "..........................epe........",
            ".........................eepee.....rr",
            "..........................epe.....rdd",
            ".........................eepee...rdss",
            "........................eeepeee..dsss",
            ".rrrrr....................epe...rssss",
            "rdddddrrr................eepee.rdssss",
            "dddddddddrr................p..rdsssss",
            "dsssssdddssrrrr............drrdssssss",
            "ssssssssssssdddr~~~~~~~~~Srddddssssss",
            "sssssssscssssdddd~~~~~~~SSdddssssssss",
            "ssssssssssssddddddd~~~~SSSdssssssssss",
            "ssssssssssssdddddddSS~SSSssssssssssss",
            "sssssssssssssddssdddddddsssssssssssss",
    };

    /**
     * 手前の岸で、木に当たる角度(28° 上)から見上げていき、木を越えて丘に届く 36° 上で止める → 投げると、
     * パールが通った所に線が伸び、丘に着くとそこへ移る。1 ブロック 3.5px
     */
    static Preview overview() {
        return (dh, m, x, y, w) -> {
            S = 3.5F;
            long t = PreviewAnims.now() % 6000L;
            try (PreviewScene s = new PreviewScene(w)) {
                int height = s.window(m, x, y, COLS, ROWS, PreviewScene.Sky.OVERWORLD);
                Terrain ter = new Terrain().data(RIVER, empty(RIVER));
                ter.draw(m);
                throwScene(m, ter, t, 3.5, 9, 400, 2600, -28, -36, true, true, Double.NaN, null);
                return height;
            }
        };
    }

    // ------------------------------------------------------------ ① 予測の軌道線

    /**
     * ネザーの溶岩の海の、島から向こう岸まで(1.16.1 のワールドから切り取った断面。シード 20261102、x = 100 の z 1〜26・高さ 26〜45)。
     * 島の木・草は描かない。断面だと溶岩の下で島が細くなって見えるので、溶岩の表面から 2〜3 マスより下は地面で埋める。
     * 奥の地形は重ねない
     */
    static final String[] LAVA_SEA = {
            "..........................",
            "..........................",
            "..........................",
            "..........................",
            "..........................",
            "CCC.......................",
            "nnnCCCC...................",
            "nnnnnnnC..................",
            "qnnnnnnnC...............CC",
            "qnnnnnnnnC............CCnn",
            "nnnnnnnnnn...........Cnnnn",
            "nnnnnnnnnnC.........Cnnnnn",
            "nnnnnnnnnnn.........nnnnnn",
            "nnnnnnnnnnn........Cnnnnnn",
            "nnnnnnnnnnnLLLLLLLLLLnnnnn",
            "nnnnnnnnnnnLLLLLLLLLLLnnnn",
            "nnnnnnnnnnnnnLLLLLnnnnnnnn",
            "nnnnnnnnnnnnnnnnnnnnnnnnnn",
            "nnnnnnnnnnnnnnnnnnnnnnnnnn",
            "nnnnnnnnnnnnnnnnnnnnnnnnnn",
    };
    static final String[] LAVA_SEA_BACK = {
            "..........................",
            "..........................",
            "..........................",
            "..........................",
            "..........................",
            "..........................",
            "..........................",
            "..........................",
            "..........................",
            "..........................",
            "..........................",
            "..........................",
            "..........................",
            "..........................",
            "..........................",
            "..........................",
            "..........................",
            "..........................",
            "..........................",
            "..........................",
    };

    /**
     * 溶岩の海に浮かぶ島の上で、溶岩を見下ろした所から向こう岸へ見上げていき、予測の線が付いてくる →
     * ほぼ水平(3° 上)で投げると線が消える(クールダウン 20 tick)→ 向こう岸へ移る(5 ダメージ)→
     * クールダウンが明けると、移った先から線がまた出る。1 ブロック 5px
     */
    static Preview predicted() {
        return (dh, m, x, y, w) -> {
            S = 5;
            long t = PreviewAnims.now() % 6000L;
            try (PreviewScene s = new PreviewScene(w)) {
                int height = s.window(m, x, y, COLS, ROWS, PreviewScene.Sky.NETHER);
                Terrain ter = new Terrain().data(LAVA_SEA, LAVA_SEA_BACK);
                ter.draw(m);
                throwScene(m, ter, t, 3.5, 14, 400, 2900, 16, -3, true, false, -3, null);
                return height;
            }
        };
    }

    // ------------------------------------------------------------ ② 実際の軌道線

    /**
     * 溶岩の海の島から、向こうの切り立った崖の上へ(シード 20261102 のネザー、x = 104 の z 7〜32・高さ 28〜47)。
     * 溶岩は縁が浅く真ん中が深いお椀の形にし、その下と崖の下にもぐり込む所は地面で埋める。崖は、面が下ほど少し前に出て、上の角が丸く地面とつながる形にする
     */
    static final String[] CLIFF = {
            "..........................",
            "..........................",
            "..........................",
            "..........................",
            "..........................",
            "..........................",
            "..........................",
            ".......................CCC",
            "......................Cnnn",
            ".....................Cnnnn",
            ".....................nnnnn",
            ".....................nnnnn",
            "C...................Cnnnnn",
            "nC..................nnnnnn",
            "nn..................nnnnnn",
            "nnC................Cnnnnnn",
            "nnnLLLLLLLLLLLLLLnnnnnnnnn",
            "nnnLLLLLLLLLLLLLLnnnnnnnnn",
            "nnnnnLLLLLLLLLLLLnnnnnnnnn",
            "nnnnnnnnLLLLLLLLnnnnnnnnnn",
    };
    static final String[] CLIFF_BACK = {
            "..........................",
            "..........................",
            "..........................",
            "..........................",
            "..........................",
            "..........................",
            "..........................",
            "..........................",
            "..........................",
            "..........................",
            "..........................",
            "..........................",
            "..........................",
            "..........................",
            "..........................",
            "..........................",
            "..........................",
            "..........................",
            "..........................",
            "..........................",
    };

    /**
     * 島の斜面で、正面を見た所から見上げていき、28° 上で投げる → パールが通った所に白い線が伸びていき、
     * パールが崖の上に着く → 線が消えて、そこへ移る。1 ブロック 5px
     */
    static Preview actual() {
        return (dh, m, x, y, w) -> {
            S = 5;
            long t = PreviewAnims.now() % 5500L;
            try (PreviewScene s = new PreviewScene(w)) {
                int height = s.window(m, x, y, COLS, ROWS, PreviewScene.Sky.NETHER);
                Terrain ter = new Terrain().data(CLIFF, CLIFF_BACK);
                ter.draw(m);
                throwScene(m, ter, t, 1.5, 7, 300, 2400, 0, -28, false, true, Double.NaN, null);
                return height;
            }
        };
    }

    // ------------------------------------------------------------ ③ 壁越し

    /**
     * ネザー要塞の塔へ、手前の岩の上から渡る(シード 20261102、z = 211 の x -241〜-213・高さ 44〜63)。
     * FORTRESS_FRONT は 1 列手前(z = 212)の、張り出した岩。投射物の飛ぶ面より手前なので当たらず、線を隠す。
     * 岩の下は地面で埋め、上の小さな浮いた岩は消す。上に空を広く取るため、全体を 5 ブロック下げて描く
     */
    static final String[] FORTRESS = {
            ".............................",
            ".............................",
            ".............................",
            ".............................",
            ".............................",
            ".............................",
            ".............................",
            ".b...........................",
            ".b...........................",
            ".b...........................",
            "bb...........................",
            "bbnnnn.......................",
            "nnnnnnn......................",
            "nnnnnnnn.........bbbbbbbbbb..",
            "nnnnnnnn.........bbbbbbbbbb..",
            "nnnnnnnn.........bbbbbbbbbb..",
            "nnnnnnnn.........bbbbbbbbbb..",
            "nnnnnnn..........bbbbbbbbbb..",
            "nnnnnnn..........bbbbbbbbbb..",
            "nnnnnnn..........bbbbbbbbbb..",
            "nnnnnnn..........bbbbbbbbbb..",
            "nnnnnnn..........bbbbbbbbbb..",
    };
    static final String[] FORTRESS_FRONT = {
            ".............................",
            ".............................",
            ".............................",
            ".............................",
            ".............................",
            ".............................",
            ".............................",
            ".......nnnnnnnnnnn...........",
            ".......nnnnnnnnnnn...........",
            ".......nnnnnnn...............",
            ".............................",
            ".............................",
            ".............................",
            ".............................",
            ".............................",
            ".............................",
            ".............................",
            ".............................",
            ".............................",
            ".............................",
            ".............................",
            ".............................",
    };

    /**
     * 岩の上で、塔との間を見下ろした所から見上げていき、5° 上で投げる。手前の張り出した岩に隠れた所も、線が薄く見える。
     * パールは弧を描いて塔の上の奥に着き、そこへ移る。1 ブロック 4.5px
     */
    static Preview throughWalls() {
        return (dh, m, x, y, w) -> {
            S = 4.5F;
            long t = PreviewAnims.now() % 5000L;
            final long throwAt = 2800;
            try (PreviewScene s = new PreviewScene(w)) {
                int height = s.window(m, x, y, COLS, ROWS, PreviewScene.Sky.NETHER);
                Terrain ter = new Terrain().data(FORTRESS, empty(FORTRESS));
                ter.draw(m);
                double pitch = aim(t, 300, throwAt - 200, 16, -5);
                Flight f = fly(Kind.PEARL, ter, 4.5, 11 + EYE, pitch, null, null, FAR);
                throwScene(m, ter, t, 4.5, 11, 300, throwAt, 16, -5, true, false, Double.NaN, null);
                // 手前の岩
                Terrain front = new Terrain().data(FORTRESS_FRONT, empty(FORTRESS_FRONT));
                front.draw(m);
                if (t < throwAt) {
                    path(m, f.points, (THROUGH_ALPHA << 24) | 0xFFFFFF);
                }
                return height;
            }
        };
    }

    /** 奥の地形なし */
    static String[] empty(String[] rows) {
        String[] out = new String[rows.length];
        java.util.Arrays.fill(out, new String(new char[rows[0].length()]).replace('\0', '.'));
        return out;
    }

    // ------------------------------------------------------------ ⑤ テレポート先

    /** ネザーの洞窟(シード 20261102、z = 291 の断面)。すぐ前が上り坂で、坂の上と天井の間が右へ抜けている */
    static final String[] CAVE = {
            "......nnnnnnnnqq",
            "................",
            "................",
            "................",
            "..........nnnnnn",
            ".......nnnnnnnnn",
            "......nnnnnnnnnn",
            ".....nnnnnnnnnnn",
            "...nnnnnnnnnnnnn",
            "nnnnnnnnnnnnnnnn",
            "nnnnnnnnnnnnnnnn",
            "nnnnnnnnnnnnnnnn",
    };
    static final String[] CAVE_BACK = {
            "................",
            "................",
            "................",
            "................",
            "................",
            "................",
            "................",
            "................",
            "................",
            "................",
            "................",
            "................",
    };

    /**
     * 洞窟で足元の坂を見た所から 45° 上(天井)まで見上げていく。テレポート先(当たる前の位置)に自分の当たり判定(0.6 × 1.8)の枠が
     * 坂を上っていき(白)、天井に当たると体が埋まって赤になる。少し止めてから、坂と天井の間を抜ける向きまで目線を下ろして投げると、
     * パールは右の外へ飛んでいき、着いた時(本物と同じ飛ぶ時間)に人が消える(画面の外へ移る)。投げる直前は当たる所が画面の外なので、枠は見えない
     */
    static Preview teleport() {
        return (dh, m, x, y, w) -> {
            S = 8;
            long t = PreviewAnims.now() % 9000L;
            final long throwAt = 4900;
            // 12° 下 → 45° 上(天井)まで見上げて少し止め、32° 上(抜ける向き)まで下ろす
            java.util.function.LongToDoubleFunction pitchAt = u -> u < 2400 ? aim(u, 300, 2200, 12, -45) : aim(u, 3000, throwAt - 200, -45, -32);
            try (PreviewScene s = new PreviewScene(w)) {
                int height = s.window(m, x, y, COLS, ROWS, PreviewScene.Sky.NETHER);
                Terrain ter = new Terrain().data(CAVE, CAVE_BACK);
                ter.draw(m);
                double pitch = pitchAt.applyAsDouble(Math.min(t, throwAt));
                Flight f = fly(Kind.PEARL, ter, 2.5, 3 + EYE, pitch, null, null, FAR);
                if (t < throwAt) {
                    path(m, f.points, LINE);
                    if (f.before != null) {
                        double bx = f.before[0], by = f.before[1];
                        double overlap = overlap(ter, bx - 0.3, by, bx + 0.3, by + 1.8);
                        rect(m, bx - 0.3, by, bx + 0.3, by + 1.8, argb(ProjectileColors.teleport(overlap)));
                    }
                }
                throwScene(m, ter, t, 2.5, 3, pitchAt, throwAt, false, false, Double.NaN, null);
                return height;
            }
        };
    }

    /** 箱のうちブロックに埋まっている割合(横から見た面積。奥行きは同じ) */
    static double overlap(Terrain t, double x0, double y0, double x1, double y1) {
        double area = 0;
        for (int c = (int) Math.floor(x0); c <= (int) Math.floor(x1); c++) {
            for (int r = (int) Math.floor(y0); r <= (int) Math.floor(y1); r++) {
                if (t.solid(c, r)) {
                    double w = Math.min(x1, c + 1) - Math.max(x0, c), h = Math.min(y1, r + 1) - Math.max(y0, r);
                    if (w > 0 && h > 0) {
                        area += w * h;
                    }
                }
            }
        }
        return area / ((x1 - x0) * (y1 - y0));
    }

    // ------------------------------------------------------------ ⑥ 着弾範囲の円(3D。SpreadPreview)

    static Preview spread() {
        return SpreadPreview.preview();
    }

    // ------------------------------------------------------------ ⑦ 命中する対象

    /** ぶれの乱数(毎フレーム同じものを使う) */
    static final double[][] NOISE = new double[400][];

    static {
        Random r = new Random(20261102L);
        for (int i = 0; i < NOISE.length; i++) {
            NOISE[i] = new double[]{r.nextGaussian(), r.nextGaussian(), r.nextGaussian()};
        }
    }

    /**
     * エンドの塔(シード 20261102、z = -25 の x 6〜37・高さ 57〜80)。一番低い黒曜石の塔(頂上 75)と、上の岩盤(クリスタルの台)
     */
    static final String[] END_PILLAR = {
            "................................",
            "................................",
            "................................",
            "................................",
            "...........................B....",
            ".........................OOOOO..",
            ".........................OOOOO..",
            ".........................OOOOO..",
            ".........................OOOOO..",
            ".........................OOOOO..",
            ".........................OOOOO..",
            ".........................OOOOO..",
            ".........................OOOOO..",
            ".........................OOOOO..",
            ".........................OOOOO..",
            ".........................OOOOO..",
            ".........................OOOOO..",
            ".........................OOOOO..",
            ".........................OOOOO..",
            ".........................OOOOO..",
            "EEEEEEEEEE...............OOOOO..",
            "EEEEEEEEEEEEEEEEEEEEEE...OOOOO..",
            "EEEEEEEEEEEEEEEEEEEEEEEEEOOOOOEE",
            "EEEEEEEEEEEEEEEEEEEEEEEEEOOOOOEE",
    };

    static final Identifier END_CRYSTAL_ITEM = id("item/end_crystal");

    /**
     * エンドの島で弓を引き切り、塔の側面を見た所から見上げていく。線がクリスタルに当たると、ぶれを入れて当たる割合で
     * 枠の色が黄(当たりにくい)→ 赤(当たりやすい)になる(ProjectileColors.entity)→ 放つと矢が当たってクリスタルが爆発する。
     * 矢はゲームと同じ速さ(3.0)・重力(0.05)。1 ブロック 4px
     */
    static Preview entity() {
        return (dh, m, x, y, w) -> {
            S = 4;
            long t = PreviewAnims.now() % 5600L;
            final long shootAt = 3300;
            final double px = 8.5, feet = 4, cx = 27.5;
            // エンドクリスタル(2 × 2)。岩盤の上(高さ 76〜78)
            Box crystal = new Box(cx - 1, 19, cx + 1, 21, -1, 1);
            Terrain ter = new Terrain().data(END_PILLAR, empty(END_PILLAR));
            try (PreviewScene s = new PreviewScene(w)) {
                int height = s.window(m, x, y, COLS, ROWS, PreviewScene.Sky.END);
                ter.draw(m);
                double pitch = aim(Math.min(t, shootAt), 300, shootAt - 400, -20, -43);
                Flight f = fly(Kind.ARROW, ter, px, feet + EYE, pitch, null, crystal);
                long hitAt = shootAt + (long) (duration(f) * 50);
                boolean exploded = f.entity && t >= hitAt;
                if (!exploded) {
                    // クリスタル(上下にゆっくり揺れる)
                    float bob = (float) (Math.sin(t / 1000.0 * 4) * 0.25);
                    float size = 2 * S;
                    sprite(m, END_CRYSTAL_ITEM, sx(cx) - size / 2, sy(20 + bob) - size / 2, size, 0xFFFFFF);
                }
                if (t < shootAt) {
                    path(m, f.points, LINE);
                    if (f.entity) {
                        int hits = 0;
                        for (double[] n : NOISE) {
                            if (fly(Kind.ARROW, ter, px, feet + EYE, pitch, n, crystal).entity) {
                                hits++;
                            }
                        }
                        double chance = hits / (double) NOISE.length;
                        rect(m, crystal.x0, crystal.y0, crystal.x1, crystal.y1, argb(ProjectileColors.entity(chance)));
                    }
                } else if (t < hitAt) {
                    // 飛んでいる矢(向きに沿った短い線)
                    double k = (t - shootAt) / 50.0;
                    double[] a = at(f, k), b = at(f, Math.max(0, k - 0.3));
                    line(m, b[0], b[1], a[0], a[1], 0xFF8A6A40, 1);
                }
                if (exploded) {
                    double e = (t - hitAt) / 800.0;
                    s.explosion(m, sx(cx) - 4, sy(20) + 2, 16, e);
                    s.explosion(m, sx(cx) + 4, sy(20) - 3, 20, e - 0.08);
                    s.explosion(m, sx(cx), sy(20), 24, e - 0.16);
                }
                archer(m, px, feet, pitch);
                return height;
            }
        };
    }

    // ------------------------------------------------------------ パールハング

    /** TrajectoryRenderer の HANG(止まる所の枠と、解除されたら飛ぶ先の線) */
    static final int HANG = 0xFFC85AFF;
    /** 読み込まれていない(エンティティが動かない)チャンクに重ねる色 */
    static final int FROZEN = 0x58A8D8FF;

    /**
     * 溶岩の海(予測の軌道線と同じ断面)を、投げる側の島を 3 ブロック下げ、向こう岸の溶岩より上を 2 ブロック上げたもの
     */
    static final String[] HANG_SEA = {
            "..........................",
            "..........................",
            "..........................",
            "..........................",
            "..........................",
            "..........................",
            "........................CC",
            "......................CCnn",
            "CCC..................Cnnnn",
            "nnnCCCC.............Cnnnnn",
            "nnnnnnnC............nnnnnn",
            "qnnnnnnnC..........Cnnnnnn",
            "qnnnnnnnnC.........nnnnnnn",
            "nnnnnnnnnn.........nnnnnnn",
            "nnnnnnnnnnCLLLLLLLLLLnnnnn",
            "nnnnnnnnnnnLLLLLLLLLLLnnnn",
            "nnnnnnnnnnnnnLLLLLnnnnnnnn",
            "nnnnnnnnnnnnnnnnnnnnnnnnnn",
            "nnnnnnnnnnnnnnnnnnnnnnnnnn",
            "nnnnnnnnnnnnnnnnnnnnnnnnnn",
    };

    /**
     * 島から向こう岸へ 14° 上で投げる → パールが z = 16 のチャンクの境目を越えた所で F3+Shift+F(描画距離 4)→
     * 境目から先が動かないチャンクになり(青白く重ねる)、パールが止まる。止まる所に紫の枠と、
     * ホットバーの右に「ハング中 ×1 解除: 描画距離 5 以上」→ 少しして F3+F(描画距離 5)で、パールが動き出して向こう岸へ移る。1 ブロック 5px
     */
    static Preview hang() {
        return (dh, m, x, y, w) -> {
            S = 5;
            long t = PreviewAnims.now() % 7000L;
            final long throwAt = 1500, frozenFor = 2500;
            final double boundary = 15, px = 3.5, feet = 11, pitch = -14;
            Terrain ter = new Terrain().data(HANG_SEA, empty(HANG_SEA));
            try (PreviewScene s = new PreviewScene(w)) {
                int height = s.window(m, x, y, COLS, ROWS, PreviewScene.Sky.NETHER);
                ter.draw(m);
                Flight f = fly(Kind.PEARL, ter, px, feet + EYE, pitch, null, null, FAR);
                // 境目を越えた最初の tick で描画距離を下げる
                int hangIdx = 0;
                while (hangIdx < f.points.size() - 1 && f.points.get(hangIdx)[0] < boundary) {
                    hangIdx++;
                }
                final long downAt = throwAt + hangIdx * 50L, upAt = downAt + frozenFor;
                boolean frozen = t >= downAt && t < upAt;
                long landAt = throwAt + (long) (duration(f) * 50) + frozenFor;
                boolean moved = t >= landAt && f.before != null;
                // パール
                if (t < throwAt) {
                    path(m, f.points, LINE);
                } else if (t < landAt) {
                    if (frozen) {
                        pearl(m, f.points.get(hangIdx));
                        hangBox(m, f.points.get(hangIdx));
                    } else {
                        double k = (t - throwAt) / 50.0;
                        pearl(m, at(f, t >= upAt ? k - frozenFor / 50.0 : k));
                    }
                }
                // 読み込まれていないチャンク
                if (frozen) {
                    MobModels.fill(m, sx(boundary), 0, W, H, FROZEN);
                }
                double ppx = moved ? f.before[0] : px, pfeet = moved ? settle(ter, f.before, t - landAt) : feet;
                pearlThrower(m, ppx, pfeet, moved ? 0 : pitch, span(t, throwAt - 150, throwAt + 150), moved && t - landAt < 500);
                // ホットバーの右の文字と、F3+Shift+F・F3+F のチャット(見本の幅に入るよう小さく)
                if (frozen) {
                    hud(m, "§dハング中 ×1 §7解除: 描画距離 5 以上");
                }
                if (t >= downAt && t < downAt + 2000) {
                    renderChat(m, 4);
                } else if (t >= upAt && t < upAt + 2000) {
                    renderChat(m, 5);
                }
                return height;
            }
        };
    }

    /** 止まる所の枠(TrajectoryRenderer.drawHangBox: 横 0.6、下 0.15・上 0.45) */
    static void hangBox(MatrixStack m, double[] p) {
        rect(m, p[0] - 0.3, p[1] - 0.15, p[0] + 0.3, p[1] + 0.45, HANG);
    }

    /** ホットバーの右の 1 段上の文字(TrajectoryHud)。見本の下の方に半分の大きさで */
    static void hud(MatrixStack m, String text) {
        text = Lang.t(text);
        net.minecraft.client.font.TextRenderer tr = mc().textRenderer;
        PreviewScene.flat();
        RenderSystem.depthMask(true);
        RenderSystem.clear(org.lwjgl.opengl.GL11.GL_DEPTH_BUFFER_BIT, MinecraftClient.IS_SYSTEM_MAC);
        m.push();
        m.translate(3, H - 8, 400);
        m.scale(0.5F, 0.5F, 1);
        tr.drawWithShadow(m, text, 0, 0, 0xFFFFFF);
        m.pop();
    }

    /** F3+F・F3+Shift+F の後のチャット(debugWarn: 黄色の太字の「[デバッグ]:」+ 本文)。見本の幅に入るよう半分の大きさ */
    static void renderChat(MatrixStack m, int distance) {
        net.minecraft.client.font.TextRenderer tr = mc().textRenderer;
        net.minecraft.text.MutableText text = new net.minecraft.text.LiteralText("")
                .append(new net.minecraft.text.TranslatableText("debug.prefix").formatted(net.minecraft.util.Formatting.YELLOW, net.minecraft.util.Formatting.BOLD))
                .append(" ").append(new net.minecraft.text.TranslatableText("debug.cycle_renderdistance.message", distance));
        PreviewScene.flat();
        RenderSystem.depthMask(true);
        RenderSystem.clear(org.lwjgl.opengl.GL11.GL_DEPTH_BUFFER_BIT, MinecraftClient.IS_SYSTEM_MAC);
        m.push();
        m.translate(3, 3, 400);
        m.scale(0.5F, 0.5F, 1);
        DrawableHelper.fill(m, -2, -1, tr.getWidth(text) + 2, 9, 0x80000000);
        tr.drawWithShadow(m, text, 0, 0, 0xFFFFFF);
        m.pop();
    }
}
