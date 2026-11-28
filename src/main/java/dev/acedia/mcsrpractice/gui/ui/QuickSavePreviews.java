package dev.acedia.mcsrpractice.gui.ui;

import dev.acedia.mcsrpractice.Lang;
import static dev.acedia.mcsrpractice.gui.ui.PreviewScene.clamp;
import static dev.acedia.mcsrpractice.gui.ui.PreviewScene.span;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.acedia.mcsrpractice.gui.ui.MobModels.Who;
import dev.acedia.mcsrpractice.gui.ui.UiModel.Preview;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawableHelper;
import net.minecraft.client.texture.SpriteAtlasTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.text.LiteralText;
import net.minecraft.util.Identifier;

/**
 * SaveQueue の見本。クイックセーブ → 石の斧で原木を掘る → クリーパーに爆破されて吹き飛ぶ → クイックロードで一瞬でセーブした時に戻る
 * → 今度は振り返って、斧と剣のクリティカルでクリーパーを倒す。
 * 下に防具・ハート・ホットバー(OmniHUD の見本と同じ)、アクションバーに QuickSave と同じ文字。
 * ダメージは Explosion.collectBlocksAndDamageEntities と同じ計算(イージー・鉄の防具一式)。吹き飛ぶ強さだけ、木を越えないよう半分にしている。
 */
final class QuickSavePreviews {
    private QuickSavePreviews() {
    }

    private static final int COLS = 8, ROWS = 6;
    private static final int W = COLS * 16, H = ROWS * 16;
    /** 地面の高さ(足元)。HUD は OmniHUD の見本(高さ 96)と同じ並びを下へずらして描く。高さを 8→6 マスにした(他の見本と同じ 4:3。上の空を詰めた) */
    private static final int FEET = H - 44, HUD_DY = H - OmniScene.H;

    private static final Identifier GRASS = id("block/grass_block_side");
    private static final Identifier DIRT = id("block/dirt");
    private static final Identifier LOG = id("block/oak_log");
    private static final Identifier LEAVES = id("block/oak_leaves");
    private static final ItemStack AXE = new ItemStack(Items.STONE_AXE);
    private static final ItemStack LOG_ITEM = new ItemStack(Items.OAK_LOG);

    /**
     * 時刻(ms)。原木から 3 ブロックの所から 1 ブロックまで歩く(4.317 ブロック/秒)→ セーブ → 一番下の原木の真ん中に目線を合わせて掘る
     * (石の斧で 15 tick)→ 目線を 2 つ目の原木へ動かして掘り始める(落ちた原木は 10 tick 後に拾う)→ 掘っている途中で爆発 → ロード
     * → 振り返って、跳んで落ちながら石の斧のフルチャージ(クリティカル)→ 石の剣に持ち替えて、近づいて同じく剣のフルチャージ → クリーパーが倒れる → 最初に戻る。
     * 歩き終わり〜1 つ目を掘り始める・1 つ目を掘り終わり〜2 つ目を掘り始めるの間を半分に
     * さらに短く(518 → 250 ms、450 → 250 ms)。1 つ目の原木へは歩きながら目線を下げ始め、止まったところで合う
     */
    private static final long WALK_FROM = 1100, WALK_TO = WALK_FROM + 463, SAVE = WALK_TO + 120,
            LOOK1 = WALK_TO - 200, MINE1 = WALK_TO + 250, MINE1_TO = MINE1 + 750, MINE2 = MINE1_TO + 250, PICKUP = MINE1_TO + 500,
            BLAST = MINE2 + 500, LOAD = BLAST + 1940;
    /** 目線を動かす時間(エンダーアイを目で追うように、少しずつ)。LOOK1_MS は歩きながら 1 つ目へ、LOOK2_MS は 2 つ目へ */
    private static final long LOOK_MS = 350, LOOK1_MS = 450, LOOK2_MS = 230;
    /**
     * ロードした後(LOAD からの ms)。斧(攻撃速度 0.8 = 25 tick)はロードの時点でたまっている。
     * 跳んで(初速 0.42)8 tick 目(落ちている途中)で当てるとクリティカル(1.5 倍): 石の斧 9 → 13.5。
     * 持ち替えると溜め直し(石の剣は攻撃速度 1.6 = 12.5 tick)。剣 5 → 7.5、合わせて 21 でクリーパー(体力 20)が倒れる。
     * 当たるとノックバック(見本では横 0.2、上へ 0.4)。死んで 20 tick で倒れきって消える
     */
    private static final long TURN_FROM = 100, TURN_TO = 450, JUMP1 = 350, HIT1 = JUMP1 + 400, SWITCH = HIT1 + 100,
            APPROACH_FROM = SWITCH + 50, APPROACH_TO = APPROACH_FROM + 350, JUMP2 = 1100, HIT2 = JUMP2 + 400,
            DEAD = HIT2 + 1000, AFTER = DEAD + 500;
    private static final long PERIOD = LOAD + AFTER;
    /** 原木(3 つ積んだ下から 2 つを掘る)と人の位置(px)。人は原木から 3 ブロック → 1 ブロック */
    private static final float LOG_X = 112, START_X = LOG_X - 3 * 16, PLAYER_X = LOG_X - 16;
    /** ロードした後に近づく距離(px)。歩き 4.317 ブロック/秒で 350ms */
    private static final float APPROACH = 24;
    /** クリーパー: 左から 0.088 ブロック/tick(28px/秒)で歩いてきて、人から 1.475 ブロックで止まり、30 tick で爆発 */
    private static final float BLAST_X = PLAYER_X - 1.475F * 16, CREEPER_X0 = -16;
    private static final long CREEPER_STOP = BLAST - 1500;
    private static final double CREEPER_PX_MS = 28 / 1000.0;
    private static final ItemStack SWORD = new ItemStack(Items.STONE_SWORD);
    /** 目の高さ・クリーパーの真ん中の高さ(ブロック) */
    private static final double EYE = 1.62, CREEPER_MID = 0.85;
    /** 人の半分の幅(0.3 ブロック)。吹き飛んでも、残った原木より右へは行かない */
    private static final float HALF = 0.3F * 16;
    /** 爆発でえぐれる半円の半径(ブロック)。ブロックの中心がこの内側ならなくなる */
    private static final double CRATER_R = 2.2;
    /** ロードで戻るブロックの数(えぐれた地面 + 掘った原木) */
    private static final int RESTORED = craterCount() + 1;

    /**
     * 爆発のダメージ(Explosion: 影響 = 1 - 距離/6、(int)((影響^2 + 影響)/2 * 7 * 6 + 1))= 28。
     * イージーで 28/2 + 1 = 15、鉄の防具一式(防御 15)で 15 * (1 - (15 - 15/2)/25) = 10.5 → 体力 9.5(ハートは切り上げて 10)
     */
    private static final int HEALTH_AFTER = 10, ARMOR = 15;

    private static MinecraftClient mc() {
        return MinecraftClient.getInstance();
    }

    private static Identifier id(String path) {
        return new Identifier("minecraft", path);
    }

    private static void sprite(MatrixStack m, Identifier id, float x, float y, float size) {
        PreviewScene.flat();
        mc().getTextureManager().bindTexture(SpriteAtlasTexture.BLOCK_ATLAS_TEX);
        RenderSystem.disableAlphaTest();
        m.push();
        m.translate(x, y, 0);
        m.scale(size / 16.0F, size / 16.0F, 1);
        DrawableHelper.drawSprite(m, 0, 0, 0, 16, 16, mc().getSpriteAtlas(SpriteAtlasTexture.BLOCK_ATLAS_TEX).apply(id));
        m.pop();
        RenderSystem.enableAlphaTest();
        RenderSystem.color4f(1, 1, 1, 1);
    }

    private static boolean crater(int col, int row) {
        double dx = (col * 16 + 8 - BLAST_X) / 16.0, dy = row + 0.5;
        return dx * dx + dy * dy < CRATER_R * CRATER_R;
    }

    private static int craterCount() {
        int n = 0;
        for (int c = -1; c <= COLS; c++) {
            for (int r = 0; r < 3; r++) {
                if (crater(c, r)) {
                    n++;
                }
            }
        }
        return n;
    }

    /**
     * 爆発で吹き飛ぶ人の {x のずれ, 高さ}(ブロック)。爆心から 1.475 ブロック、向きは爆心から目(1.62 上)へ、
     * 強さは影響 0.754 の半分。足元の草はなくなるので 1 ブロック下(穴の底)まで落ちる。
     * 右は残った原木と穴の壁で止まる。空中 0.91・地上 0.546 の減速と重力 0.08(LivingEntity.travel)
     */
    private static double[] blown(double ticks) {
        double dx = 1.475, dy = 1.62, d = Math.sqrt(dx * dx + dy * dy);
        double impact = (1 - 1.475 / 6) * 0.5;
        double vx = dx / d * impact, vy = dy / d * impact;
        double maxX = (LOG_X - HALF - PLAYER_X) / 16.0, floor = -1;
        double x = 0, y = 0;
        boolean ground = false;
        int whole = (int) Math.floor(ticks);
        double px = 0, py = 0;
        for (int i = 0; i <= whole; i++) {
            px = x;
            py = y;
            x += vx;
            y += vy;
            if (x >= maxX) {
                x = maxX;
                vx = 0;
            }
            if (y <= floor) {
                y = floor;
                vy = 0;
                ground = true;
            }
            vy = ground ? 0 : (vy - 0.08) * 0.98;
            vx *= ground ? 0.546 : 0.91;
        }
        double f = ticks - whole;
        return new double[]{px + (x - px) * f, py + (y - py) * f};
    }

    /**
     * アクションバー(InGameHud: 画面の下から 68、影なし、60 tick 表示して最後の 20 tick で消える)。
     * 1 行だと見本の幅に入らないので、名前と(数)の 2 行に分ける。
     * 見本は小さく空の上では読めないので、バニラの「背景の不透明度」を全部の文字に付けたとき(drawTextBackground)と同じ黒い帯を敷く
     */
    private static void actionBar(MatrixStack m, String name, String counts, long since) {
        name = Lang.t(name);
        counts = Lang.t(counts);
        if (since < 0) {
            return;
        }
        double remaining = 60 - since / 50.0;
        int alpha = (int) Math.min(255, remaining * 255 / 20);
        if (alpha <= 8) {
            return;
        }
        TextRenderer tr = mc().textRenderer;
        LiteralText a = new LiteralText(name), b = new LiteralText(counts);
        PreviewScene.flat();
        // 人のモデルが書いた奥行きで文字が隠れないように消す
        RenderSystem.depthMask(true);
        RenderSystem.clear(org.lwjgl.opengl.GL11.GL_DEPTH_BUFFER_BIT, MinecraftClient.IS_SYSTEM_MAC);
        float sc = Math.min(0.75F, (W - 6) / (float) Math.max(tr.getWidth(a), tr.getWidth(b)));
        m.push();
        m.translate(W / 2.0F, H - 68, 400);
        m.scale(sc, sc, 1);
        int bg = ((int) (0x80 * alpha / 255.0)) << 24;
        DrawableHelper.fill(m, -tr.getWidth(a) / 2 - 2, -12, tr.getWidth(a) / 2 + 2, -1, bg);
        DrawableHelper.fill(m, -tr.getWidth(b) / 2 - 2, -1, tr.getWidth(b) / 2 + 2, 10, bg);
        tr.draw(m, a, -tr.getWidth(a) / 2.0F, -10, 0xFFFFFF | (alpha << 24));
        tr.draw(m, b, -tr.getWidth(b) / 2.0F, 1, 0xFFFFFF | (alpha << 24));
        m.pop();
    }

    /** 防具の値(InGameHud: ハートの 10 上。2 で 1 つ、1 で半分) */
    private static void armorBar(MatrixStack m, int armor) {
        PreviewScene.flat();
        mc().getTextureManager().bindTexture(DrawableHelper.GUI_ICONS_TEXTURE);
        for (int i = 0; i < 10; i++) {
            int u = i * 2 + 1 < armor ? 34 : i * 2 + 1 == armor ? 25 : 16;
            DrawableHelper.drawTexture(m, OmniScene.LEFT + i * 8, OmniScene.BASE - 10, 0, u, 9, 9, 9, 256, 256);
        }
    }

    /** 0〜1 をなめらかに */
    private static double ease(double v) {
        v = clamp(v);
        return v * v * (3 - 2 * v);
    }

    /** 見下ろす角度(ラジアン。下が正)。目から (dx, dy) ブロック(dy は目より下が正) */
    private static double pitch(double dx, double dy) {
        return Math.atan2(dy, Math.abs(dx));
    }

    /** 1 つ目(一番下)・2 つ目の原木の真ん中を見る角度 */
    private static final double PITCH1 = pitch((LOG_X + 8 - PLAYER_X) / 16.0, EYE - 0.5),
            PITCH2 = pitch((LOG_X + 8 - PLAYER_X) / 16.0, EYE - 1.5);

    /** 前半(セーブ〜爆発)の頭の角度。目線は少しずつ動かす */
    private static double headFirst(long t) {
        if (t < LOOK1) {
            return 0;
        }
        if (t < MINE1_TO) {
            return PITCH1 * ease((t - LOOK1) / (double) LOOK1_MS);
        }
        return PITCH1 + (PITCH2 - PITCH1) * ease((t - MINE1_TO) / (double) LOOK2_MS);
    }

    /** 跳んだ高さ(ブロック)。初速 0.42、重力 0.08・空気 0.98(LivingEntity.jump / travel) */
    private static double jump(double ticks) {
        if (ticks <= 0) {
            return 0;
        }
        double y = 0, v = 0.42, py = 0;
        int whole = (int) Math.floor(ticks);
        for (int i = 0; i <= whole; i++) {
            py = y;
            y += v;
            v = (v - 0.08) * 0.98;
            if (y <= 0) {
                return 0;
            }
        }
        double f = ticks - whole;
        return Math.max(0, py + (y - py) * f);
    }

    /**
     * 当たったクリーパーの {後ろへのずれ, 高さ}(ブロック)。ノックバックは上 0.4(LivingEntity.takeKnockback)、
     * 横は見本では半分の 0.2(ゲームの 0.4 だと飛びすぎて見える)。空中 0.91・地上 0.546 の減速と重力 0.08
     */
    private static double[] knock(double ticks) {
        if (ticks <= 0) {
            return new double[]{0, 0};
        }
        double x = 0, y = 0, vx = 0.2, vy = 0.4, px = 0, py = 0;
        boolean ground = false;
        int whole = (int) Math.floor(ticks);
        for (int i = 0; i <= whole; i++) {
            px = x;
            py = y;
            x += vx;
            y += vy;
            if (y <= 0) {
                y = 0;
                vy = 0;
                ground = true;
            }
            vy = ground ? 0 : (vy - 0.08) * 0.98;
            vx *= ground ? 0.546 : 0.91;
        }
        double f = ticks - whole;
        return new double[]{px + (x - px) * f, py + (y - py) * f};
    }

    /** クリーパーが歩いてきた位置(px)。g = 前半の時刻 */
    private static float creeperWalkX(long g) {
        return (float) Math.min(BLAST_X, CREEPER_X0 + g * CREEPER_PX_MS
                + (BLAST_X - CREEPER_X0 - CREEPER_STOP * CREEPER_PX_MS));
    }

    /** 振った腕の角度(振り始めから 300ms) */
    private static double swingArm(long since) {
        if (since < 0 || since >= 300) {
            return 0;
        }
        return -Math.sin(Math.sqrt(since / 300.0) * Math.PI) * 1.6;
    }

    /** カードの見本 */
    static Preview card() {
        return (dh, m, x, y, w) -> {
            long now = PreviewAnims.now() % PERIOD;
            boolean loaded = now >= LOAD;
            long p = now - LOAD; // ロードした後の時刻
            // ロードした後は、セーブした瞬間から続きが進む(前半の時刻にすると SAVE + p)
            long t = loaded ? SAVE : now;
            try (PreviewScene s = new PreviewScene(w)) {
                int height = s.window(m, x, y, COLS, ROWS, PreviewScene.Sky.OVERWORLD);
                boolean blasted = !loaded && t >= BLAST;
                m.push();
                // 地面(爆発で半円にえぐれる)
                for (int c = -4; c <= COLS; c++) {
                    for (int r = 0; r < 3; r++) {
                        if (!(blasted && crater(c, r))) {
                            sprite(m, r == 0 ? GRASS : DIRT, c * 16, FEET + r * 16, 16);
                        }
                    }
                }
                // 木: 原木を縦に 3 つ、一番上の原木の上から葉(5 マス、その上に 3 マス)
                for (int c = -2; c <= 2; c++) {
                    s.block(m, LEAVES, LOG_X + c * 16, FEET - 64, 1);
                }
                for (int c = -1; c <= 1; c++) {
                    s.block(m, LEAVES, LOG_X + c * 16, FEET - 80, 1);
                }
                sprite(m, LOG, LOG_X, FEET - 48, 16);
                sprite(m, LOG, LOG_X, FEET - 32, 16);
                if (t >= MINE2 && t < BLAST) {
                    int stage = (int) Math.min(9, span(t, MINE2, MINE2 + 750) * 10);
                    sprite(m, id("block/destroy_stage_" + stage), LOG_X, FEET - 32, 16);
                }
                boolean logGone = t >= MINE1_TO;
                if (!logGone) {
                    sprite(m, LOG, LOG_X, FEET - 16, 16);
                    if (t >= MINE1) {
                        int stage = (int) Math.min(9, span(t, MINE1, MINE1_TO) * 10);
                        sprite(m, id("block/destroy_stage_" + stage), LOG_X, FEET - 16, 16);
                    }
                }
                // 落ちた原木: 掘れた場所で跳ねて、拾うと人の方へ吸い込まれる
                if (logGone && t < PICKUP) {
                    double pk = span(t, PICKUP - 150, PICKUP);
                    float ix = (float) (LOG_X + 8 + (PLAYER_X - LOG_X - 8) * pk);
                    float iy = (float) (FEET - 4 - Math.abs(Math.sin((t - MINE1_TO) / 250.0)) * 2 - pk * 10);
                    MobModels.item(m, LOG_ITEM, ix, iy, 8);
                }

                // 人の位置
                float px;
                float feet;
                if (loaded) {
                    px = PLAYER_X - (float) (span(p, APPROACH_FROM, APPROACH_TO) * APPROACH);
                    double jy = p >= JUMP2 ? jump((p - JUMP2) / 50.0) : jump((p - JUMP1) / 50.0);
                    feet = (float) (FEET - jy * 16);
                } else {
                    double[] b = blasted ? blown((t - BLAST) / 50.0) : new double[]{0, 0};
                    px = (float) (START_X + (PLAYER_X - START_X) * span(t, WALK_FROM, WALK_TO) + b[0] * 16);
                    feet = (float) (FEET - b[1] * 16);
                }

                // クリーパー
                long g = loaded ? SAVE + p : t; // 前半の時刻(ロードした後はセーブの時点から続き)
                if (loaded) {
                    double[] k1 = knock((p - HIT1) / 50.0), k2 = knock((p - HIT2) / 50.0);
                    float cx = creeperWalkX(g) - (float) ((k1[0] + k2[0]) * 16);
                    float cfeet = (float) (FEET - (k1[1] + k2[1]) * 16);
                    // 30 tick の導火線は止まった所から。死んだらそこで止まる
                    double fuse = clamp((Math.min(p, HIT2) + SAVE - CREEPER_STOP) / 1500.0);
                    double white = fuse > 0 && ((int) (fuse * 10)) % 2 == 1 ? Math.max(0.5, Math.min(1, fuse)) : 0;
                    boolean hurt = p >= HIT1 && p < HIT1 + 500 || p >= HIT2;
                    // 死んで倒れる角度(LivingEntityRenderer: sqrt((死んでからの tick - 1) / 20 * 1.6) * 90、最大 90)
                    double deadTicks = (p - HIT2) / 50.0;
                    double tilt = p >= HIT2 ? Math.min(1, Math.sqrt(Math.max(0, (deadTicks - 1) / 20 * 1.6))) * 90 : 0;
                    if (p < DEAD) {
                        s.model(m, PreviewScene.Kind.CREEPER, cx, cfeet, true,
                                new PreviewScene.Pose(g < CREEPER_STOP ? g / 1000.0 * 1.6 : 0, 0, hurt, white, fuse * fuse * fuse).tilt(tilt));
                    }
                    s.crit(m, cx, cfeet - 14, (p - HIT1) / 400.0);
                    s.crit(m, cx, cfeet - 14, (p - HIT2) / 400.0);
                    s.poof(m, cx - 8, cfeet - 6, (p - DEAD) / 500.0);
                } else if (t < BLAST) {
                    float cx = creeperWalkX(t);
                    double fuse = clamp((t - CREEPER_STOP) / 1500.0);
                    // CreeperEntityRenderer: 白は (int)(f*10) が奇数のとき、膨らみは f^3
                    double white = fuse > 0 && ((int) (fuse * 10)) % 2 == 1 ? Math.max(0.5, Math.min(1, fuse)) : 0;
                    s.model(m, PreviewScene.Kind.CREEPER, cx, FEET, true,
                            new PreviewScene.Pose(t < CREEPER_STOP ? t / 1000.0 * 1.6 : 0, 0, false, white, fuse * fuse * fuse));
                }

                // 人(鉄の防具一式)
                MobModels.Pose pose = MobModels.pose().iron(true);
                double arm = -Math.PI / 10;
                double head;
                if (loaded) {
                    // 振り返る(体を回す)。目線はロードした時の向きから、クリーパーの真ん中へ少しずつ
                    double turn = ease((p - TURN_FROM) / (double) (TURN_TO - TURN_FROM)) * 180;
                    pose.turn(turn).holdRight(p >= SWITCH ? SWORD : AXE);
                    double[] k1 = knock((p - HIT1) / 50.0), k2 = knock((p - HIT2) / 50.0);
                    float cx = creeperWalkX(g) - (float) ((k1[0] + k2[0]) * 16);
                    double eyeY = (FEET - feet) / 16.0 + EYE;
                    double target = pitch((px - cx) / 16.0, eyeY - (k1[1] + k2[1] + CREEPER_MID));
                    double from = headFirst(SAVE);
                    head = from + (target - from) * ease((p - TURN_FROM) / (double) LOOK_MS);
                    if (p >= APPROACH_FROM && p < APPROACH_TO) {
                        pose.walk((p - APPROACH_FROM) / 1000.0 * 2.2);
                    } else {
                        pose.still();
                    }
                    arm += swingArm(p - HIT1) + swingArm(p - HIT2);
                } else {
                    pose.holdRight(AXE);
                    if (t >= WALK_FROM && t < WALK_TO) {
                        pose.walk((t - WALK_FROM) / 1000.0 * 2.2);
                    } else {
                        pose.still();
                    }
                    long mineFrom = t >= MINE2 && t < BLAST ? MINE2 : t >= MINE1 && t < MINE1_TO ? MINE1 : -1;
                    if (mineFrom >= 0) {
                        double sw = ((t - mineFrom) % 300) / 300.0;
                        arm -= Math.sin(Math.sqrt(sw) * Math.PI) * 1.6;
                    }
                    head = headFirst(t);
                }
                pose.right(arm).left(0).head(head).hurt(blasted && t - BLAST < 500);
                MobModels.biped(m, Who.PLAYER, px, feet, true, pose);
                // 爆発の煙
                if (blasted) {
                    double e = (t - BLAST) / 800.0;
                    s.explosion(m, BLAST_X - 6, FEET - 4, 24, e);
                    s.explosion(m, BLAST_X + 6, FEET, 28, e - 0.08);
                    s.explosion(m, BLAST_X, FEET - 12, 32, e - 0.16);
                }
                m.pop();
                // HUD: 防具・ハート・ホットバー(石の斧、拾った原木、石の剣)
                m.push();
                m.translate(0, HUD_DY, 0);
                int sel = loaded && p >= SWITCH ? 2 : 0;
                OmniScene.hotbar(m, OmniScene.LEFT, new ItemStack[]{AXE, !loaded && t >= PICKUP ? LOG_ITEM : ItemStack.EMPTY, SWORD}, sel);
                armorBar(m, ARMOR);
                long since = t - BLAST;
                boolean blink = blasted && since < 1000 && ((1000 - since) / 150) % 2 == 1;
                OmniScene.hearts(m, blasted ? HEALTH_AFTER : 20, 20, blink, false);
                m.pop();
                // アクションバー(QuickSave と同じ文字)
                if (loaded) {
                    actionBar(m, "§bクイックロード", Lang.t("§7(ブロック %s / エンティティ 1)", RESTORED), now - LOAD);
                } else {
                    actionBar(m, "§bクイックセーブ", "§7(エンティティ 1 / ブロックエンティティ 0)", now - SAVE);
                }
                return height;
            }
        };
    }
}
