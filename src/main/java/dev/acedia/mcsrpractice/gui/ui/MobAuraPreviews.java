package dev.acedia.mcsrpractice.gui.ui;

import static dev.acedia.mcsrpractice.gui.ui.MobModels.*;
import static dev.acedia.mcsrpractice.gui.ui.PreviewScene.flat;
import static dev.acedia.mcsrpractice.gui.ui.PreviewScene.ease;
import static dev.acedia.mcsrpractice.gui.ui.PreviewScene.clamp;
import static dev.acedia.mcsrpractice.gui.ui.PreviewScene.span;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.acedia.mcsrpractice.analysis.MobHealthRenderer;
import dev.acedia.mcsrpractice.config.PracticeConfig;
import dev.acedia.mcsrpractice.gui.ui.UiModel.Preview;
import dev.acedia.mcsrpractice.state.IconHud;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.DiffuseLighting;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.render.entity.model.EntityModel;
import net.minecraft.client.render.entity.model.PiglinEntityModel;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.model.SkeletonEntityModel;
import net.minecraft.client.render.entity.model.ZombieEntityModel;
import net.minecraft.client.render.model.json.ModelTransformation;
import net.minecraft.client.texture.SpriteAtlasTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.util.math.Vector3f;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.AbstractSkeletonEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.text.TranslatableText;
import net.minecraft.util.Arm;

/**
 * Mob Aura の見本。人・mob は本物のモデルとテクスチャを横から描く(ワールド・エンティティは作らない)。
 * 発光・線・アイコン・体力バーは、実際の表示(PiglinRenderer・IconHud)と同じ色と大きさの比率で描く。
 */
final class MobAuraPreviews {
    private MobAuraPreviews() {
    }

    // ------------------------------------------------------------ 残り体力の表示

    static Preview health() {
        return (dh, m, x, y, w) -> {
            long t = at(HealthFight.TICKS.size() * 50L);
            try (PreviewScene s = new PreviewScene(w)) {
                int height = s.window(m, x, y, COLS, ROWS, PreviewScene.Sky.OVERWORLD);
                ground(s, m, GRASS, COLS, H);
                healthScene(m, t / 50.0);
                return height;
            }
        };
    }

    private static void healthScene(MatrixStack m, double tick) {
        int i = (int) tick;
        double f = tick - i;
        double[] a = HealthFight.TICKS.get(i), b = HealthFight.TICKS.get(Math.min(i + 1, HealthFight.TICKS.size() - 1));
        double sinceHit = a[4] + f;
        double step = (b[0] - a[0]) * 20;
        biped(m, Who.PLAYER, (float) (lerp(f, a[0], b[0]) * 16), FEET, true, (step > 0 ? pose().walk(sinceHit / 20.0 * step / 1.6) : pose().still())
                .right(sinceHit < 6 ? swing(sinceHit / 6.0) : 0).left(0).holdRight(IRON_SWORD));
        if (a[5] >= 20) {
            return; // 倒れて消えた
        }
        float zx = (float) (lerp(f, a[1], b[1]) * 16), feet = (float) (FEET - lerp(f, a[2], b[2]) * 16);
        double arms = -Math.PI / 1.5;
        Pose p = (a[2] > 0 || a[5] >= 0 ? pose().still() : pose().walk(tick / 20.0 * ZOMBIE_SPEED / 1.6)).right(arms).left(arms);
        if (a[5] >= 0) {
            p.fall(90 * Math.min(1, Math.sqrt(Math.max(0, a[5] + f - 1) / 20.0 * 1.6)));
        }
        biped(m, Who.ZOMBIE, zx, feet, false, p.hurt(sinceHit < 10 || a[5] >= 0));
        if (a[3] > 0 && a[3] < 20) {
            m.push();
            m.translate(zx, feet - 34, 300);
            VertexConsumerProvider.Immediate v = mc().getBufferBuilders().getEntityVertexConsumers();
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true); // 縁と中身の前後は深度で決まる
            MobHealthRenderer.label(m, v, mc().textRenderer, (float) a[3]);
            v.draw();
            m.pop();
            flat();
        }
    }

    /** 鉄の剣でゾンビを倒すまで。ダメージ・攻撃の間隔・ノックバック・重力はゲームと同じ値で 1 tick ずつ進める */
    private static final class HealthFight {
        /** {プレイヤーの x, ゾンビの x, ゾンビの高さ, 体力, 殴ってからの tick, 倒れてからの tick(-1 = 生きている)}。長さはブロック */
        static final java.util.List<double[]> TICKS = new java.util.ArrayList<>();
        /** 鉄の剣 6。ゾンビの防御力 2 で 1.6% 減る */
        private static final double DAMAGE = 6 * (1 - 0.4 / 25);
        /** 攻撃速度 1.6 が溜まりきる tick と、手が届く距離(目から 3 ブロック + 体の幅の半分) */
        private static final int CHARGE = 13;
        private static final double REACH = 3.2;

        static {
            double px = 0.6, zx = 6.0, zy = 0, vx = 0, vy = 0, health = 20;
            int hit = 100, dead = -1;
            while (dead < 26) {
                if (dead < 0 && hit >= CHARGE && zx - px <= REACH) {
                    health = Math.max(0, health - DAMAGE);
                    hit = 0;
                    vx = vx / 2 + 0.4;
                    vy = 0.4;
                    dead = health > 0 ? -1 : 0;
                }
                TICKS.add(new double[]{px, zx, zy, health, hit, dead});
                boolean ground = zy <= 0;
                double walk = dead < 0 && ground && hit > 0 ? ZOMBIE_SPEED / 20 * (1 - 0.546) : 0;
                vx -= walk;
                zx += vx;
                zy = Math.max(0, zy + vy);
                vx *= ground ? 0.546 : 0.91;
                vy = zy <= 0 ? 0 : (vy - 0.08) * 0.98;
                // 吹き飛んだ分だけ少し前へ詰める
                if (dead < 0 && hit >= 6 && hit < 9) {
                    px += RUN_SPEED / 20;
                }
                hit++;
                dead += dead >= 0 ? 1 : 0;
            }
        }
    }

    // ------------------------------------------------------------ ① 無敵時間の表示

    /** ゾンビの場面(0〜3.4秒)→ ドラゴンの場面(3.4〜6.0秒) */
    static Preview invul() {
        return (dh, m, x, y, w) -> {
            long t = at(6000L);
            try (PreviewScene s = new PreviewScene(w)) {
                int height = s.window(m, x, y, COLS, 6, PreviewScene.Sky.OVERWORLD);
                if (t < 3400L) {
                    zombieScene(s, m, t);
                } else {
                    dragonScene(s, m, t - 3400L);
                }
                return height;
            }
        };
    }

    static void zombieScene(PreviewScene s, MatrixStack m, long t) {
        final int H = 96, FEET = 80;
        ground(s, m, GRASS, COLS, H);
        // 右から実際の速さで歩いてくる → 殴られてノックバック → その場で止まる
        float start = 122, reach = 62;
        long hit = (long) ((start - reach) / 16.0 / ZOMBIE_SPEED * 1000);
        float zx;
        if (t < hit) {
            zx = (float) (start - t / 1000.0 * ZOMBIE_SPEED * 16);
        } else {
            zx = reach + (float) (ease(span(t, hit, hit + 250)) * 7);
        }
        // この表示が ON のときは、殴られても赤くならない(水色の発光だけ)
        boolean invul = t >= hit && t < hit + 500;
        double sw = span(t, hit - 90, hit + 90);
        biped(m, Who.PLAYER, 38, FEET, true, pose().still().right(t >= hit - 90 && t < hit + 90 ? swing(sw) : 0).left(0));
        double arms = -Math.PI / 1.5;
        Pose zp = t < hit ? pose().walk(t / 1000.0 * ZOMBIE_SPEED / 1.6) : pose().still();
        // 無敵時間中は枠ではなく水色に光る
        glowing(invul ? PracticeConfig.INVUL_COLOR : 0, () -> biped(m, Who.ZOMBIE, zx, FEET, false, zp.right(arms).left(arms)));
    }

    static void dragonScene(PreviewScene s, MatrixStack m, long t) {
        final int H = 96, FEET = 80;
        sky(m, W, H, 0x3A3150, 0x5E5378);
        // 寄りで見せる(全体を 1.35 倍。下端は地面にそろえる)
        float z = 1.35F, ox = 10;
        m.push();
        m.translate(-ox * z, H - H * z, 0);
        m.scale(z, z, 1);
        for (int c = 0; c < COLS + 2; c++) {
            block(s, m, END_STONE, c * 16, H - 16);
        }
        // 0〜600: 止まっている。600: 殴る。600〜1100: 水色。1100〜1600: 緑の縁。その後普通
        int state = t >= 600 && t < 1100 ? 1 : t >= 1100 && t < 1600 ? 2 : 0;
        dragon(m, 176, 24, 16, false); // 殴られても赤くならない
        double sw = span(t, 520, 700);
        biped(m, Who.PLAYER, 40, FEET, true, pose().still().head(-0.55).right(t >= 520 && t < 700 ? swing(sw) - 0.6 : 0).left(0).holdRight(IRON_SWORD));
        m.pop();
        bossBar(s, m, W, state);
    }

    // ------------------------------------------------------------ ③ 怒り状態の表示(オレンジ → 赤)

    static Preview chase() {
        return (dh, m, x, y, w) -> {
            long t = at(6400L);
            try (PreviewScene s = new PreviewScene(w)) {
                int height = s.window(m, x, y, COLS, ROWS, PreviewScene.Sky.NETHER);
                ground(s, m, NETHERRACK, COLS, H);
                chaseScene(s, m, t % 3200L, t < 3200L);
                return height;
            }
        };
    }

    /** プレイヤーが右から走って入り、走りながら金を落として左へ抜ける。ピグリンは剣を振り上げて追う */
    static void chaseScene(PreviewScene s, MatrixStack m, long t, boolean orange) {
        double sec = t / 1000.0;
        float px = (float) (W + 12 - sec * RUN_SPEED * 16);
        long dropAt = 600;
        boolean dropping = t >= dropAt && t < dropAt + 200;
        Pose pp = pose().walk(sec * RUN_SPEED / 1.6);
        if (dropping) {
            pp.right(swing(span(t, dropAt, dropAt + 200))).left(0);
        }
        biped(m, Who.PLAYER, px, FEET, false, pp);
        // 金: 落とした位置から前(左)へ飛ぶ
        float dropX = (float) (W + 12 - dropAt / 1000.0 * RUN_SPEED * 16);
        double[] g = t >= dropAt ? drop((t - dropAt) / 50.0) : null;
        float goldX = g == null ? 0 : (float) (dropX - 4 - g[0] * 16);
        float goldY = g == null ? 0 : (float) (FEET - g[1] * 16 - ITEM / 2 + 2);
        // ピグリン: 3 ブロック後ろから同じ速さで追う
        float gx = px + 48;
        int color = orange ? ANGRY : ANGRY_NO_GOLD;
        // 金が止まる位置と、ピグリンがそこに着く時刻
        float landedX = (float) (dropX - 4 - drop(40)[0] * 16);
        long reachAt = (long) ((W + 12 - (landedX + 6 - 48)) / (RUN_SPEED * 16) * 1000);
        boolean picked = orange && t >= reachAt;
        if (picked) {
            gx = landedX + 6;
        }
        boolean holding = picked && t >= reachAt + PICKUP_MS;
        Pose gp = holding ? pose().still().head(0.5).left(-0.9).leftYaw(0.5).right(0).holdLeft(GOLD)
                : picked ? pose().still().holdRight(GOLD_SWORD)
                : pose().walk(sec * RUN_SPEED / 1.6).swordUp(t / 50.0).holdRight(GOLD_SWORD);
        final float fgx = gx;
        glowing(color, () -> biped(m, Who.PIGLIN, fgx, FEET, false, gp));
        if (g != null && !picked) {
            item(m, GOLD, goldX, goldY, ITEM);
        } else if (picked && !holding) {
            suck(m, GOLD, landedX, FEET - ITEM / 2 + 2, gx - 4, FEET - 14, span(t, reachAt, reachAt + PICKUP_MS));
        }
    }

    // ------------------------------------------------------------ ④ 怒った理由

    /** 金ブロック → チェスト → 殴る → 金の装備なし。1 場面 1.8 秒 */
    static Preview reasons() {
        return (dh, m, x, y, w) -> {
            long t = at(7200L);
            int scene = (int) (t / 1800L);
            long u = t % 1800L;
            try (PreviewScene s = new PreviewScene(w)) {
                int height = s.window(m, x, y, COLS, ROWS, PreviewScene.Sky.NETHER);
                ground(s, m, NETHERRACK, COLS, H);
                reasonScene(s, m, scene, u);
                return height;
            }
        };
    }

    static final float ICON = 6.4F * 2;
    static final ItemStack PICKAXE = new ItemStack(Items.IRON_PICKAXE);
    static final ItemStack PEARL = new ItemStack(Items.ENDER_PEARL);

    static final class Chest {
        static final ModelPart BASE = new ModelPart(64, 64, 0, 19);
        static final ModelPart LID = new ModelPart(64, 64, 0, 0);
        static final ModelPart LATCH = new ModelPart(64, 64, 0, 0);
        static {
            BASE.addCuboid(1.0F, 0.0F, 1.0F, 14.0F, 10.0F, 14.0F, 0.0F);
            LID.addCuboid(1.0F, 0.0F, 0.0F, 14.0F, 5.0F, 14.0F, 0.0F);
            LID.pivotY = 9.0F;
            LID.pivotZ = 1.0F;
            LATCH.addCuboid(7.0F, -1.0F, 15.0F, 2.0F, 4.0F, 1.0F, 0.0F);
            LATCH.pivotY = 8.0F;
        }
    }

    /** チェスト(ChestBlockEntityRenderer と同じ形)。正面を左(プレイヤーの方)に向け、横から見る。open は 0〜1 */
    static void chest(MatrixStack m, float cx, float feet, double open) {
        VertexConsumerProvider.Immediate v = mc().getBufferBuilders().getEntityVertexConsumers();
        v.draw();
        m.push();
        try {
            m.translate(cx, feet, 200);
            m.scale(16, -16, 16);
            m.multiply(Vector3f.POSITIVE_Y.getDegreesQuaternion(-90));
            m.translate(-0.5D, 0, -0.5D);
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
            DiffuseLighting.disableGuiDepthLighting();
            float f = (float) (1 - Math.pow(1 - open, 3));
            Chest.LID.pitch = Chest.LATCH.pitch = -(f * 1.5707964F);
            VertexConsumer c = net.minecraft.client.render.TexturedRenderLayers.NORMAL.getVertexConsumer(v, RenderLayer::getEntityCutout);
            Chest.LID.render(m, c, 0xF000F0, OverlayTexture.DEFAULT_UV);
            Chest.LATCH.render(m, c, 0xF000F0, OverlayTexture.DEFAULT_UV);
            Chest.BASE.render(m, c, 0xF000F0, OverlayTexture.DEFAULT_UV);
            v.draw();
        } finally {
            m.pop();
            flat();
        }
    }

    /** 1 場面 1.8 秒。怒ったら(壊した・開けた・殴った瞬間に)光ってアイコンが付き、剣を振り上げて向かってくる */
    static void reasonScene(PreviewScene s, MatrixStack m, int scene, long u) {
        boolean gold = scene != 3;
        long angerAt = scene == 0 ? 700 : scene == 1 ? 300 : scene == 2 ? 400 : 500;
        boolean angry = u >= angerAt;
        ItemStack icon = scene == 0 ? GOLD_BLOCK : scene == 1 ? CHEST : scene == 2 ? IRON_SWORD : HELMET;
        int color = scene == 2 ? ANGRY_NO_GOLD : ANGRY;
        float px = scene == 3 ? lerp(ease(span(u, 0, 500)), 10, 34) : 30;
        // ピグリン: 怒るまでは立っている。怒ったらプレイヤーの手前まで歩いてくる
        float pigStart = scene == 2 ? 30 + 28 * 1.5F : 112;
        float pigStop = scene == 1 ? 76 : px + 30;
        float pigX;
        if (scene == 2) {
            pigX = pigStart + (float) (ease(span(u, angerAt, angerAt + 250)) * 7);
        } else {
            pigX = Math.max(pigStop, pigStart - (float) (Math.max(0, u - angerAt) / 1000.0 * 4.5 * 16));
        }
        boolean pigWalking = scene != 2 && angry && pigX > pigStop;
        Pose pp = pose().gold(gold);
        if (scene == 0) {
            double act = span(u, 100, 700);
            if (u < 700) {
                s.block(m, GOLD_BLOCK_TEX, 3, 1);
                if (u >= 100) {
                    s.crack(m, 3, 1, (int) (act * 9.99));
                }
            }
            pp.still().head(0.45).right(u >= 100 && u < 700 ? swing((act * 4) % 1) * 0.6 - 0.5 : -0.3).left(0).holdRight(PICKAXE);
        } else if (scene == 1) {
            chest(m, 56, FEET, span(u, 250, 600));
            pp.still().head(0.4).right(u >= 200 && u < 380 ? swing(span(u, 200, 380)) * 0.5 : 0).left(0);
        } else if (scene == 2) {
            pp.still().right(u >= 300 && u < 480 ? swing(span(u, 300, 480)) : 0).left(0).holdRight(IRON_SWORD);
        } else {
            if (u < 500) {
                pp.walk(u / 500.0);
            } else {
                pp.still();
            }
        }
        biped(m, Who.PLAYER, px, FEET, true, pp);
        Pose gp = !angry ? pose().still().holdRight(GOLD_SWORD)
                : pigWalking ? pose().walk(u / 420.0).swordUp(u / 50.0).holdRight(GOLD_SWORD)
                : pose().still().swordUp(u / 50.0).holdRight(GOLD_SWORD);
        if (scene == 2 && u >= angerAt && u < angerAt + 250) {
            gp.hurt(true);
        }
        glowing(angry ? color : 0, () -> biped(m, Who.PIGLIN, pigX, FEET, false, gp));
        if (angry) {
            item(m, icon, pigX, FEET - (float) ((1.95 + 0.55) * 16) + 2, ICON);
        }
    }

    // ------------------------------------------------------------ ⑤ 交易の進行状態の表示

    static Preview admire() {
        return (dh, m, x, y, w) -> {
            long hold = holdAt(116, 8), give = hold + ADMIRE_MS;
            long t = at(give + 3400L);
            try (PreviewScene s = new PreviewScene(w)) {
                int height = s.window(m, x, y, COLS, ROWS, PreviewScene.Sky.NETHER);
                ground(s, m, NETHERRACK, COLS, H);
                admireScene(s, m, t, false, QUARTZ, true, 116, 8); // ピグリンは金の 0.5 ブロック先まで来る
                RenderSystem.pushMatrix();
                try {
                    int left = t >= hold && t < give ? (int) ((give - t) / 50) : 0;
                    hud(m, 8, 10, 1.0F, left > 0 ? 1 : 0, left);
                } finally {
                    RenderSystem.popMatrix();
                }
                return height;
            }
        };
    }

    /** 拾うときに手元へ吸い込まれる時間(ItemPickupParticle は 3 tick。見やすいよう少し長く) */
    static final long PICKUP_MS = 220;
    /** 金を拾ってから交易品を投げるまで(120 tick) */
    static final long ADMIRE_MS = 6000;

    /** admireScene で、ピグリンが金を手に持つ時刻 */
    static long holdAt(float start, float closer) {
        float target = admireTarget(start, closer);
        return 500 + (target < start ? Math.round((start - target) / 16.0 / PIGLIN_WALK * 1000) : 500) + PICKUP_MS;
    }

    /** 金を拾う位置。近くに落ちたら歩かずにその場で拾う(拾える範囲は当たり判定の周り 1 ブロック) */
    private static float admireTarget(float start, float closer) {
        float stop = (float) (36 + 4 + dropDown(40)[0] * 16) + 6 - closer;
        return start - stop < 16 ? start : Math.min(start, stop);
    }

    /** 落ちているアイテムが手元へ吸い込まれる(p は 0〜1。小さくなりながら) */
    static void suck(MatrixStack m, ItemStack stack, float x0, float y0, float x1, float y1, double p) {
        double e = Math.min(1, p * 1.6);
        item(m, stack, lerp(e, x0, x1), lerp(e, y0, y1), ITEM);
    }

    /**
     * 0〜250: 金を落とす(前へ飛ぶ)。ピグリンが歩いてきて(500〜1000)拾う(手元へ吸い込まれる)。眺める。
     * give: 交易品を投げてくる → 地面に落ちる → プレイヤーの手元へ吸い込まれる。
     * discard なら 0.5 秒待ってから、プレイヤーが 45 度左(画面の奥)を向いて投げ、奥で下に落ちて消える
     */
    /** closer = ピグリンが金を拾いに来るとき、金のいつもの位置(金の 6px 右)よりさらに何 px プレイヤー側まで来るか */
    static void admireScene(PreviewScene s, MatrixStack m, long t, boolean angry, ItemStack barter, boolean discard, float start,
                                    float closer) {
        // 金を落とす距離はゲームの 0.9 倍(約 3.0 ブロック)。ピグリンとの距離が少し近い
        float px0 = 36;
        float px = px0;
        double[] g = dropDown(t / 50.0);
        float goldX = (float) (px0 + 4 + g[0] * 16);
        float goldY = (float) (FEET - g[1] * 16 - ITEM / 2 + 2);
        float landedX = (float) (px0 + 4 + dropDown(40)[0] * 16);
        float target = admireTarget(start, closer);
        long hold = holdAt(start, closer), reach = hold - PICKUP_MS;
        float gx = t < 500 ? start : lerp(ease(span(t, 500, reach)), start, target);
        // 交易品が地面に落ちてから 0.3 秒待って拾う
        long give = hold + ADMIRE_MS, lands = give + GIVE_LAND_TICK * 50L, pick = lands + 300, held = pick + PICKUP_MS * 2 / 3, toss = held + 500;
        boolean turned = discard && t >= toss - 150 && t < toss + 400;
        Pose pp = pose().gold(true).still().right(t < 250 ? swing(span(t, 0, 250)) : turned && t >= toss ? swing(span(t, toss, toss + 250)) : 0).left(0);
        if (turned) {
            pp.turn(-45);
        }
        biped(m, Who.PLAYER, px, FEET, true, pp);
        boolean admiring = t >= hold && t < give;
        Pose gp = admiring ? pose().still().head(0.5).left(-0.9).leftYaw(0.5).right(0).holdLeft(GOLD)
                : t >= give && t < give + 200 ? pose().still().left(swing(span(t, give, give + 200))).right(0)
                : t < reach && t >= 500 && target < start ? pose().walk((t - 500) / 1000.0 * PIGLIN_WALK / 1.6) : pose().still();
        if (angry) {
            gp.holdRight(GOLD_SWORD);
        }
        glowing(angry && !admiring && t < reach ? ANGRY : 0, () -> biped(m, Who.PIGLIN, gx, FEET, false, gp));
        if (t < reach) {
            item(m, GOLD, goldX, goldY, ITEM);
        } else if (t < hold) {
            suck(m, GOLD, landedX, FEET - ITEM / 2 + 2, gx - 4, FEET - 14, span(t, reach, hold));
        }
        // 交易品: プレイヤーの方へ飛んで地面に落ち、少しあとで手元へ吸い込まれる
        // 落ちた後も拾うまで地面で少し滑る(プレイヤーが落とした金と同じ摩擦)
        double[] q = give(Math.min(pick, Math.max(give, t)) / 50.0 - give / 50.0);
        float qx = Math.max(px + 2, (float) (gx - 4 - q[0] * 16)); // 滑ってプレイヤーの足元まで来たらそこで止める
        float qy = (float) (FEET - q[1] * 16 - ITEM / 2 + 2);
        if (t >= give && t < pick) {
            item(m, barter, qx, qy, ITEM);
        } else if (t >= pick && t < held) {
            suck(m, barter, qx, qy, px + 4, FEET - 14, span(t, pick, held));
        }
        // 捨てる: 45 度左(奥)へ Q で落とす(前へ 0.3 のうち横に見えるのは cos45)。
        // 奥の地面がない所へ落ちていき、手前の地面に隠れて見えなくなる
        if (discard && t >= toss + 100 && t < toss + 1400) {
            double ticks = (t - toss - 100) / 50.0;
            double[] f = fall(0.3 * Math.cos(Math.PI / 4), 0.1, 1.62 - 0.3, ticks);
            item(m, barter, (float) (px + 3 + f[0] * 16), (float) (FEET - f[1] * 16 - ITEM / 2 + 2), ITEM);
            ground(s, m, NETHERRACK, COLS, H);
        }
    }

    // ------------------------------------------------------------ ② ピグリンと交易(カード全体)

    /** 怒って追ってくる(オレンジに光る・理由のアイコン)→ 金を落とす → 眺める(残り時間が減る)→ 交易品 */
    static Preview card() {
        return (dh, m, x, y, w) -> {
            long t = at(1400 + holdAt(94, 0) + ADMIRE_MS + 2200);
            try (PreviewScene s = new PreviewScene(w)) {
                int height = s.window(m, x, y, COLS, ROWS, PreviewScene.Sky.NETHER);
                ground(s, m, NETHERRACK, COLS, H);
                cardScene(s, m, t);
                return height;
            }
        };
    }

    static void cardScene(PreviewScene s, MatrixStack m, long t) {
        // 0〜1400: 右から入って左へ逃げる(ピグリンは剣を振り上げて追う。オレンジに光り、チェストのアイコン)
        // 1400〜: 金を落として止まる。以降は ⑤ と同じ流れを 1400 ずらして
        if (t < 1400) {
            double sec = t / 1000.0;
            float px = (float) (W + 12 - sec * RUN_SPEED * 16 * 1.05);
            if (px < 36) {
                px = 36;
            }
            biped(m, Who.PLAYER, px, FEET, false, pose().gold(true).walk(sec * RUN_SPEED / 1.6));
            float gx = Math.max(94, px + 48); // 金が落ちる所(約 3.0 ブロック先)のすぐ右で止まる
            glowing(ANGRY, () -> biped(m, Who.PIGLIN, gx, FEET, false, pose().walk(sec * RUN_SPEED / 1.6).swordUp(t / 50.0).holdRight(GOLD_SWORD)));
            item(m, CHEST, gx, FEET - (float) ((1.95 + 0.55) * 16) + 2, ICON);
        } else {
            admireScene(s, m, t - 1400, true, PEARL, false, 94, 0);
        }
        // ホットバーの左の交易のアイコン(左上に小さく)。ピグリンが金を持っている間だけ出る
        long hold = 1400 + holdAt(94, 0), give = hold + ADMIRE_MS;
        RenderSystem.pushMatrix();
        try {
            hudCorner(m, t >= hold && t < give ? 1 : 0, t >= hold && t < give ? (int) ((give - t) / 50) : 0);
        } finally {
            RenderSystem.popMatrix();
        }
    }

    /** シーンの左上(シーンの座標)に HUD の交易アイコンを描く */
    static void hudCorner(MatrixStack m, int gold, int left) {
        hud(m, 6, 10, 0.8F, gold, left);
    }

    /** シーンの (x, y) に HUD の交易アイコンを描く。k = シーンの 1 単位あたりの大きさ */
    static void hud(MatrixStack m, float x, float y, float k, int gold, int left) {
        if (gold <= 0) {
            return; // 金が残っていないときは、実際の表示と同じく何も出さない
        }
        net.minecraft.util.math.Matrix4f mat = m.peek().getModel();
        net.minecraft.client.util.math.Vector4f p = new net.minecraft.client.util.math.Vector4f(x, y, 0, 1);
        p.transform(mat);
        net.minecraft.client.util.math.Vector4f q = new net.minecraft.client.util.math.Vector4f(x + 1, y, 0, 1);
        q.transform(mat);
        float sc = (q.getX() - p.getX()) * k;
        RenderSystem.translatef(p.getX(), p.getY(), 500);
        RenderSystem.scalef(sc, sc, 1);
        MatrixStack ms = new MatrixStack();
        IconHud.barterIcon(ms, mc(), mc().textRenderer, gold, left, 0, 0);
        flat();
    }
}
