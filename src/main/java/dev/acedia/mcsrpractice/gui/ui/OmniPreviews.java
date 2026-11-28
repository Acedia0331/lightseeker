package dev.acedia.mcsrpractice.gui.ui;

import static dev.acedia.mcsrpractice.gui.ui.OmniScene.*;
import static dev.acedia.mcsrpractice.gui.ui.PreviewScene.clamp;
import static dev.acedia.mcsrpractice.gui.ui.PreviewScene.span;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.acedia.mcsrpractice.gui.ui.MobModels.Who;
import dev.acedia.mcsrpractice.gui.ui.UiModel.Preview;
import dev.acedia.mcsrpractice.state.IconHud;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawableHelper;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.texture.SpriteAtlasTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.util.math.Vector4f;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Matrix4f;
import org.lwjgl.opengl.GL11;

import java.util.Random;

/**
 * OmniHUD の見本。上は横から見た場面(本物のモデル・ブロック・粒子)、下は実際の HUD を画面の下の端を切り抜いたように描く。
 * HUD はバニラ(InGameHud.renderStatusBars・renderHotbar)と IconHud と同じ絵・色・位置関係で描く。
 */
final class OmniPreviews {
    private OmniPreviews() {
    }

    // ------------------------------------------------------------ ① 隠し満腹度

    /**
     * 0.5 秒立つ → パンを食べる(32 tick)→ 食料が 15 → 20、隠し満腹度が 0 → 6(金の縁 3 つ)
     * → ダッシュジャンプで走ると、金の縁が左から 1 つずつ消え、全部消えてから食料が減る。
     * 減る速さは早送り(実際は消耗度 4 で 1 減る。ダッシュジャンプで約 4 秒に 1)
     */
    static Preview saturation() {
        return (dh, m, x, y, w) -> {
            long t = at(7800L);
            try (PreviewScene s = new PreviewScene(w)) {
                int height = s.window(m, x, y, COLS, ROWS, PreviewScene.Sky.OVERWORLD);
                final long eat = 500, ate = eat + 1600, run = ate + 500, runEnd = run + 4200;
                double scroll = t < run ? 0 : (Math.min(t, runEnd) - run) / 1000.0 * SPRINT_JUMP * 16;
                ground(m, scroll);
                float px = 40;
                double lift = 0;
                if (t >= run && t < runEnd) {
                    double ticks = (t - run) / 50.0;
                    lift = jumpHeight(ticks % JUMP_TICKS);
                }
                boolean eating = t >= eat && t < ate;
                double sec = (t - run) / 1000.0;
                player(m, px, (float) (FEET - lift * 16), sec, t >= run && t < runEnd ? SPRINT_JUMP : 0, BREAD, false, eating);
                if (eating) {
                    crumbs(m, px + 4, FEET - 26, (t - eat) / 50.0);
                }
                // 食料と隠し満腹度
                int food = t < ate ? 15 : 20;
                float sat = t < ate ? 0 : 6;
                int drains = t < run + 500 ? 0 : (int) Math.min(7, (t - run - 500) / 500 + 1);
                sat = Math.max(0, sat - drains);
                if (drains >= 7) {
                    food = 19;
                }
                hotbar(m, RIGHT - 182, new ItemStack[]{null, null, null, null, null, null, IRON_PICKAXE, IRON_SWORD, BREAD}, 8);
                foodBar(m, food, sat, Float.NaN, (int) (PreviewAnims.now() / 50));
                return height;
            }
        };
    }

    // ------------------------------------------------------------ ② 消耗度

    static final long WALK_END = 800, SPRINT_END = 2000, JUMP_END = 7200, EXH_PERIOD = 8200;

    /**
     * その時点の {消耗度, 隠し満腹度, 満腹度}。1 tick ずつ足していく(HungerManager.update: 4 を超えたら 4 引いて、
     * 隠し満腹度があればそれを、なければ満腹度を 1 減らす)。
     * 消耗度 3(線の 4 分の 3)・隠し満腹度 1(金の縁が半分)から始めて、隠し満腹度 → 満腹度の順に減るところまで見せる
     */
    static float[] exhaustionAt(long t) {
        double e = 3.0;
        float sat = 1;
        int food = 20;
        int ticks = (int) (t / 50);
        for (int i = 0; i < ticks; i++) {
            long ms = i * 50L;
            if (ms >= WALK_END && ms < SPRINT_END) {
                e += 0.1 * SPRINT * 0.05;
            } else if (ms >= SPRINT_END && ms < JUMP_END) {
                e += 0.1 * SPRINT_JUMP * 0.05;
                if ((ms - SPRINT_END) % (JUMP_TICKS * 50L) == 0) {
                    e += 0.2;
                }
            }
            if (e > 4) {
                e -= 4;
                if (sat > 0) {
                    sat = Math.max(0, sat - 1);
                } else {
                    food--;
                }
            }
        }
        return new float[]{(float) e, sat, food};
    }

    static double scrollAt(long t) {
        double px = Math.min(t, WALK_END) / 1000.0 * WALK;
        if (t > WALK_END) {
            px += (Math.min(t, SPRINT_END) - WALK_END) / 1000.0 * SPRINT;
        }
        if (t > SPRINT_END) {
            px += (Math.min(t, JUMP_END) - SPRINT_END) / 1000.0 * SPRINT_JUMP;
        }
        return px * 16;
    }

    /** 歩く(線は進まない)→ ダッシュ(1 m で 0.1)→ ダッシュジャンプ(さらに 1 回 0.2)。線が全部灰色になるたびに隠し満腹度が 1 減る */
    static Preview exhaustion() {
        return (dh, m, x, y, w) -> {
            long t = at(EXH_PERIOD);
            try (PreviewScene s = new PreviewScene(w)) {
                int height = s.window(m, x, y, COLS, ROWS, PreviewScene.Sky.OVERWORLD);
                ground(m, scrollAt(t));
                double speed = t < WALK_END ? WALK : t < SPRINT_END ? SPRINT : t < JUMP_END ? SPRINT_JUMP : 0;
                double lift = t >= SPRINT_END && t < JUMP_END ? jumpHeight(((t - SPRINT_END) / 50.0) % JUMP_TICKS) : 0;
                player(m, 40, (float) (FEET - lift * 16), t / 1000.0, speed, ItemStack.EMPTY, false, false);
                float[] e = exhaustionAt(t);
                hotbar(m, RIGHT - 182, new ItemStack[]{null, null, null, null, null, null, IRON_PICKAXE, IRON_SWORD, BREAD}, 5);
                foodBar(m, (int) e[2], e[1], e[0], (int) (PreviewAnims.now() / 50));
                return height;
            }
        };
    }

    // ------------------------------------------------------------ ③ 燃焼時間

    /**
     * 溶岩の中で 0.5 秒ごとに 4 ダメージ(setOnFireFromLava。無敵時間 10 tick の後に次が入る)→ 溶岩から出る
     * → 燃え続ける(火のアイコンとゲージ。20 tick ごとに 1 ダメージ)→ 水に入って消える。
     * 溶岩の中は残り 300 tick(setOnFireFor(15))のまま、出たら 1 tick に 1 減る(Entity.baseTick)
     */
    static Preview fire() {
        return (dh, m, x, y, w) -> {
            long t = at(5800L);
            final long out = 800, landed = 1150, walked = 1850, toWater = 3800, inWater = 4200;
            try (PreviewScene s = new PreviewScene(w)) {
                int height = s.window(m, x, y, COLS, ROWS, PreviewScene.Sky.OVERWORLD);
                // 左の溶岩だまり(2 マス)と、右の水たまり(2 マス)。どちらも 1 ブロックの深さ
                ground(m, 0, 0, 1, 6, 7);
                float px, feet = FEET;
                if (t < out) {
                    px = 14;
                    feet = FEET + 16;
                } else if (t < landed) {
                    double p = span(t, out, landed);
                    px = (float) (14 + p * 26);
                    feet = (float) (FEET + 16 * (1 - p) - Math.sin(p * Math.PI) * 8);
                } else if (t < walked) {
                    px = (float) (40 + (t - landed) / 1000.0 * WALK * 16);
                } else if (t < toWater) {
                    px = (float) (40 + (walked - landed) / 1000.0 * WALK * 16);
                } else {
                    double p = span(t, toWater, inWater);
                    float from = (float) (40 + (walked - landed) / 1000.0 * WALK * 16);
                    px = (float) (from + p * (110 - from));
                    // 水たまりに入ったら 1 ブロック下へ
                    if (px > 100) {
                        feet = (float) (FEET + Math.min(16, (px - 100) * 2));
                    }
                }
                int tick = (int) (t / 50);
                int outTick = (int) (out / 50), waterTick = (int) (inWater / 50);
                int fireTicks = tick < outTick ? 300 : tick >= waterTick ? 0 : 300 - (tick - outTick);
                // ダメージ: 溶岩の中は 4(1 tick 目と 11 tick 目)、出た後は 20 tick ごとに 1
                int health = 20, before = 20;
                long lastHit = -1;
                int[][] hits = {{1, 4}, {11, 4}, {outTick + 20, 1}, {outTick + 40, 1}, {outTick + 60, 1}};
                for (int[] h : hits) {
                    if (h[0] < waterTick && tick >= h[0]) {
                        before = health;
                        health -= h[1];
                        lastHit = h[0] * 50L;
                    }
                }
                boolean hurt = lastHit >= 0 && t - lastHit < 500;
                boolean walking = (t >= landed && t < walked) || (t >= toWater && t < inWater);
                player(m, px, feet, t / 1000.0, walking ? WALK : 0, IRON_SWORD, hurt, false);
                if (fireTicks > 0) {
                    bodyFire(m, px, feet);
                }
                // 溶岩と水は手前に(体が沈んで見える)
                for (int c = 0; c < 2; c++) {
                    sprite(m, LAVA, c * 16, FEET + 2, 16, 14, 0xFFFFFF, 1);
                    sprite(m, WATER, 96 + c * 16, FEET + 2, 16, 14, 0x3F76E4, 0.7F);
                }
                hotbar(m, LEFT, new ItemStack[]{IRON_SWORD, IRON_PICKAXE, WATER_BUCKET}, 0);
                boolean blink = lastHit >= 0 && t - lastHit < 1000 && ((1000 - (t - lastHit)) / 150) % 2 == 1;
                hearts(m, health, before, blink, false);
                if (fireTicks > 0) {
                    final int ft = fireTicks;
                    // 縁取りがゲージ(下のゲージはなし)
                    gui(m, () -> PreviewScene.hudLevelItem(new MatrixStack(), FIRE_CHARGE, LEFT - 6 - 16, ICON_Y, FIRE_RING,
                            String.valueOf(ft), 0xFFB060, ft / 300.0));
                }
                return height;
            }
        };
    }

    // ------------------------------------------------------------ ④ 無敵時間

    /**
     * ゾンビ(難易度ノーマル、3 ダメージ)が歩いてきて、届く距離(体の中心で 1.43 ブロック)で殴る。殴られるとハートが水色(無敵時間の最初の 10 tick)。
     * プレイヤーもゾンビと同じノックバック(横 0.4・上 0.361)で約 2 ブロック飛ぶので、ゾンビが歩いて追いつき、
     * 次の攻撃(20 tick の間隔の後)は無敵時間が切れた少し後になる。カメラはプレイヤーを追う
     */
    static Preview invul() {
        return (dh, m, x, y, w) -> {
            long t = at(INVUL_TICKS * 50L);
            double tick = t / 50.0;
            try (PreviewScene s = new PreviewScene(w)) {
                int height = s.window(m, x, y, COLS, ROWS, PreviewScene.Sky.OVERWORLD);
                double[] st = invulState((int) Math.floor(tick));
                double[] st2 = invulState((int) Math.floor(tick) + 1);
                double fr = tick - Math.floor(tick);
                for (int k = 0; k < 3; k++) {
                    st[k] += (st2[k] - st[k]) * fr;
                }
                double cam = st[0] * 16 - 48;
                ground(m, cam);
                float px = (float) (st[0] * 16 - cam), zx = (float) (st[2] * 16 - cam);
                int done = (int) st[3];
                long lastHit = st[4] < 0 ? -1 : (long) (st[4] * 50);
                boolean hurt = lastHit >= 0 && t - lastHit < 500;
                player(m, px, (float) (FEET - st[1] * 16), 0, 0, IRON_SWORD, hurt, false);
                long swingAt = lastHit;
                double next = st[5];
                if (next >= 0 && tick >= next - 3) {
                    swingAt = (long) (next * 50);
                }
                zombie(m, zx, t, swingAt, st[6] > 0);
                hotbar(m, LEFT, new ItemStack[]{IRON_SWORD, IRON_PICKAXE, BREAD}, 0);
                int health = 20 - 3 * done;
                int before = health + (done > 0 ? 3 : 0);
                boolean cyan = lastHit >= 0 && t - lastHit < 500;
                boolean blink = lastHit >= 0 && t - lastHit < 1000 && ((1000 - (t - lastHit)) / 150) % 2 == 1;
                hearts(m, health, before, blink, cyan);
                return height;
            }
        };
    }

    static final int INVUL_TICKS = 110, INVUL_HITS = 3;

    /**
     * tick 時点の {プレイヤーの x, 高さ, ゾンビの x, 殴られた回数, 最後に殴られた tick, 次に殴られる tick, ゾンビが歩いているか}。
     * ゾンビは 0.081 ブロック/tick で寄り、届けば 20 tick おきに殴る(ZombieAttackGoal)
     */
    static double[] invulState(int tick) {
        double px = 3.25, py = 0, vx = 0, vy = -0.0784;
        boolean ground = true;
        double zx = 7.5;
        int last = -100, done = 0;
        boolean walking = false;
        int next = -1;
        for (int i = 0; i <= INVUL_TICKS; i++) {
            boolean canHit = zx - px <= 1.43 && i - last >= 20 && done < INVUL_HITS;
            if (canHit) {
                if (i <= tick) {
                    done++;
                    last = i;
                    if (ground) {
                        vy = Math.min(0.4, vy / 2 + 0.4);
                    }
                    vx = vx / 2 - 0.4 * KNOCK;
                } else if (next < 0) {
                    next = i;
                }
            }
            if (i >= tick) {
                if (next >= 0 || i > tick + 20) {
                    break;
                }
                continue;
            }
            walking = zx - px > 1.0;
            if (walking) {
                zx -= 0.081;
            }
            double f = ground ? 0.546 : 0.91;
            px += vx;
            py += vy;
            vx *= f;
            vy = (vy - 0.08) * 0.98;
            if (py <= 0) {
                py = 0;
                vy = -0.0784;
                ground = true;
            } else {
                ground = false;
            }
        }
        return new double[]{px, py * KNOCK, zx, done, done > 0 ? last : -1, next, walking ? 1 : 0};
    }

    /** 左を向いたゾンビ。hit の時刻の前後 0.3 秒で腕を振り下ろす */
    static void zombie(MatrixStack m, float x, long t, long hit, boolean walking) {
        double p = hit < 0 ? 0 : span(t, hit - 150, hit + 150);
        double arms = -Math.PI / 2.2 + Math.sin(p * Math.PI) * 0.6;
        MobModels.Pose z = walking ? MobModels.pose().walk(limbCycles(t / 1000.0, ZOMBIE_WALK * 20)) : MobModels.pose().still();
        z.right(arms).left(arms);
        MobModels.biped(m, Who.ZOMBIE, x, FEET, false, z);
    }

    // ------------------------------------------------------------ ⑤ 攻撃の判定

    /** 攻撃の時刻(tick)。立って殴る(☽)・落ちながら殴る(✦)・下がってからダッシュで殴る(»)・下がって届かない距離で空振り */
    static final int HIT_SWEEP = 10, JUMP_AT = 36, HIT_CRIT = 44, BACK_FROM = 50, BACK_TO = 54, DASH_FROM = 57, HIT_SPRINT = 62,
            MISS_BACK_FROM = 70, MISS_BACK_TO = 78, MISS = 80;
    /** 空振りの表示を見せてから最初に戻る */
    static final int ATTACK_TICKS = MISS + 24;
    /** 場面の左端からのずれ(ブロック) */
    static final double SHIFT = 1.5;
    /**
     * 見本のノックバックの倍率。テストワールドで測った値(横 0.4 で約 2 ブロック、上 0.361 で約 0.97 ブロック)は
     * 実際に遊んだ感覚より大きいので、見本では横の勢いと浮く高さを半分にする
     */
    static final double KNOCK = 0.5;
    /** ゾンビの歩く速さ(ブロック/tick)。1.16.1 のテストワールドで測った値 */
    static final double ZOMBIE_WALK = 0.081;

    /** プレイヤーの位置(ブロック)と高さ */
    static double[] attackPlayer(double tick) {
        double x = SHIFT + 0.6, lift = 0, speed = 0;
        if (tick >= JUMP_AT && tick < JUMP_AT + JUMP_TICKS) {
            lift = jumpHeight(tick - JUMP_AT);
        }
        if (tick >= BACK_FROM && tick < BACK_TO) {
            x = SHIFT + 0.6 - (tick - BACK_FROM) * 0.1;
            speed = WALK;
        } else if (tick >= BACK_TO) {
            x = SHIFT + 0.2;
            if (tick >= DASH_FROM) {
                // ダッシュ(0.28 ブロック/tick)。当てたらダッシュが止まり、速度が 0.6 倍になって止まる
                double run = Math.min(tick, HIT_SPRINT) - DASH_FROM;
                x += run * 0.28;
                if (tick < HIT_SPRINT) {
                    speed = SPRINT;
                } else {
                    double after = Math.min(tick, MISS_BACK_FROM) - HIT_SPRINT;
                    x += 0.168 * (1 - Math.pow(0.546, after)) / (1 - 0.546);
                }
            }
            // 少し下がって、届かない距離で空振り
            if (tick >= MISS_BACK_FROM) {
                x -= (Math.min(tick, MISS_BACK_TO) - MISS_BACK_FROM) * 0.15;
                if (tick < MISS_BACK_TO) {
                    speed = WALK;
                }
            }
        }
        return new double[]{x, lift, speed};
    }

    /**
     * ゾンビの位置。テストワールドで測った動きと同じになるように、1 tick ずつ進める。
     * 殴られると LivingEntity.takeKnockback(強さ 0.4): 横は 今の速度/2 + 0.4、縦は min(0.4, 今の速度/2 + 0.4)(地面にいるとき)。
     * ダッシュ攻撃はさらに強さ 0.5 で同じ計算をもう 1 回。
     * 動いた後に、動く前に地面にいたら 0.546 倍・空中なら 0.91 倍、縦は (速度 - 0.08) × 0.98。
     * 着地して少ししたら、プレイヤーに向かって歩く。返り値 {x, 高さ, 最後に殴られた tick}
     */
    static double[] attackZombie(double tick) {
        int whole = (int) Math.floor(tick);
        double[] a = attackZombieAt(whole), b = attackZombieAt(whole + 1);
        double f = tick - whole;
        return new double[]{a[0] + (b[0] - a[0]) * f, a[1] + (b[1] - a[1]) * f, a[2]};
    }

    private static double[] attackZombieAt(int tick) {
        double x = SHIFT + 3.0, y = 0, vx = 0, vy = -0.0784;
        boolean ground = true;
        int lastHit = -100;
        int whole = (int) Math.floor(tick);
        for (int i = 0; i <= whole; i++) {
            if (i == HIT_SWEEP || i == HIT_CRIT || i == HIT_SPRINT) {
                if (ground) {
                    vy = Math.min(0.4, vy / 2 + 0.4);
                }
                vx = vx / 2 + 0.4 * KNOCK;
                if (i == HIT_SPRINT) {
                    vx = vx / 2 + 0.5 * KNOCK;
                    if (ground) {
                        vy = Math.min(0.4, vy / 2 + 0.5);
                    }
                }
                lastHit = i;
            }
            if (i == whole) {
                break;
            }
            // 着地して少ししたらプレイヤーに向かって歩く(最後のダッシュ攻撃の後は、その場で止まったまま)
            if (ground && i - lastHit > 15 && lastHit != HIT_SPRINT) {
                vx = x - attackPlayer(i)[0] > 1.3 ? -ZOMBIE_WALK : 0;
            }
            double f = ground ? 0.546 : 0.91;
            x += vx;
            y += vy;
            vx *= f;
            vy = (vy - 0.08) * 0.98;
            if (y <= 0) {
                y = 0;
                vy = -0.0784;
                ground = true;
            } else {
                ground = false;
            }
        }
        return new double[]{x, y * KNOCK, lastHit};
    }

    /** 殴る瞬間の、目から相手の当たり判定までの距離(ブロック) */
    static double hitDistance(int tick) {
        return attackZombie(tick)[0] - 0.3 - attackPlayer(tick)[0];
    }

    static Preview attack() {
        return (dh, m, x, y, w) -> {
            long t = at(ATTACK_TICKS * 50L);
            double tick = t / 50.0;
            try (PreviewScene s = new PreviewScene(w)) {
                int height = s.window(m, x, y, COLS, ROWS, PreviewScene.Sky.OVERWORLD);
                ground(m, 0);
                double[] pl = attackPlayer(tick);
                double[] z = attackZombie(tick);
                float px = (float) (pl[0] * 16), zx = (float) (z[0] * 16);
                int[] hitTicks = {HIT_SWEEP, HIT_CRIT, HIT_SPRINT, MISS};
                MobModels.Pose p = MobModels.pose();
                if (pl[2] > 0) {
                    p.walk(limbCycles(t / 1000.0, pl[2]));
                    p.stride = pl[2] > WALK + 0.1 ? 0.9 : 0.65;
                } else {
                    p.still();
                }
                double armP = 1;
                for (int h : hitTicks) {
                    if (tick >= h - 3 && tick < h + 3) {
                        armP = (tick - h + 3) / 6.0;
                    }
                }
                p.holdRight(IRON_SWORD).right(swingArm(armP)).left(0);
                MobModels.biped(m, Who.PLAYER, px, (float) (FEET - pl[1] * 16), true, p);
                boolean zHurt = tick - z[2] < 10 && z[2] >= 0;
                double zArms = -Math.PI / 2.2;
                MobModels.Pose zp = z[1] > 0 || tick - z[2] < 16 || z[2] == HIT_SPRINT ? MobModels.pose().still() : MobModels.pose().walk(limbCycles(t / 1000.0, ZOMBIE_WALK * 20));
                MobModels.biped(m, Who.ZOMBIE, zx, (float) (FEET - z[1] * 16), false, zp.right(zArms).left(zArms).hurt(zHurt));
                // 薙ぎ払いの粒子(SweepAttackParticle: 4 tick で 8 枚)
                if (tick >= HIT_SWEEP && tick < HIT_SWEEP + 4) {
                    int frame = (int) Math.min(7, (tick - HIT_SWEEP) * 2);
                    particleAt(m, "sweep_" + frame, (float) (attackPlayer(HIT_SWEEP)[0] * 16 + 18), FEET - 18, 26, 0xFFFFFF);
                }
                // クリティカルの粒子(相手の周りに飛び散る)
                if (tick >= HIT_CRIT && tick < HIT_CRIT + 10) {
                    Random r = new Random(5);
                    double age = tick - HIT_CRIT;
                    double cx0 = attackZombie(HIT_CRIT)[0] * 16;
                    for (int i = 0; i < 16; i++) {
                        double vx = (r.nextDouble() * 2 - 1) * 0.4, vy = (r.nextDouble() * 2 - 1) * 0.4 + 0.2;
                        double cx = cx0 + vx * 16 * age * 0.7, cy = FEET - 16 - (vy * 16 * age * 0.7 - 0.04 * 16 * age * age * 0.5);
                        if (age < 6 + r.nextInt(4)) {
                            particleAt(m, "critical_hit", (float) cx, (float) cy, 3, 0xFFFFFF);
                        }
                    }
                }
                hotbar(m, LEFT, new ItemStack[]{IRON_SWORD, IRON_PICKAXE, BREAD}, 0);
                hearts(m, 20, 20, false, false);
                int last = -1;
                for (int h : hitTicks) {
                    if (tick >= h) {
                        last = h;
                    }
                }
                if (last >= 0 && tick - last < 40) {
                    final int h = last;
                    final double d = hitDistance(h);
                    gui(m, () -> IconHud.attackIcon(new MatrixStack(), mc(), mc().textRenderer, IRON_SWORD, h != MISS, 1,
                            h == HIT_CRIT, h == HIT_SPRINT, h == HIT_SWEEP, d, LEFT - 6 - 16, ICON_Y));
                }
                return height;
            }
        };
    }

    // ------------------------------------------------------------ ⑥ ブロックの採掘

    static final Identifier STONE = id("block/stone");
    static final ItemStack COBBLE = new ItemStack(Items.COBBLESTONE);
    /** 掘る順(列, 段)。手前の列の上 → 下 → 奥の列の上 → 下 */
    static final int[][] MINE = {{4, 1}, {4, 0}, {5, 1}, {5, 0}};
    static final ItemStack STONE_ITEM = new ItemStack(net.minecraft.item.Items.STONE);
    static final long MINE_START = 500, MINE_EACH = 400, MINE_CD = 250, MINE_PERIOD = 4200;

    static long mineStart(int k) {
        return MINE_START + k * (MINE_EACH + MINE_CD);
    }

    static boolean mined(long t, int col, int row) {
        for (int k = 0; k < MINE.length; k++) {
            if (MINE[k][0] == col && MINE[k][1] == row) {
                return t >= mineStart(k) + MINE_EACH;
            }
        }
        return false;
    }

    /**
     * 鉄のツルハシで石を 4 個掘る。1 tick に 6 / 1.5 / 30 = 0.133 進み、8 tick 目に壊れる。
     * 壊した後 5 tick は次のブロックを叩き始められない(CD)。CD は叩き続けている間だけ減る
     * (ClientPlayerInteractionManager.updateBlockBreakingProgress)ので、4 個目を壊して手を止めると CD5 のまま残る
     */
    static Preview breaking() {
        return (dh, m, x, y, w) -> {
            long t = at(MINE_PERIOD);
            try (PreviewScene s = new PreviewScene(w)) {
                int height = s.window(m, x, y, COLS, ROWS, PreviewScene.Sky.OVERWORLD);
                ground(m, 0);
                for (int c = 4; c < 6; c++) {
                    for (int r = 0; r < 2; r++) {
                        if (!mined(t, c, r)) {
                            sprite(m, STONE, c * 16, FEET - 16 - r * 16, 16, 16, 0xFFFFFF, 1);
                        }
                    }
                }
                int current = -1;
                for (int k = 0; k < MINE.length; k++) {
                    long st = mineStart(k);
                    int bx = MINE[k][0] * 16, by = FEET - 16 - MINE[k][1] * 16;
                    if (t >= st && t < st + MINE_EACH) {
                        current = k;
                        int tick = (int) ((t - st) / 50) + 1;
                        int stage = (int) (tick * (6F / 1.5F / 30F) * 10) - 1;
                        if (stage >= 0) {
                            s.block(m, id("block/destroy_stage_" + Math.min(9, stage)), bx, by, 1);
                        }
                    }
                    long br = st + MINE_EACH;
                    if (t >= br) {
                        // 落ちた丸石: 下の段がまだあればその上、なくなったら地面へ
                        boolean below = MINE[k][1] == 1 && !mined(t, MINE[k][0], 0);
                        float land = below ? FEET - 16 : FEET;
                        long lastChange = br;
                        if (MINE[k][1] == 1 && mined(t, MINE[k][0], 0)) {
                            for (int j = 0; j < MINE.length; j++) {
                                if (MINE[j][0] == MINE[k][0] && MINE[j][1] == 0) {
                                    lastChange = mineStart(j) + MINE_EACH;
                                }
                            }
                        }
                        float from = lastChange == br ? by + 8 : FEET - 16;
                        double q = span(t, lastChange, lastChange + 300);
                        float cy = (float) (from + (land - from) * q - Math.sin(q * Math.PI) * (lastChange == br ? 4 : 0)) - 3;
                        MobModels.item(m, COBBLE, bx + 8 + (k % 2) * 2, cy, 6);
                        // 石のかけら
                        if (t < br + 600) {
                            Sprite sp = blockSprite(STONE);
                            Random r = new Random(17 + k);
                            double age = (t - br) / 50.0;
                            for (int i = 0; i < 14; i++) {
                                double ox = r.nextDouble() * 16, oy = r.nextDouble() * 16;
                                double vx = (r.nextDouble() - 0.5) * 0.3, vy = r.nextDouble() * 0.2;
                                double life = 4 + r.nextInt(14);
                                if (age < life) {
                                    float cx = (float) (bx + ox + vx * 16 * age);
                                    float py = (float) (by + oy - (vy * 16 * age - 0.04 * 16 * age * age * 0.5));
                                    quad(m, SpriteAtlasTexture.BLOCK_ATLAS_TEX, sp, cx, py, cx + 1.6F, py + 1.6F,
                                            r.nextFloat() * 0.75F, r.nextFloat() * 0.75F, 0.25F, 0.25F);
                                }
                            }
                        }
                    }
                }
                // プレイヤー(掘っている間は 6 tick ごとに腕を振る。下の段を掘るときは下を向く)
                MobModels.Pose p = MobModels.pose().still().holdRight(IRON_PICKAXE).left(0);
                // 叩いている間(CD の間も)腕を振り続け、4 個目を壊したら止める
                boolean holding = t >= mineStart(0) && t < mineStart(MINE.length - 1) + MINE_EACH;
                p.right(holding ? swingArm(((t % 300) / 300.0)) : -Math.PI / 10);
                int aim = current >= 0 ? current : 0;
                for (int k = 0; k < MINE.length; k++) {
                    if (t >= mineStart(k) - 100) {
                        aim = k;
                    }
                }
                p.head(MINE[aim][1] == 0 ? 0.5 : 0);
                MobModels.biped(m, Who.PLAYER, 40, FEET, true, p);
                hotbar(m, LEFT, new ItemStack[]{IRON_SWORD, IRON_PICKAXE, BREAD}, 1);
                hearts(m, 20, 20, false, false);
                // HUD: 掘っている間 = 残り tick とゲージ、壊した後 5 tick = CD
                gui(m, () -> {
                    for (int k = 0; k < MINE.length; k++) {
                        long st = mineStart(k);
                        MatrixStack ms = new MatrixStack();
                        if (t >= st && t < st + MINE_EACH) {
                            int tick = (int) ((t - st) / 50);
                            float progress = tick * (6F / 1.5F / 30F);
                            int remaining = 8 - tick;
                            // 掘っているブロック(石)を元の大きさで、右下に使っている道具(鉄のツルハシ)。数字は tick の数だけ
                            IconHud.breakIcon(ms, mc(), mc().textRenderer, STONE_ITEM, IRON_PICKAXE, true, remaining, progress, LEFT - 22, ICON_Y);
                        } else if (t >= st + MINE_EACH && (t < st + MINE_EACH + MINE_CD || k == MINE.length - 1)) {
                            int cd = k == MINE.length - 1 ? 5 : 5 - (int) ((t - st - MINE_EACH) / 50);
                            IconHud.breakIcon(ms, mc(), mc().textRenderer, STONE_ITEM, IRON_PICKAXE, false, cd, 0, LEFT - 22, ICON_Y);
                        }
                    }
                });
                return height;
            }
        };
    }
}
