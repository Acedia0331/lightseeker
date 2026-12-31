package dev.acedia.mcsrpractice.gui.ui;

import static dev.acedia.mcsrpractice.gui.ui.MobAuraPreviews.*;
import static dev.acedia.mcsrpractice.gui.ui.PreviewScene.flat;
import static dev.acedia.mcsrpractice.gui.ui.PreviewScene.ease;
import static dev.acedia.mcsrpractice.gui.ui.PreviewScene.clamp;
import static dev.acedia.mcsrpractice.gui.ui.PreviewScene.span;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.acedia.mcsrpractice.config.PracticeConfig;
import dev.acedia.mcsrpractice.gui.ui.UiModel.Preview;
import dev.acedia.mcsrpractice.state.IconHud;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawableHelper;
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
import net.minecraft.util.Identifier;

/** 説明画像で使う人・mob の模型(本物のモデルとテクスチャ)、ポーズ、投げたアイテムの動き。 */
final class MobModels {
    private MobModels() {
    }

    // ------------------------------------------------------------ 共通

    static MinecraftClient mc() {
        return MinecraftClient.getInstance();
    }

    static Identifier id(String path) {
        return new Identifier("minecraft", path);
    }

    static final Identifier STEVE = id("textures/entity/steve.png");
    static final Identifier ZOMBIE_TEX = id("textures/entity/zombie/zombie.png");
    static final Identifier SKELETON_TEX = id("textures/entity/skeleton/skeleton.png");
    static final Identifier PIGLIN_TEX = id("textures/entity/piglin/piglin.png");
    static final Identifier GOLD_1 = id("textures/models/armor/gold_layer_1.png");
    static final Identifier GOLD_2 = id("textures/models/armor/gold_layer_2.png");
    static final Identifier IRON_1 = id("textures/models/armor/iron_layer_1.png");
    static final Identifier IRON_2 = id("textures/models/armor/iron_layer_2.png");
    static final Identifier DRAGON_TEX = id("textures/entity/enderdragon/dragon.png");
    static final Identifier DRAGON_EYES = id("textures/entity/enderdragon/dragon_eyes.png");
    static final Identifier BARS = id("textures/gui/bars.png");
    static final Identifier WIDGETS = id("textures/gui/widgets.png");
    static final Identifier GRASS = id("block/grass_block_side");
    static final Identifier NETHERRACK = id("block/netherrack");
    static final Identifier END_STONE = id("block/end_stone");
    static final Identifier GOLD_BLOCK_TEX = id("block/gold_block");

    static final ItemStack GOLD = new ItemStack(Items.GOLD_INGOT);
    static final ItemStack QUARTZ = new ItemStack(Items.QUARTZ);
    static final ItemStack GOLD_SWORD = new ItemStack(Items.GOLDEN_SWORD);
    static final ItemStack CHEST = new ItemStack(Items.CHEST);
    static final ItemStack GOLD_BLOCK = new ItemStack(Items.GOLD_BLOCK);
    static final ItemStack IRON_SWORD = new ItemStack(Items.IRON_SWORD);
    static final ItemStack HELMET = new ItemStack(Items.GOLDEN_HELMET);

    /** PiglinRenderer と同じ色 */
    static final int ANGRY = 0xFFFF8C00;
    static final int ANGRY_NO_GOLD = 0xFFFF2828;
    static final int ADMIRE = 0xFFFFD728;

    static final Identifier HOGLIN_TEX = id("textures/entity/hoglin/hoglin.png");
    static final Identifier MAGMA_CUBE_TEX = id("textures/entity/slime/magmacube.png");

    /** 行の頭のアイコンにする mob(SeedPicker の廃要塞の型) */
    static final class IconModels {
        static final net.minecraft.client.render.entity.model.HoglinEntityModel<net.minecraft.entity.mob.HoglinEntity> HOGLIN =
                new net.minecraft.client.render.entity.model.HoglinEntityModel<>();
        static final net.minecraft.client.render.entity.model.MagmaCubeEntityModel<net.minecraft.entity.mob.MagmaCubeEntity> MAGMA_CUBE =
                new net.minecraft.client.render.entity.model.MagmaCubeEntityModel<>();
    }

    static void hoglinIcon(MatrixStack m, int x, int y, int size) {
        IconModels.HOGLIN.child = false; // 模型は子どもで作られる(EntityModel.child の既定 = true)
        iconModel(m, IconModels.HOGLIN, HOGLIN_TEX, x, y, size, 2.5F, 0.53F, -0.44F);
    }

    static void magmaCubeIcon(MatrixStack m, int x, int y, int size) {
        iconModel(m, IconModels.MAGMA_CUBE, MAGMA_CUBE_TEX, x, y, size, 0.8F, 1.25F, 0.0F);
    }

    /** スポーンエッグの代わりに出す mob の模型(Spawner ESP の自動測定の結果・preemptive navigation の対象) */
    static final class MobIcons {
        static final ZombieEntityModel<?> ZOMBIE = new ZombieEntityModel<>(0, false);
        static final SkeletonEntityModel<?> SKELETON = new SkeletonEntityModel<AbstractSkeletonEntity>();
        static final net.minecraft.client.render.entity.model.SpiderEntityModel<Entity> SPIDER =
                new net.minecraft.client.render.entity.model.SpiderEntityModel<>();
        static final net.minecraft.client.render.entity.model.BlazeEntityModel<Entity> BLAZE =
                new net.minecraft.client.render.entity.model.BlazeEntityModel<>();
        static final net.minecraft.client.render.entity.model.PigEntityModel<Entity> PIG =
                new net.minecraft.client.render.entity.model.PigEntityModel<>();
        static final net.minecraft.client.render.entity.model.SilverfishEntityModel<Entity> SILVERFISH =
                new net.minecraft.client.render.entity.model.SilverfishEntityModel<>();
        private static boolean posed;

        /** 足・棒・胴の向きは setAngles で決まるので、止まった姿で1回だけ決める(これらの模型の setAngles は mob を使わない) */
        static void pose() {
            if (posed) {
                return;
            }
            posed = true;
            SPIDER.setAngles(null, 0, 0, 0, 0, 0);
            BLAZE.setAngles(null, 0, 0, 0, 0, 0);
            PIG.setAngles(null, 0, 0, 0, 0, 0);
            SILVERFISH.setAngles(null, 0, 0, 0, 0, 0);
            ZOMBIE.child = false;
            SKELETON.child = false;
            PIG.child = false;
        }
    }

    /** mob の名前(minecraft: なしでも可)から、行の頭に描く模型。描けない mob は null(スポーンエッグなどのアイテムのまま) */
    static UiModel.IconPainter mobPainter(String id) {
        String k = id.startsWith("minecraft:") ? id.substring(10) : id;
        switch (k) {
            case "zombie":
                return (m, x, y, s) -> mob(m, MobIcons.ZOMBIE, ZOMBIE_TEX, x, y, s, 2.3F, 0.5F, 0.0F);
            case "skeleton":
                return (m, x, y, s) -> mob(m, MobIcons.SKELETON, SKELETON_TEX, x, y, s, 2.3F, 0.5F, 0.0F);
            case "spider":
                return (m, x, y, s) -> mob(m, MobIcons.SPIDER, id("textures/entity/spider/spider.png"), x, y, s, 2.0F, 1.05F, 0.3F);
            case "cave_spider":
                return (m, x, y, s) -> mob(m, MobIcons.SPIDER, id("textures/entity/spider/cave_spider.png"), x, y, s, 2.0F, 1.05F, 0.3F);
            case "blaze":
                return (m, x, y, s) -> mob(m, MobIcons.BLAZE, id("textures/entity/blaze.png"), x, y, s, 2.0F, 0.6F, 0.0F);
            case "pig":
                return (m, x, y, s) -> mob(m, MobIcons.PIG, id("textures/entity/pig/pig.png"), x, y, s, 1.5F, 1.05F, 0.0F);
            case "silverfish":
                return (m, x, y, s) -> mob(m, MobIcons.SILVERFISH, id("textures/entity/silverfish.png"), x, y, s, 1.0F, 1.37F, 0.15F);
            case "magma_cube":
                return MobModels::magmaCubeIcon;
            default:
                return null;
        }
    }

    private static void mob(MatrixStack m, EntityModel<?> model, Identifier tex, int x, int y, int size, float span, float midY, float midZ) {
        MobIcons.pose();
        iconModel(m, model, tex, x, y, size, span, midY, midZ);
    }

    /**
     * mob の模型を、(x, y) から size px の正方形に収めて描く。少し上から、斜め前を見る(顔が左下)。
     * span = 収める幅(ブロック)、midY / midZ = 模型の中心(ブロック。模型の座標は下向きが +Y、前が -Z)
     */
    private static void iconModel(MatrixStack m, EntityModel<?> model, Identifier tex, int x, int y, int size,
                                  float span, float midY, float midZ) {
        iconModel(m, model, tex, x, y, size, span, midY, midZ, 150);
    }

    /** 発光したピグリン(説明文の行の頭)。輪郭は biped と同じく、1px ずつずらした一色の形を奥に描く */
    static void glowingPiglinIcon(MatrixStack m, int x, int y, int size, int argb) {
        PiglinEntityModel<?> model = Models.PIGLIN;
        model.child = false;
        model.riding = false;
        model.isSneaking = false;
        model.handSwingProgress = 0;
        for (ModelPart part : new ModelPart[]{model.head, model.helmet, model.torso, model.leftArm, model.rightArm, model.leftLeg, model.rightLeg}) {
            part.pitch = part.yaw = part.roll = 0;
        }
        model.leftEar.roll = 0.5235988F;
        model.rightEar.roll = -0.5235988F;
        dev.acedia.mcsrpractice.state.IconHud.beginSilhouette(argb);
        try {
            for (float[] o : GLOW_OFFSETS) {
                iconModel(m, model, PIGLIN_TEX, x + (int) o[0], y + (int) o[1], size, 2.3F, 0.5F, 0.0F, 120);
            }
        } finally {
            dev.acedia.mcsrpractice.state.IconHud.endSilhouette();
        }
        iconModel(m, model, PIGLIN_TEX, x, y, size, 2.3F, 0.5F, 0.0F, 150);
    }

    private static void iconModel(MatrixStack m, EntityModel<?> model, Identifier tex, int x, int y, int size,
                                  float span, float midY, float midZ, float z) {
        float k = size / span;
        VertexConsumerProvider.Immediate v = mc().getBufferBuilders().getEntityVertexConsumers();
        v.draw();
        m.push();
        try {
            m.translate(x + size / 2.0F, y + size / 2.0F, z);
            m.scale(k, k, -k);
            m.multiply(Vector3f.POSITIVE_X.getDegreesQuaternion(20));
            m.multiply(Vector3f.POSITIVE_Y.getDegreesQuaternion(45));
            m.translate(0, -midY, -midZ);
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
            DiffuseLighting.disableGuiDepthLighting();
            model.render(m, v.getBuffer(model.getLayer(tex)), 0xF000F0, OverlayTexture.DEFAULT_UV, 1, 1, 1, 1);
            v.draw();
        } finally {
            m.pop();
            DiffuseLighting.disableGuiDepthLighting();
            flat();
            // flat は深度テストを切るので、画面の普段の状態(深度テストあり)に戻す。
            // 切ったままだと、後に描くチェストなどの立体のアイテムの面の前後がおかしくなる(自動測定の結果のチェスト)
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
        }
    }

    static final class Models {
        static final PlayerEntityModel<?> PLAYER = new PlayerEntityModel<>(0, false);
        static final BipedEntityModel<?> ARMOR_OUTER = new BipedEntityModel<>(1.0F);
        static final BipedEntityModel<?> ARMOR_INNER = new BipedEntityModel<>(0.5F);
        static final ZombieEntityModel<?> ZOMBIE = new ZombieEntityModel<>(0, false);
        static final PiglinEntityModel<?> PIGLIN = new PiglinEntityModel<>(0, 64, 64);
        static final SkeletonEntityModel<?> SKELETON = new SkeletonEntityModel<AbstractSkeletonEntity>();
        static final DragonFront DRAGON = new DragonFront();
    }

    static double now() {
        return PreviewAnims.now();
    }

    /** 周期 period ミリ秒の中の位置(ミリ秒) */
    static long at(long period) {
        return (long) (now() % period);
    }

    static float lerp(double p, double a, double b) {
        return (float) (a + (b - a) * p);
    }

    static void fill(MatrixStack m, float x1, float y1, float x2, float y2, int c) {
        flat();
        m.push();
        m.translate(x1, y1, 400);
        m.scale(x2 - x1, y2 - y1, 1);
        DrawableHelper.fill(m, 0, 0, 1, 1, c);
        m.pop();
    }

    /** アイテムを平らな絵で描く(中心 cx, cy、一辺 size px) */
    static void item(MatrixStack m, ItemStack stack, float cx, float cy, float size) {
        VertexConsumerProvider.Immediate v = mc().getBufferBuilders().getEntityVertexConsumers();
        v.draw();
        m.push();
        try {
            m.translate(cx, cy, 300);
            m.scale(size, -size, size);
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
            DiffuseLighting.disableGuiDepthLighting();
            mc().getItemRenderer().renderItem(stack, ModelTransformation.Mode.FIXED, 0xF000F0, OverlayTexture.DEFAULT_UV, m, v);
            v.draw();
        } finally {
            m.pop();
            flat();
        }
    }

    /** ブロックを 1 マス(16px)、左上 (px, py) */
    static void block(PreviewScene s, MatrixStack m, Identifier tex, float px, float py) {
        s.block(m, tex, px, py, 1);
    }

    // ------------------------------------------------------------ モデル

    /** 人型の姿勢。角度はラジアン。walk は歩きの位相(0〜1 で 1 歩) */
    static final class Pose {
        double walk, stride = 0.65;
        float headPitch, rightArm, leftArm, rightArmYaw, leftArmYaw;
        /** 頭の左右の向き(体に対して、ラジアン) */
        float headYaw;
        Pose headYaw(double y) { headYaw = (float) y; return this; }
        boolean armsFromWalk = true, hurt, gold;
        ItemStack rightHand = ItemStack.EMPTY, leftHand = ItemStack.EMPTY;

        Pose walk(double w) { walk = w; return this; }
        Pose still() { stride = 0; return this; }
        Pose head(double p) { headPitch = (float) p; return this; }
        Pose right(double p) { rightArm = (float) p; armsFromWalk = false; return this; }
        Pose left(double p) { leftArm = (float) p; armsFromWalk = false; return this; }
        Pose leftYaw(double y) { leftArmYaw = (float) y; return this; }
        Pose hurt(boolean h) { hurt = h; return this; }
        Pose gold(boolean g) { gold = g; return this; }
        /** 鉄の防具一式(ヘルメット・チェストプレート・レギンス・ブーツ) */
        boolean iron;
        Pose iron(boolean i) { iron = i; return this; }
        /** 乗り物に座っている(BipedEntityModel.setAngles の riding と同じ脚と腕) */
        boolean riding;
        Pose riding(boolean r) { riding = r; return this; }
        Pose holdRight(ItemStack s) { rightHand = s; return this; }
        Pose holdLeft(ItemStack s) { leftHand = s; return this; }
        float turn;
        Pose turn(double deg) { turn = (float) deg; return this; }
        /** スペクテイター(PlayerEntityRenderer と同じく頭だけ。半透明) */
        boolean spectator;
        /** 死んで倒れる角度(度)。PreviewScene.Pose.tilt と同じく、画面の中で足元を中心に後ろへ倒れる */
        float tilt;
        Pose tilt(double deg) { tilt = (float) deg; return this; }
        Pose spectator(boolean s) { spectator = s; return this; }
        /** 怒って剣を振り上げて走るピグリン(CrossbowPosing.method_29351 と同じ角度) */
        Pose swordUp(double ageTicks) {
            right(-1.8849558 + Math.cos(ageTicks * 0.09) * 0.15);
            left(Math.cos(ageTicks * 0.19) * 0.5);
            return this;
        }
    }

    static Pose pose() {
        return new Pose();
    }

    /** 手を振る角度(0〜1 の振り) */
    static double swing(double t) {
        return -Math.sin(ease(t) * Math.PI) * 2.2;
    }

    enum Who { PLAYER, ZOMBIE, PIGLIN, SKELETON }

    /** 足元 (px, feet) に、右向き(facingRight)か左向きで描く */
    /** 次の biped を光らせる色(0xAARRGGBB。0 = 光らせない)。glowing で使う */
    private static int glow;

    /** draw の間に描く biped を、ゲームの発光と同じように色の輪郭で囲む */
    static void glowing(int argb, Runnable draw) {
        int before = glow;
        glow = argb;
        try {
            draw.run();
        } finally {
            glow = before;
        }
    }

    private static final float[][] GLOW_OFFSETS = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}, {-1, -1}, {1, -1}, {-1, 1}, {1, 1}};

    static void biped(MatrixStack m, Who who, float px, float feet, boolean facingRight, Pose p) {
        BipedEntityModel<?> model = who == Who.PLAYER ? Models.PLAYER : who == Who.ZOMBIE ? Models.ZOMBIE
                : who == Who.SKELETON ? Models.SKELETON : Models.PIGLIN;
        Identifier tex = who == Who.PLAYER ? STEVE : who == Who.ZOMBIE ? ZOMBIE_TEX : who == Who.SKELETON ? SKELETON_TEX : PIGLIN_TEX;
        model.child = false;
        model.riding = false;
        model.isSneaking = false;
        model.handSwingProgress = 0;
        for (ModelPart part : new ModelPart[]{model.head, model.helmet, model.torso, model.leftArm, model.rightArm, model.leftLeg, model.rightLeg}) {
            part.pitch = part.yaw = part.roll = 0;
        }
        float stride = (float) (Math.sin(p.walk * Math.PI * 2) * p.stride);
        model.leftLeg.pitch = stride;
        model.rightLeg.pitch = -stride;
        if (p.armsFromWalk) {
            model.leftArm.pitch = -stride;
            model.rightArm.pitch = stride;
        } else {
            model.rightArm.pitch = p.rightArm;
            model.leftArm.pitch = p.leftArm;
            model.rightArm.yaw = p.rightArmYaw;
            model.leftArm.yaw = p.leftArmYaw;
        }
        if (p.riding) {
            model.rightArm.pitch += -0.62831855F;
            model.leftArm.pitch += -0.62831855F;
            model.rightLeg.pitch = -1.4137167F;
            model.rightLeg.yaw = 0.31415927F;
            model.rightLeg.roll = 0.07853982F;
            model.leftLeg.pitch = -1.4137167F;
            model.leftLeg.yaw = -0.31415927F;
            model.leftLeg.roll = -0.07853982F;
        }
        model.head.pitch = p.headPitch;
        model.head.yaw = p.headYaw;
        model.helmet.copyPositionAndRotation(model.head);
        if (model instanceof PlayerEntityModel) {
            PlayerEntityModel<?> pm = (PlayerEntityModel<?>) model;
            pm.leftSleeve.copyPositionAndRotation(pm.leftArm);
            pm.rightSleeve.copyPositionAndRotation(pm.rightArm);
            pm.leftPantLeg.copyPositionAndRotation(pm.leftLeg);
            pm.rightPantLeg.copyPositionAndRotation(pm.rightLeg);
            pm.jacket.copyPositionAndRotation(pm.torso);
        }
        if (model instanceof PiglinEntityModel) {
            Models.PIGLIN.leftEar.roll = 0.5235988F;
            Models.PIGLIN.rightEar.roll = -0.5235988F;
        }
        VertexConsumerProvider.Immediate v = mc().getBufferBuilders().getEntityVertexConsumers();
        v.draw();
        if (glow != 0) {
            // 発光: 体・防具・持ち物の形を一色で 1px ずつずらし、本体より奥(z 170)に先に描く。
            // その上に本体(z 200 前後)を描くと、はみ出した輪郭だけが残る
            dev.acedia.mcsrpractice.state.IconHud.beginSilhouette(glow);
            try {
                for (float[] o : GLOW_OFFSETS) {
                    bipedBody(m, v, model, tex, px + o[0], feet + o[1], 170, facingRight, p, OverlayTexture.DEFAULT_UV);
                }
            } finally {
                dev.acedia.mcsrpractice.state.IconHud.endSilhouette();
            }
        }
        bipedBody(m, v, model, tex, px, feet, 200, facingRight, p, OverlayTexture.getUv(0, p.hurt));
    }

    private static void bipedBody(MatrixStack m, VertexConsumerProvider.Immediate v, BipedEntityModel<?> model, Identifier tex,
                                  float px, float feet, float z, boolean facingRight, Pose p, int overlay) {
        m.push();
        try {
            m.translate(px, feet, z);
            m.multiply(Vector3f.POSITIVE_Z.getDegreesQuaternion(facingRight ? -p.tilt : p.tilt));
            m.scale(16, 16, -16);
            m.multiply(Vector3f.POSITIVE_Y.getDegreesQuaternion((facingRight ? -90 : 90) + p.turn));
            m.translate(0, -1.5D, 0);
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
            DiffuseLighting.disableGuiDepthLighting();
            if (p.spectator) {
                model.setVisible(false);
                model.head.visible = true;
                model.helmet.visible = true;
                model.render(m, v.getBuffer(RenderLayer.getEntityTranslucent(tex)), 0xF000F0, overlay, 1, 1, 1, 0.5F);
                v.draw();
                model.setVisible(true);
                return;
            }
            model.render(m, v.getBuffer(model.getLayer(tex)), 0xF000F0, overlay, 1, 1, 1, 1);
            if (p.gold) {
                armor(m, v, model, overlay, GOLD_1, GOLD_2, false);
            }
            if (p.iron) {
                armor(m, v, model, overlay, IRON_1, IRON_2, true);
            }
            held(m, v, model, Arm.RIGHT, p.rightHand);
            held(m, v, model, Arm.LEFT, p.leftHand);
            v.draw();
        } finally {
            m.pop();
            DiffuseLighting.disableGuiDepthLighting();
            flat();
        }
    }

    /** ArmorFeatureRenderer と同じ: 外側(layer_1)に頭・胴・腕・足、内側(layer_2)にレギンスの胴と脚。helmet は頭の防具(帽子の層) */
    @SuppressWarnings({"rawtypes", "unchecked"})
    static void armor(MatrixStack m, VertexConsumerProvider v, BipedEntityModel model, int overlay,
                              Identifier layer1, Identifier layer2, boolean helmet) {
        BipedEntityModel outer = Models.ARMOR_OUTER;
        BipedEntityModel inner = Models.ARMOR_INNER;
        model.setAttributes(outer);
        model.setAttributes(inner);
        outer.setVisible(true);
        outer.helmet.visible = helmet;
        inner.setVisible(false);
        inner.torso.visible = true;
        inner.leftLeg.visible = true;
        inner.rightLeg.visible = true;
        outer.render(m, v.getBuffer(RenderLayer.getArmorCutoutNoCull(layer1)), 0xF000F0, overlay, 1, 1, 1, 1);
        inner.render(m, v.getBuffer(RenderLayer.getArmorCutoutNoCull(layer2)), 0xF000F0, overlay, 1, 1, 1, 1);
    }

    /** HeldItemFeatureRenderer と同じ位置に持たせる */
    static void held(MatrixStack m, VertexConsumerProvider v, BipedEntityModel<?> model, Arm arm, ItemStack stack) {
        if (stack.isEmpty()) {
            return;
        }
        m.push();
        model.setArmAngle(arm, m);
        m.multiply(Vector3f.POSITIVE_X.getDegreesQuaternion(-90.0F));
        m.multiply(Vector3f.POSITIVE_Y.getDegreesQuaternion(180.0F));
        boolean left = arm == Arm.LEFT;
        m.translate((left ? -1 : 1) / 16.0F, 0.125D, -0.625D);
        mc().getItemRenderer().renderItem(stack, left ? ModelTransformation.Mode.THIRD_PERSON_LEFT_HAND
                : ModelTransformation.Mode.THIRD_PERSON_RIGHT_HAND, 0xF000F0, OverlayTexture.DEFAULT_UV, m, v);
        m.pop();
    }

    /** エンダードラゴンの前の部分(頭・首・胴の前・前脚・たたんだ翼)。形と UV はバニラの DragonEntityModel と同じ */
    static final class DragonFront extends EntityModel<Entity> {
        final ModelPart head, jaw, neck, body, wing, wingTip, leg, legTip, foot;

        DragonFront() {
            textureWidth = 256;
            textureHeight = 256;
            head = new ModelPart(this);
            head.addCuboid("upperlip", -6.0F, -1.0F, -24.0F, 12, 5, 16, 0.0F, 176, 44);
            head.addCuboid("upperhead", -8.0F, -8.0F, -10.0F, 16, 16, 16, 0.0F, 112, 30);
            head.mirror = true;
            head.addCuboid("scale", -5.0F, -12.0F, -4.0F, 2, 4, 6, 0.0F, 0, 0);
            head.addCuboid("nostril", -5.0F, -3.0F, -22.0F, 2, 2, 4, 0.0F, 112, 0);
            head.mirror = false;
            head.addCuboid("scale", 3.0F, -12.0F, -4.0F, 2, 4, 6, 0.0F, 0, 0);
            head.addCuboid("nostril", 3.0F, -3.0F, -22.0F, 2, 2, 4, 0.0F, 112, 0);
            jaw = new ModelPart(this);
            jaw.setPivot(0.0F, 4.0F, -8.0F);
            jaw.addCuboid("jaw", -6.0F, 0.0F, -16.0F, 12, 4, 16, 0.0F, 176, 65);
            head.addChild(jaw);
            neck = new ModelPart(this);
            neck.addCuboid("box", -5.0F, -5.0F, -5.0F, 10, 10, 10, 0.0F, 192, 104);
            neck.addCuboid("scale", -1.0F, -9.0F, -3.0F, 2, 4, 6, 0.0F, 48, 0);
            body = new ModelPart(this);
            body.setPivot(0.0F, 4.0F, 8.0F);
            body.addCuboid("body", -12.0F, 0.0F, -16.0F, 24, 24, 64, 0.0F, 0, 0);
            body.addCuboid("scale", -1.0F, -6.0F, -10.0F, 2, 6, 12, 0.0F, 220, 53);
            body.addCuboid("scale", -1.0F, -6.0F, 10.0F, 2, 6, 12, 0.0F, 220, 53);
            body.addCuboid("scale", -1.0F, -6.0F, 30.0F, 2, 6, 12, 0.0F, 220, 53);
            wing = new ModelPart(this);
            wing.mirror = true;
            wing.setPivot(12.0F, 5.0F, 2.0F);
            wing.addCuboid("bone", 0.0F, -4.0F, -4.0F, 56, 8, 8, 0.0F, 112, 88);
            wing.addCuboid("skin", 0.0F, 0.0F, 2.0F, 56, 0, 56, 0.0F, -56, 88);
            wingTip = new ModelPart(this);
            wingTip.mirror = true;
            wingTip.setPivot(56.0F, 0.0F, 0.0F);
            wingTip.addCuboid("bone", 0.0F, -2.0F, -2.0F, 56, 4, 4, 0.0F, 112, 136);
            wingTip.addCuboid("skin", 0.0F, 0.0F, 2.0F, 56, 0, 56, 0.0F, -56, 144);
            wing.addChild(wingTip);
            leg = new ModelPart(this);
            leg.setPivot(12.0F, 20.0F, 2.0F);
            leg.addCuboid("main", -4.0F, -4.0F, -4.0F, 8, 24, 8, 0.0F, 112, 104);
            legTip = new ModelPart(this);
            legTip.setPivot(0.0F, 20.0F, -1.0F);
            legTip.addCuboid("main", -3.0F, -1.0F, -3.0F, 6, 24, 6, 0.0F, 226, 138);
            leg.addChild(legTip);
            foot = new ModelPart(this);
            foot.setPivot(0.0F, 23.0F, 0.0F);
            foot.addCuboid("main", -4.0F, 0.0F, -12.0F, 8, 4, 16, 0.0F, 144, 104);
            legTip.addChild(foot);
        }

        @Override
        public void setAngles(Entity entity, float a, float b, float c, float d, float e) {
        }

        /** 首の 5 つの節の下向きの角度(止まっている姿勢)。headDip だけ全部に足す(+ で頭が下がって前に出る) */
        static final float[] NECK = {0.3F, 0.5F, 0.7F, 0.8F, 0.9F};
        static float headDip;

        /** 止まっている姿勢。首を下に曲げ、頭をプレイヤーの方へ下げる */
        @Override
        public void render(MatrixStack m, VertexConsumer v, int light, int overlay, float r, float g, float b, float a) {
            m.push();
            m.translate(0.0D, -2.0D, -3.0D);
            float x = 0, y = 20, z = -12;
            for (float pitch : NECK) {
                pitch += headDip;
                neck.yaw = 0;
                neck.roll = 0;
                neck.pitch = pitch;
                neck.pivotX = x;
                neck.pivotY = y;
                neck.pivotZ = z;
                y += (float) Math.sin(pitch) * 10.0F;
                z -= (float) Math.cos(pitch) * 10.0F;
                neck.render(m, v, light, overlay);
            }
            head.pivotX = x;
            head.pivotY = y;
            head.pivotZ = z;
            head.yaw = 0;
            head.roll = 0;
            head.pitch = 0.55F;
            jaw.pitch = 0.15F;
            head.render(m, v, light, overlay);
            body.render(m, v, light, overlay);
            wing.pitch = 0.1F;
            wing.yaw = -0.25F;
            wing.roll = 0.9F;
            wingTip.roll = -1.6F;
            wing.render(m, v, light, overlay);
            leg.pitch = 0.3F;
            legTip.pitch = 0.6F;
            foot.pitch = -0.9F;
            leg.render(m, v, light, overlay);
            m.pop();
        }
    }

    /** ドラゴンを描く。原点 (px, py) は体の基準点、向きは左向き。scale はブロック→px。dip は首の角度に足す分 */
    static void dragon(MatrixStack m, float px, float py, float scale, boolean hurt, float dip) {
        DragonFront.headDip = dip;
        try {
            dragon(m, px, py, scale, hurt);
        } finally {
            DragonFront.headDip = 0;
        }
    }

    /** ドラゴンを描く。原点 (px, py) は体の基準点、向きは左向き。scale はブロック→px */
    static void dragon(MatrixStack m, float px, float py, float scale, boolean hurt) {
        VertexConsumerProvider.Immediate v = mc().getBufferBuilders().getEntityVertexConsumers();
        v.draw();
        m.push();
        try {
            m.translate(px, py, 150);
            m.scale(scale, scale, -scale);
            m.multiply(Vector3f.POSITIVE_Y.getDegreesQuaternion(90));
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
            DiffuseLighting.disableGuiDepthLighting();
            int overlay = OverlayTexture.getUv(0, hurt);
            Models.DRAGON.render(m, v.getBuffer(RenderLayer.getEntityCutoutNoCull(DRAGON_TEX)), 0xF000F0, overlay, 1, 1, 1, 1);
            v.draw();
            Models.DRAGON.render(m, v.getBuffer(RenderLayer.getEyes(DRAGON_EYES)), 0xF000F0, OverlayTexture.DEFAULT_UV, 1, 1, 1, 1);
            v.draw();
        } finally {
            m.pop();
            DiffuseLighting.disableGuiDepthLighting();
            flat();
        }
    }

    /** ボスバー(バニラの bars.png、ピンク)と名前。state 0 = 普通、1 = 水色(無敵の最初の10tick)、2 = 緑の縁 */
    static void bossBar(PreviewScene s, MatrixStack m, int width, int state) {
        float barW = 182, scale = (width - 16) / barW;
        float bx = 8, by = 9;
        flat();
        m.push();
        m.translate(bx, by, 450);
        m.scale(scale, scale, 1);
        String name = new TranslatableText("entity.minecraft.ender_dragon").getString();
        mc().textRenderer.drawWithShadow(m, name, (barW - mc().textRenderer.getWidth(name)) / 2, -10, 0xFFFFFF);
        mc().getTextureManager().bindTexture(BARS);
        RenderSystem.color4f(1, 1, 1, 1);
        DrawableHelper.drawTexture(m, 0, 0, 0, 0, 0, 182, 5, 256, 256);
        if (state == 1) {
            IconHud.beginSilhouette(PracticeConfig.INVUL_COLOR);
            try {
                DrawableHelper.drawTexture(m, 0, 0, 0, 0, 5, 182, 5, 256, 256);
            } finally {
                IconHud.endSilhouette();
            }
        } else {
            DrawableHelper.drawTexture(m, 0, 0, 0, 0, 5, 182, 5, 256, 256);
        }
        RenderSystem.color4f(1, 1, 1, 1);
        if (state == 2) {
            int c = 0xFF40E060;
            DrawableHelper.fill(m, -1, -1, 183, 0, c);
            DrawableHelper.fill(m, -1, 5, 183, 6, c);
            DrawableHelper.fill(m, -1, -1, 0, 6, c);
            DrawableHelper.fill(m, 182, -1, 183, 6, c);
        }
        m.pop();
    }

    static void ground(PreviewScene s, MatrixStack m, Identifier tex, int cols, int height) {
        for (int c = 0; c < cols; c++) {
            block(s, m, tex, c * 16, height - 16);
        }
    }

    static void sky(MatrixStack m, int w, int h, int top, int bottom) {
        flat();
        for (int y = 0; y < h; y++) {
            double p = y / (double) (h - 1);
            int r = (int) lerp(p, (top >> 16) & 255, (bottom >> 16) & 255);
            int g = (int) lerp(p, (top >> 8) & 255, (bottom >> 8) & 255);
            int b = (int) lerp(p, top & 255, bottom & 255);
            DrawableHelper.fill(m, 0, y, w, y + 1, 0xFF000000 | (r << 16) | (g << 8) | b);
        }
    }

    /** ほかの見本と同じ 8×6 */
    static final int COLS = 8, ROWS = 6;
    static final int W = COLS * 16, H = ROWS * 16, FEET = H - 16;

    /** Spawner ESP の見本から使う、横から見た人とゾンビ */
    static void sidePlayer(MatrixStack m, float x, float feet, boolean facingRight, boolean walking) {
        biped(m, Who.PLAYER, x, feet, facingRight, walking ? pose().walk(PreviewAnims.now() / 300.0) : pose().still());
    }

    static void sideZombie(MatrixStack m, float x, float feet) {
        double arms = -Math.PI / 1.5;
        biped(m, Who.ZOMBIE, x, feet, false, pose().still().right(arms).left(arms));
    }

    // ------------------------------------------------------------ 投げたアイテムの動き(ItemEntity と同じ: 重力 0.04、空気 0.98、地面 0.6×0.98)

    /** 投げてから ticks 後の位置(ブロック単位、横・上)。y0 は投げた高さ(足元から) */
    static double[] fly(double vx, double vy, double y0, double ticks) {
        double x = 0, y = y0, px = 0, py = y0;
        int n = (int) Math.floor(ticks);
        for (int i = 0; i <= n; i++) {
            px = x;
            py = y;
            vy -= 0.04;
            x += vx;
            y += vy;
            if (y <= 0) {
                y = 0;
                vy = 0;
            }
            double f = y <= 0.001 ? 0.6 * 0.98 : 0.98;
            vx *= f;
            vy *= 0.98;
        }
        double a = ticks - n;
        return new double[]{px + (x - px) * a, py + (y - py) * a};
    }

    static final float ITEM = 7 * 1.5F;

    /** 下に地面がないときの落ち方(空気 0.98、重力 0.04) */
    static double[] fall(double vx, double vy, double y0, double ticks) {
        double x = 0, y = y0, px = 0, py = y0;
        int n = (int) Math.floor(ticks);
        for (int i = 0; i <= n; i++) {
            px = x;
            py = y;
            vy -= 0.04;
            x += vx;
            y += vy;
            vx *= 0.98;
            vy *= 0.98;
        }
        double a = ticks - n;
        return new double[]{px + (x - px) * a, py + (y - py) * a};
    }

    /** プレイヤーが Q で落とす(前へ 0.3、上へ 0.1。目の高さ -0.3 から) */
    static double[] drop(double ticks) {
        return fly(0.3, 0.1, 1.62 - 0.3, ticks);
    }

    /** 交易の見本で金を落とす(PlayerEntity.dropItem の前へ 0.3 を 0.9 倍)。 */
    static double[] dropDown(double ticks) {
        return fly(0.3 * THROW_SCALE, 0.1, 1.62 - 0.3, ticks);
    }

    /** 交易の見本で、プレイヤーが金を落とす・ピグリンが交易品を投げる距離(ゲームの 0.9 倍) */
    static final double THROW_SCALE = 0.9;

    /** ピグリンが交易品を投げる(LookTargetUtil.give: 相手の方へ 0.3) */
    static double[] give(double ticks) {
        return fly(0.29 * THROW_SCALE, 0.07, 1.74 - 0.3, ticks);
    }

    /** 交易品が地面に落ちるまでの tick(give の y が 0 になる最初の tick) */
    static final int GIVE_LAND_TICK = landTick();

    static int landTick() {
        for (int i = 1; i < 60; i++) {
            if (give(i)[1] <= 0) {
                return i;
            }
        }
        return 11;
    }

    static final double ZOMBIE_SPEED = 1.62;   // ブロック/秒(1.16.1 のテストワールドで測った、追いかけてくるゾンビの速さ)
    static final double RUN_SPEED = 4.3;
    /**
     * ピグリンが金へ向かう速さ(ブロック/秒)。PiglinBrain は移動速度 0.35 × 1.0 で金へ歩く。mob の速さは
     * 移動速度の 2 乗に比例する(MobEntity.setMovementSpeed が前に進む入力にも同じ値を入れる)ので、ゾンビ(0.23)の実測 1.62 から
     * 1.62 × (0.35 / 0.23)² ≒ 3.75
     */
    static final double PIGLIN_WALK = 3.75;
}
