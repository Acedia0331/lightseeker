package dev.acedia.mcsrpractice.gui.ui;

import static dev.acedia.mcsrpractice.gui.ui.PreviewScene.flat;
import static dev.acedia.mcsrpractice.gui.ui.PreviewScene.span;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.acedia.mcsrpractice.analysis.SilverfishFinder;
import dev.acedia.mcsrpractice.analysis.SpawnSpace;
import dev.acedia.mcsrpractice.analysis.SpawnerRenderer;
import dev.acedia.mcsrpractice.gui.ui.UiModel.Preview;
import dev.acedia.mcsrpractice.state.FinderPanel;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawableHelper;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.DiffuseLighting;
import net.minecraft.client.render.TexturedRenderLayers;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.render.entity.model.BlazeEntityModel;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.model.SilverfishEntityModel;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.texture.SpriteAtlasTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.util.math.Vector3f;
import net.minecraft.client.util.math.Vector4f;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Matrix4f;
import org.lwjgl.opengl.GL11;

import java.util.Random;

/**
 * Spawner ESP の見本。
 * ① はネザー要塞のブレイズスポナーを横から見た場面(スポナーの中で本物のモデルが回る・湧いたときの粒子)。
 * ②〜⑦ は一人称の場面を本物の遠近で描く(エンド要塞のポータル部屋。壁は半透明で、奥のスポナーが見える)。
 * 円グラフはバニラの F3 と同じ形・色(名前のハッシュ)で、割合は自動測定の値。
 */
final class SpawnerPreviews {
    private SpawnerPreviews() {
    }

    private static MinecraftClient mc() {
        return MinecraftClient.getInstance();
    }

    private static Identifier id(String path) {
        return new Identifier("minecraft", path);
    }

    private static final Identifier STONE_BRICKS = id("block/stone_bricks");
    private static final Identifier MOSSY = id("block/mossy_stone_bricks");
    private static final Identifier CRACKED = id("block/cracked_stone_bricks");
    private static final Identifier SPAWNER_TEX = id("block/spawner");
    private static final Identifier SILVERFISH_TEX = id("textures/entity/silverfish.png");
    private static final Identifier STEVE = id("textures/entity/steve.png");
    private static final Identifier WIDGETS = id("textures/gui/widgets.png");
    private static final Identifier NETHER_BRICKS = id("block/nether_bricks");
    private static final Identifier BLAZE_TEX = id("textures/entity/blaze.png");
    private static final ItemStack PICKAXE = new ItemStack(Items.IRON_PICKAXE);

    private static final class Models {
        static final SilverfishEntityModel<?> SILVERFISH = new SilverfishEntityModel<>();
        static final BlazeEntityModel<Entity> BLAZE = new BlazeEntityModel<>();
        static final PlayerEntityModel<?> PLAYER = new PlayerEntityModel<>(0, false);
    }

    private static long at(long period) {
        return PreviewAnims.now() % period;
    }

    private static Sprite block(Identifier id) {
        return mc().getSpriteAtlas(SpriteAtlasTexture.BLOCK_ATLAS_TEX).apply(id);
    }

    // ------------------------------------------------------------ 円グラフ(MinecraftClient.drawProfilerResults と同じ形)

    /** 名前のハッシュから出るバニラの色(ProfilerTiming.getColor) */
    private static int color(String name) {
        return (name.hashCode() & 0xAAAAAA) + 0x444444;
    }

    private static final int E = color("entities"), B = color("blockentities"), U = color("unspecified");

    /** 自動測定の値(何もしない)。blockentities / unspecified の割合(%) */
    private static final float[] EMPTY = {3.53F, 7.82F};
    private static final float[] SILVERFISH = {15.74F, 30.07F};
    /** 同じ種類が 2 個・スポナーとチェスト: 測定がないので近い値 */
    private static final float[] SILVERFISH_TWO = {24.0F, 33.0F};
    private static final float[] SILVERFISH_CHESTS = {30.0F, 20.0F};

    /** 中心 (cx, cy)、半径 r。並びは割合の大きい順(ProfileResult と同じ)、上から時計回り */
    private static void pie(MatrixStack m, float cx, float cy, float r, float[] bu) {
        float e = 100 - bu[0] - bu[1];
        float[][] parts = {{e, E}, {bu[0], B}, {bu[1], U}};
        java.util.Arrays.sort(parts, (a, b) -> Float.compare(b[0], a[0]));
        flat();
        RenderSystem.disableTexture();
        Matrix4f mat = m.peek().getModel();
        Tessellator ts = Tessellator.getInstance();
        BufferBuilder bb = ts.getBuffer();
        double d = 0;
        for (float[] p : parts) {
            int c = (int) p[1];
            int cr = c >> 16 & 255, cg = c >> 8 & 255, cb = c & 255;
            int l = (int) Math.floor(p[0] / 4.0) + 1;
            bb.begin(GL11.GL_TRIANGLE_FAN, VertexFormats.POSITION_COLOR);
            bb.vertex(mat, cx, cy, 300).color(cr, cg, cb, 255).next();
            for (int q = l; q >= 0; q--) {
                double f = (d + p[0] * q / (double) l) * Math.PI * 2 / 100.0;
                bb.vertex(mat, cx + (float) Math.sin(f) * r, cy - (float) Math.cos(f) * r * 0.5F, 300).color(cr, cg, cb, 255).next();
            }
            ts.draw();
            bb.begin(GL11.GL_TRIANGLE_STRIP, VertexFormats.POSITION_COLOR);
            for (int q = l; q >= 0; q--) {
                double f = (d + p[0] * q / (double) l) * Math.PI * 2 / 100.0;
                float g = (float) Math.sin(f) * r, h = (float) Math.cos(f) * r * 0.5F;
                if (h > 0) {
                    continue;
                }
                bb.vertex(mat, cx + g, cy - h, 300).color(cr >> 1, cg >> 1, cb >> 1, 255).next();
                bb.vertex(mat, cx + g, cy - h + r / 16F, 300).color(cr >> 1, cg >> 1, cb >> 1, 255).next();
            }
            ts.draw();
            d += p[0];
        }
        RenderSystem.enableTexture();
    }

    /** 円グラフの上のアイコン(FinderPanel と同じ絵)。x は左端 */
    private static void badge(MatrixStack m, SilverfishFinder.Kind kind, float x, float y, boolean drawn, int count, boolean chest, float factor) {
        flat();
        m.push();
        m.translate(x, y, 350);
        FinderPanel.badge(mc(), m, kind, 0, 0, drawn, count, chest, factor);
        m.pop();
        flat();
    }

    // ------------------------------------------------------------ 一人称の 3D(本物の遠近)

    /**
     * ウィンドウ(W×H)いっぱいの一人称の視点。目の位置 (0, 1.62, 0)、yaw 0 で +Z を向く。
     * BufferBuilder は頂点を CPU で変換して w を捨てるので、遠近の割り算はここで行う(面は細かく分けて描く)
     */
    static final class View {
        final Matrix4f pv;
        final Matrix4f gui;
        final float w, h;

        View(MatrixStack m, float w, float h, float yaw, float pitch, float fov) {
            this(m, w, h, yaw, pitch, fov, 1.62F);
        }

        /** eye は目の高さ(ブロック) */
        View(MatrixStack m, float w, float h, float yaw, float pitch, float fov, float eye) {
            this.w = w;
            this.h = h;
            gui = m.peek().getModel();
            pv = Matrix4f.viewboxMatrix(fov, w / h, 0.05F, 64F);
            pv.multiply(new Matrix4f(Vector3f.POSITIVE_X.getDegreesQuaternion(pitch)));
            pv.multiply(new Matrix4f(Vector3f.POSITIVE_Y.getDegreesQuaternion(yaw + 180)));
            pv.multiply(Matrix4f.translate(0, -eye, 0));
        }

        /** {画面x, 画面y, 奥行き, w}。w <= 0 はカメラの後ろ */
        float[] project(float x, float y, float z) {
            Vector4f v = new Vector4f(x, y, z, 1);
            v.transform(pv);
            float ww = v.getW();
            return new float[]{w / 2 + v.getX() / ww * w / 2, h / 2 - v.getY() / ww * h / 2, 300 - 100 * v.getZ() / ww, ww};
        }

        void vertex(BufferBuilder bb, float x, float y, float z, int shade, int a, float u, float vv) {
            float[] p = project(x, y, z);
            int r = shade * ((tint >> 16) & 255) / 255, g = shade * ((tint >> 8) & 255) / 255, b = shade * (tint & 255) / 255;
            bb.vertex(gui, p[0], p[1], p[2]).color(r, g, b, a).texture(u, vv).next();
        }
    }

    /** 1 ブロックの面。shade はバニラの明るさ(上 1.0・南北 0.8・東西 0.6) */
    private static void cube(BufferBuilder bb, View v, float x, float y, float z, Sprite s, float alpha,
                             boolean top, boolean north, boolean south, boolean west, boolean east) {
        int a = (int) (alpha * 255);
        if (top) face(bb, v, s, a, 255, x, y + 1, z, 1, 0, 0, 0, 0, 1);
        if (north) face(bb, v, s, a, 204, x, y + 1, z, 1, 0, 0, 0, -1, 0);
        if (south) face(bb, v, s, a, 204, x, y + 1, z + 1, 1, 0, 0, 0, -1, 0);
        if (west) face(bb, v, s, a, 153, x, y + 1, z, 0, 0, 1, 0, -1, 0);
        if (east) face(bb, v, s, a, 153, x + 1, y + 1, z, 0, 0, 1, 0, -1, 0);
    }

    /** 原点 (ox,oy,oz) から、u 方向・v 方向の 1×1 の面を 4×4 に分けて描く */
    private static void face(BufferBuilder bb, View v, Sprite s, int a, int shade,
                             float ox, float oy, float oz, float ux, float uy, float uz, float vx, float vy, float vz) {
        face(bb, v, s, a, shade, ox, oy, oz, ux, uy, uz, vx, vy, vz, 0, 0, 16, 16);
    }

    /** uv は sprite の中の範囲(0〜16) */
    static void face(BufferBuilder bb, View v, Sprite s, int a, int shade,
                             float ox, float oy, float oz, float ux, float uy, float uz, float vx, float vy, float vz,
                             float u0, float v0, float u1, float v1) {
        int n = 4;
        shade = (int) (shade * dim);
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < n; j++) {
                float a0 = i / (float) n, a1 = (i + 1) / (float) n, b0 = j / (float) n, b1 = (j + 1) / (float) n;
                float[][] c = {{a0, b0}, {a0, b1}, {a1, b1}, {a1, b0}};
                boolean behind = false;
                for (float[] k : c) {
                    if (v.project(ox + ux * k[0] + vx * k[1], oy + uy * k[0] + vy * k[1], oz + uz * k[0] + vz * k[1])[3] < 0.06F) {
                        behind = true;
                    }
                }
                if (behind) {
                    continue;
                }
                for (float[] k : c) {
                    v.vertex(bb, ox + ux * k[0] + vx * k[1], oy + uy * k[0] + vy * k[1], oz + uz * k[0] + vz * k[1], shade, a,
                            s.getFrameU(u0 + (u1 - u0) * k[0]), s.getFrameV(v0 + (v1 - v0) * k[1]));
                }
            }
        }
    }

    /** 右の壁の x(カメラの右 8 ブロック目) */
    private static final int RIGHT_WALL = -8;

    /** 手前の半透明の壁の位置と高さ(ブロック) */
    private static final int WALL_Z = 3, WALL_H = 2;

    /** 壁の奥は暗い */
    static float dim = 1;
    /** 面に掛ける色(草の上面など、バイオームの色が付くテクスチャ用) */
    static int tint = 0xFFFFFF;

    /** 床・壁に混ぜる石レンガ(苔・ひび)。位置から決まる */
    private static Sprite brick(int x, int y, int z) {
        int h = (x * 73856093) ^ (y * 19349663) ^ (z * 83492791);
        h = Math.abs(h % 9);
        return block(h == 0 ? MOSSY : h == 1 ? CRACKED : STONE_BRICKS);
    }

    /** チェスト(ChestBlockEntityRenderer の箱: 胴 14×10×14、ふた 14×5×14、留め金 2×4×1)。正面はカメラ側(-Z) */
    private static void chest(BufferBuilder bb, View v, Sprite s, int x, int y, int z) {
        float p = 1 / 16F;
        // 胴(テクスチャの 0,19 から)、ふた(0,0 から)
        chestBox(bb, v, s, x + p, y, z + p, 14, 10, 14, 0, 19);
        chestBox(bb, v, s, x + p, y + 9 * p, z + p, 14, 5, 14, 0, 0);
        // 留め金(ふたの正面に出っ張る)
        chestBox(bb, v, s, x + 7 * p, y + 7 * p, z, 2, 4, 1, 0, 0);
    }

    /**
     * ModelPart の箱の展開図どおりに 1 個描く。(ox,oy,oz) は手前・左・下の角、大きさと uv はテクスチャの画素(64×64)。
     * 展開図: 上面 (u+d, v)、正面 (u+d, v+d)、左右 (u, v+d)・(u+d+w, v+d)
     */
    private static void chestBox(BufferBuilder bb, View v, Sprite s, float ox, float oy, float oz, int w, int h, int d, int u, int vv) {
        float p = 1 / 16F, q = 16 / 64F, wx = w * p, hy = h * p, dz = d * p;
        int sh = (int) (255 * dim);
        // 上面
        face(bb, v, s, 255, 255, ox, oy + hy, oz + dz, wx, 0, 0, 0, 0, -dz, (u + d + w) * q, (vv + d) * q, (u + d + w + w) * q, vv * q);
        // 正面
        face(bb, v, s, 255, 204, ox, oy + hy, oz, wx, 0, 0, 0, -hy, 0, (u + d + w + d + w) * q, (vv + d) * q, (u + d + w + d) * q, (vv + d + h) * q);
        // 左右
        face(bb, v, s, 255, 153, ox, oy + hy, oz + dz, 0, 0, -dz, 0, -hy, 0, u * q, (vv + d) * q, (u + d) * q, (vv + d + h) * q);
        face(bb, v, s, 255, 153, ox + wx, oy + hy, oz, 0, 0, dz, 0, -hy, 0, (u + d + w) * q, (vv + d) * q, (u + d + w + d) * q, (vv + d + h) * q);
    }

    /** スポナーの位置(ブロックの角) */
    private static final class Spawner {
        final int x, y, z;
        Spawner(int x, int y, int z) { this.x = x; this.y = y; this.z = z; }
    }

    /**
     * ポータル部屋: 足元から奥へ続く石レンガの床、z=3 に半透明の石レンガの壁(高さ 2)、その奥の部屋(奥の壁 z=9)とスポナー。
     * spin はスポナーの中のシルバーフィッシュの角度(度)。
     */
    private static void room(MatrixStack m, int w, int h, float yaw, float pitch, Spawner[] spawners, float spin, boolean box) {
        room(m, w, h, yaw, pitch, 70, WALL_Z, 9, spawners, new int[0][], spin, box);
    }

    /** fov は縦の視野角(度)、wall は半透明の壁の z、back は奥の壁の z */
    private static void room(MatrixStack m, int w, int h, float yaw, float pitch, float fov, int wall, int back, Spawner[] spawners, int[][] chests, float spin, boolean box) {
        View v = new View(m, w, h, yaw, pitch, fov);
        int side = 12 + back;
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, MinecraftClient.IS_SYSTEM_MAC);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.enableTexture();
        RenderSystem.enableAlphaTest();
        RenderSystem.disableCull();
        DiffuseLighting.disable();
        mc().getTextureManager().bindTexture(SpriteAtlasTexture.BLOCK_ATLAS_TEX);
        Tessellator ts = Tessellator.getInstance();
        BufferBuilder bb = ts.getBuffer();
        // 床(手前から奥の壁まで)と、奥の壁・天井の代わりの暗い面
        // カメラの右 8 ブロック目(x = RIGHT_WALL。画面の右は -x)に壁を置き、床と壁はそこまで
        bb.begin(GL11.GL_QUADS, VertexFormats.POSITION_COLOR_TEXTURE);
        for (int x = RIGHT_WALL + 1; x <= side; x++) {
            for (int z = 0; z <= back; z++) {
                dim = z >= wall ? 0.45F : 1;
                cube(bb, v, x, -1, z, brick(x, -1, z), 1, true, false, false, false, false);
            }
        }
        dim = 0.35F;
        for (int x = RIGHT_WALL + 1; x <= side; x++) {
            for (int y = 0; y < 4; y++) {
                cube(bb, v, x, y, back, brick(x, y, back), 1, false, true, false, false, false);
            }
        }
        // 右の壁(カメラ側を向いた面だけ)
        for (int z = 0; z <= back; z++) {
            dim = z >= wall ? 0.4F : 0.85F;
            for (int y = 0; y < 4; y++) {
                cube(bb, v, RIGHT_WALL, y, z, brick(RIGHT_WALL, y, z), 1, false, false, false, false, true);
            }
        }
        ts.draw();
        // スポナー(カゴは両面。中で本物のシルバーフィッシュのモデルが回る)
        mc().getTextureManager().bindTexture(SpriteAtlasTexture.BLOCK_ATLAS_TEX);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        Sprite cage = block(SPAWNER_TEX);
        dim = 1;
        for (Spawner s : spawners) {
            bb.begin(GL11.GL_QUADS, VertexFormats.POSITION_COLOR_TEXTURE);
            cube(bb, v, s.x, s.y, s.z, cage, 1, true, true, true, true, true);
            ts.draw();
            float[] c0 = v.project(s.x + 0.5F, s.y, s.z + 0.5F), c1 = v.project(s.x + 0.5F, s.y + 1, s.z + 0.5F);
            float px = c0[1] - c1[1];
            MatrixStack ms = new MatrixStack();
            ms.peek().getModel().loadIdentity();
            ms.peek().getModel().multiply(v.gui);
            ms.translate(c0[0], c0[1], c0[2] + 1);
            ms.scale(px, -px, px);
            spawnerMob(ms, 0, 0, 0, spin, Models.SILVERFISH, SILVERFISH_TEX, 0.4F, 0.3F);
            // モデルの描画の後始末で、面の裏側の省略が戻り、奥行きの判定が切れるので、元に戻す
            DiffuseLighting.disable();
            RenderSystem.disableCull();
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
            mc().getTextureManager().bindTexture(SpriteAtlasTexture.BLOCK_ATLAS_TEX);
        }
        // チェスト(壁の奥)
        if (chests.length > 0) {
            mc().getTextureManager().bindTexture(TexturedRenderLayers.CHEST_ATLAS_TEXTURE);
            Sprite wood = mc().getSpriteAtlas(TexturedRenderLayers.CHEST_ATLAS_TEXTURE).apply(new Identifier("entity/chest/normal"));
            dim = 1;
            bb.begin(GL11.GL_QUADS, VertexFormats.POSITION_COLOR_TEXTURE);
            for (int[] c : chests) {
                chest(bb, v, wood, c[0], c[1], c[2]);
            }
            ts.draw();
            mc().getTextureManager().bindTexture(SpriteAtlasTexture.BLOCK_ATLAS_TEX);
        }
        // 手前の壁(z=3)。半透明で、奥のスポナーが透けて見える
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(false);
        dim = 1;
        bb.begin(GL11.GL_QUADS, VertexFormats.POSITION_COLOR_TEXTURE);
        for (int x = RIGHT_WALL + 1; x <= side; x++) {
            for (int y = 0; y < WALL_H; y++) {
                cube(bb, v, x, y, wall, brick(x, y, wall), 0.35F, y == WALL_H - 1, true, false, false, false);
            }
        }
        ts.draw();
        RenderSystem.depthMask(true);
        // 壁越しの枠(実際の表示と同じく、何よりも手前に描く)
        if (box) {
            for (Spawner s : spawners) {
                outline(v, s.x, s.y, s.z, 0xFFDDDDDD);
            }
        }
        RenderSystem.enableCull();
        flat();
    }

    private static void outline(View v, float x, float y, float z, int argb) {
        RenderSystem.disableDepthTest();
        RenderSystem.disableTexture();
        RenderSystem.lineWidth(2.0F);
        Tessellator ts = Tessellator.getInstance();
        BufferBuilder bb = ts.getBuffer();
        int r = argb >> 16 & 255, g = argb >> 8 & 255, b = argb & 255;
        bb.begin(GL11.GL_LINES, VertexFormats.POSITION_COLOR);
        float[][] c = {{0, 0, 0}, {1, 0, 0}, {1, 0, 1}, {0, 0, 1}, {0, 1, 0}, {1, 1, 0}, {1, 1, 1}, {0, 1, 1}};
        int[][] e = {{0, 1}, {1, 2}, {2, 3}, {3, 0}, {4, 5}, {5, 6}, {6, 7}, {7, 4}, {0, 4}, {1, 5}, {2, 6}, {3, 7}};
        for (int[] k : e) {
            for (int i : k) {
                float[] p = v.project(x + c[i][0], y + c[i][1], z + c[i][2]);
                bb.vertex(v.gui, p[0], p[1], 450).color(r, g, b, 255).next();
            }
        }
        ts.draw();
        RenderSystem.lineWidth(1.0F);
        RenderSystem.enableTexture();
        RenderSystem.enableDepthTest();
    }

    /**
     * スポナーの中で回る mob(MobSpawnerBlockEntityRenderer と同じ: 0.4 上げ、Y で回し、0.2 下げ、X に -30 度、大きさ 0.53125)。
     * (x, y, z) はブロックの中心の下。ms は上向きが +Y のワールドの座標
     */
    private static void spawnerMob(MatrixStack ms, float x, float y, float z, float spin,
                                   net.minecraft.client.render.entity.model.EntityModel<?> model, Identifier tex,
                                   float entityW, float entityH) {
        float g = 0.53125F;
        float hh = Math.max(entityW, entityH);
        if (hh > 1.0F) {
            g /= hh;
        }
        VertexConsumerProvider.Immediate vc = mc().getBufferBuilders().getEntityVertexConsumers();
        ms.push();
        ms.translate(x, y, z);
        ms.translate(0, 0.4F, 0);
        ms.multiply(Vector3f.POSITIVE_Y.getDegreesQuaternion(spin));
        ms.translate(0, -0.2F, 0);
        ms.multiply(Vector3f.POSITIVE_X.getDegreesQuaternion(-30));
        ms.scale(g, g, g);
        // LivingEntityRenderer
        ms.multiply(Vector3f.POSITIVE_Y.getDegreesQuaternion(180));
        ms.scale(-1, -1, 1);
        ms.translate(0, -1.501F, 0);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        DiffuseLighting.disableGuiDepthLighting();
        model.render(ms, vc.getBuffer(model.getLayer(tex)), 0xF000F0, OverlayTexture.DEFAULT_UV, 1, 1, 1, 1);
        vc.draw();
        ms.pop();
    }

    /** スポナーの中の角度。mob の回る速さは 1 tick に 10000 / (spawnDelay + 200) 度(MobSpawnerLogic) */
    private static float spinAt(long ms, int delayTicks) {
        return (float) (ms / 50.0 * 10000.0 / (delayTicks + 200)) % 360;
    }

    /** ほかの見本と同じ 8×6 */
    private static final int COLS = 8, ROWS = 6;
    private static final int W = COLS * 16, H = ROWS * 16;
    private static final float PIE_X = W - 24, PIE_Y = H - 14, PIE_R = 19;

    private static void crosshair(MatrixStack m) {
        flat();
        DrawableHelper.fill(m, W / 2 - 3, H / 2, W / 2 + 4, H / 2 + 1, 0xCCFFFFFF);
        DrawableHelper.fill(m, W / 2, H / 2 - 3, W / 2 + 1, H / 2 + 4, 0xCCFFFFFF);
    }

    private static final float ICON = 0.42F;

    /** 円グラフの上のスポナーのアイコン(1 個) */
    private static void pieIcon(MatrixStack m, boolean drawn, int count) {
        int px = Math.round(32 * ICON);
        badge(m, SilverfishFinder.Kind.SILVERFISH, PIE_X - px / 2F, PIE_Y - PIE_R * 0.5F - px - 3, drawn, count, false, ICON);
    }

    /** ホットバー(バニラの widgets.png)と、その左のアイコン */
    private static void hotbar(MatrixStack m, boolean icons, boolean chest) {
        flat();
        float s = 0.42F;
        float hx = W / 2F - 91 * s, hy = H - 22 * s - 1;
        m.push();
        m.translate(hx, hy, 300);
        m.scale(s, s, 1);
        mc().getTextureManager().bindTexture(WIDGETS);
        DrawableHelper.drawTexture(m, 0, 0, 0, 0, 0, 182, 22, 256, 256);
        m.pop();
        if (icons) {
            int px = Math.round(32 * 0.3F);
            badge(m, SilverfishFinder.Kind.SILVERFISH, hx - px - 3, H - px - 2, true, 0, false, 0.3F);
            if (chest) {
                badge(m, null, hx - px - 3 - 11, H - px - 1, true, 2, true, 0.3F);
            }
        }
    }

    // ------------------------------------------------------------ ② preemptive navigation(カード)

    /** 視点を右へ回すと、壁の向こうのスポナーが視界に入る → アイコン・枠・円グラフが変わる → 外れると戻る */
    static Preview card() {
        return (dh, m, x, y, w) -> {
            long t = at(5000L);
            // 20 ブロック先のスポナーへ、視野角 35 度で 45 度だけ視線を振る
            float yaw = 30 - 45 * (float) PreviewScene.ease(span(t, 0, 3500));
            Spawner sp = new Spawner(6, 0, 20);
            boolean inView = inView(yaw, sp, CARD_FOV);
            try (PreviewScene s = new PreviewScene(w)) {
                int height = s.window(m, x, y, COLS, ROWS, PreviewScene.Sky.END);
                // 16 ブロックより遠いので中の mob は回らない(MobSpawnerLogic.isPlayerInRange)
                room(m, W, H, yaw, 4, CARD_FOV, 16, 24, new Spawner[]{sp}, new int[0][], 135, inView);
                crosshair(m);
                pie(m, PIE_X, PIE_Y, PIE_R, inView ? SILVERFISH : EMPTY);
                if (inView) {
                    pieIcon(m, true, 0);
                }
                return height;
            }
        };
    }

    /** スポナーのある方向が視界(横 ±(FOV×画面の比)/2)に入っているか */
    private static final float CARD_FOV = 35;

    private static boolean inView(float yaw, Spawner s, float fov) {
        double dir = Math.toDegrees(Math.atan2(-(s.x + 0.5), s.z + 0.5));
        double half = Math.toDegrees(Math.atan(Math.tan(Math.toRadians(fov / 2)) * W / (double) H));
        double d = ((yaw - dir) % 360 + 540) % 360 - 180;
        return Math.abs(d) < half - 4;
    }

    // ------------------------------------------------------------ ③ 視界内のスポナーを表示する

    /** 2 秒ずつ: 1 個 → 同じ種類が 2 個(右下に個数)→ 描画されていない(半透明) */
    static Preview visible() {
        return (dh, m, x, y, w) -> {
            long t = at(6000L);
            int phase = (int) (t / 2000L);
            Spawner[] sps = phase == 1 ? new Spawner[]{new Spawner(-2, 0, 4), new Spawner(2, 0, 5)} : new Spawner[]{new Spawner(0, 0, 4)};
            try (PreviewScene s = new PreviewScene(w)) {
                int height = s.window(m, x, y, COLS, ROWS, PreviewScene.Sky.END);
                room(m, W, H, 0, 8, sps, spinAt(t, 400), false);
                crosshair(m);
                pie(m, PIE_X, PIE_Y, PIE_R, phase == 0 ? SILVERFISH : phase == 1 ? SILVERFISH_TWO : EMPTY);
                pieIcon(m, phase != 2, phase == 1 ? 2 : 0);
                return height;
            }
        };
    }

    // ------------------------------------------------------------ ④ スポナーを枠で囲んで表示する

    static Preview box() {
        return (dh, m, x, y, w) -> {
            long t = at(3000L);
            try (PreviewScene s = new PreviewScene(w)) {
                int height = s.window(m, x, y, COLS, ROWS, PreviewScene.Sky.END);
                room(m, W, H, 0, 8, new Spawner[]{new Spawner(0, 0, 4)}, spinAt(t, 400), t < 1500L);
                crosshair(m);
                return height;
            }
        };
    }

    // ------------------------------------------------------------ ⑤ 円グラフを閉じている間もアイコンを表示する

    static Preview strip() {
        return (dh, m, x, y, w) -> {
            try (PreviewScene s = new PreviewScene(w)) {
                int height = s.window(m, x, y, COLS, ROWS, PreviewScene.Sky.END);
                room(m, W, H, 0, 8, new Spawner[]{new Spawner(0, 0, 4)}, spinAt(at(2000L), 400), false);
                crosshair(m);
                hotbar(m, true, false);
                return height;
            }
        };
    }

    // ------------------------------------------------------------ ⑥ 視界内のチェストを表示する

    static Preview chests() {
        return (dh, m, x, y, w) -> {
            try (PreviewScene s = new PreviewScene(w)) {
                int height = s.window(m, x, y, COLS, ROWS, PreviewScene.Sky.END);
                // 視界内のチェスト 2 個(右下のアイコンの個数と同じ)
                room(m, W, H, 0, 8, 70, WALL_Z, 9, new Spawner[]{new Spawner(0, 0, 4)}, new int[][]{{3, 0, 4}, {-2, 0, 7}}, spinAt(at(2000L), 400), false);
                crosshair(m);
                pie(m, PIE_X, PIE_Y, PIE_R, SILVERFISH_CHESTS);
                int px = Math.round(32 * ICON);
                badge(m, SilverfishFinder.Kind.SILVERFISH, PIE_X - px - 1, PIE_Y - PIE_R * 0.5F - px - 3, true, 0, false, ICON);
                badge(m, null, PIE_X + 2, PIE_Y - PIE_R * 0.5F - px - 1, true, 2, true, ICON);
                return height;
            }
        };
    }

    // ------------------------------------------------------------ ⑦ 円グラフを開いている間は他の表示を隠す

    static Preview hide() {
        return (dh, m, x, y, w) -> {
            long t = at(4000L);
            boolean open = t >= 1500L && t < 3000L;
            try (PreviewScene s = new PreviewScene(w)) {
                int height = s.window(m, x, y, COLS, ROWS, PreviewScene.Sky.END);
                room(m, W, H, 0, 8, new Spawner[]{new Spawner(0, 0, 4)}, spinAt(t, 400), !open);
                crosshair(m);
                hotbar(m, !open, false);
                if (open) {
                    pie(m, PIE_X, PIE_Y, PIE_R, SILVERFISH);
                }
                return height;
            }
        };
    }

    // ------------------------------------------------------------ ① スポナーの稼働状態(横から見た場面)

    /** 柱の上・下のブロックを掘り始める時刻と、1 個にかかる時間(ネザーレンガを鉄のツルハシで 10 tick) */
    private static final long MINE_UP = 700, MINE_DOWN = 1500, MINE_MS = 500;
    /** 4 体湧いて満杯になる時刻、プレイヤーが離れ始める時刻、遠くなって止まる時刻(ms) */
    private static final long SPAWN = 3400, LEAVE = 5400, FAR = LEAVE + 550;
    private static final int FEET = H - 16;
    private static final float SPAWNER_X = 80, PILLAR_X = 48, PLAYER_X = 30;
    /** ブレイズ {x(px), 足元の高さ(ブロック), 奥行き(スポナーの中心から。ブロック)}。初めの 2 体は前からいて、残りの 4 体が湧く */
    private static final float[][] BLAZES = {{57, 2.3F, 1.5F}, {114, 2.5F, -1.2F},
            {64, 0, -1.8F}, {107, 0, 1.0F}, {70, 1, 2.4F}, {115, 1, -2.2F}};

    /**
     * 緑: プレイヤーが横の柱を掘ると、湧ける場所の割合が上がる → 4 体湧いて周りが 6 体になり、赤 → 離れると灰色で秒数が止まる。
     * 割合は、場面のブロック・ブレイズ・プレイヤーの位置から、実際の表示と同じ計算で出す
     */
    static Preview status() {
        return (dh, m, x, y, w) -> {
            long t = at(8000L);
            try (PreviewScene s = new PreviewScene(w)) {
                int height = s.window(m, x, y, COLS, ROWS, PreviewScene.Sky.NETHER);
                statusScene(s, m, t);
                return height;
            }
        };
    }

    private static void statusScene(PreviewScene s, MatrixStack m, long t) {
        flat();
        boolean far = t >= FAR;
        long run = Math.min(t, FAR); // 離れると秒数も回転も止まる
        for (int c = 0; c < COLS; c++) {
            s.block(m, NETHER_BRICKS, c, 0);
        }
        boolean up = t < MINE_UP + MINE_MS, down = t < MINE_DOWN + MINE_MS;
        int pillar = (int) (PILLAR_X / 16);
        if (down) {
            s.block(m, NETHER_BRICKS, pillar, 1);
            crack(s, m, pillar, 1, t - MINE_DOWN);
        }
        if (up) {
            s.block(m, NETHER_BRICKS, pillar, 2);
            crack(s, m, pillar, 2, t - MINE_UP);
        }
        // スポナーの中のブレイズ: 残りが少ないほど速く回る。湧くと残りが戻る
        double sec = run < SPAWN ? (SPAWN - run) / 1000.0 : 21.5 - (run - SPAWN) / 1000.0;
        float spin = 0;
        for (long k = 0; k < run; k += 50) {
            long delay = k < SPAWN ? (SPAWN - k) / 50 : 430 - (k - SPAWN) / 50;
            spin += 10000.0F / (delay + 200) * Math.min(50, run - k) / 50;
        }
        s.block(m, SPAWNER_TEX, SPAWNER_X, FEET - 16, 1);
        caged(m, SPAWNER_X + 8, FEET, spin % 360);
        s.block(m, SPAWNER_TEX, SPAWNER_X, FEET - 16, 0.45F);

        int blazes = t < SPAWN ? 2 : BLAZES.length;
        for (int i = 0; i < blazes; i++) {
            blaze(m, BLAZES[i][0], FEET - blazeUp(i, t) * 16, t / 50.0F + i * 17);
        }
        if (t >= SPAWN && t < SPAWN + 900L) {
            float[][] at = new float[4][];
            for (int i = 0; i < 4; i++) {
                at[i] = new float[]{BLAZES[i + 2][0], FEET - BLAZES[i + 2][1] * 16};
            }
            particles(m, t - SPAWN, SPAWNER_X + 8, FEET - 8, at);
        }

        // プレイヤー: 目の前の柱を上から掘る → 左へ走って離れる
        float px = PLAYER_X - (float) (Math.max(0, t - LEAVE) / 1000.0 * 5.6 * 16);
        boolean mineUp = t >= MINE_UP && up, mineDown = t >= MINE_DOWN && down;
        MobModels.Pose pose = MobModels.pose().holdRight(PICKAXE);
        if (t >= LEAVE) {
            pose.walk((t - LEAVE) / 300.0);
        } else {
            double look = 0.45 * PreviewScene.ease(span(t, MINE_UP + MINE_MS, MINE_DOWN)) * (1 - PreviewScene.ease(span(t, MINE_DOWN + MINE_MS, MINE_DOWN + MINE_MS + 300)));
            pose.still().head(look).left(0)
                    .right(mineUp || mineDown ? MobModels.swing((t - (mineUp ? MINE_UP : MINE_DOWN)) % 250 / 250.0) * 0.6 - 0.5 : -0.3);
        }
        if (px > -16) {
            MobModels.biped(m, MobModels.Who.PLAYER, px, FEET, t < LEAVE, pose);
        }

        // スポナーの上の文字(高さは SpawnerRenderer と同じ、足元から 1.4 ブロック)
        m.push();
        m.translate(SPAWNER_X + 8, FEET - 1.4F * 16, 400);
        m.scale(0.5F, 0.5F, 1);
        flat();
        SpawnerRenderer.label(m, mc().getBufferBuilders().getEntityVertexConsumers(), mc().textRenderer, sec,
                open(t, up, down, blazes, px), SpawnerRenderer.color(!far, blazes >= 6));
        m.pop();
        flat();
    }

    private static void crack(PreviewScene s, MatrixStack m, int col, int row, long since) {
        if (since >= 0) {
            s.crack(m, col, row, (int) (since * 10 / MINE_MS));
        }
    }

    /** ふわふわ浮いている高さ(ブロック)。湧いた 4 体は、湧いた所から浮き始める */
    private static float blazeUp(int i, long t) {
        long from = i < 2 ? 0 : SPAWN;
        return BLAZES[i][1] + (float) (1 - Math.cos((t - from) / 1000.0 * Math.PI)) * 0.15F;
    }

    /** 今の場面の、湧ける場所の割合。床は奥まで続き、柱はスポナーと同じ列の 1 本だけ */
    private static double open(long t, boolean up, boolean down, int blazes, float px) {
        SpawnSpace s = new SpawnSpace();
        s.addBody(-5, -1, -5, 6, 0, 6);
        double pillar = (PILLAR_X - SPAWNER_X) / 16;
        if (down) {
            s.addBody(pillar, 0, 0, pillar + 1, 1, 1);
        }
        if (up) {
            s.addBody(pillar, 1, 0, pillar + 1, 2, 1);
        }
        for (int i = 0; i < blazes; i++) {
            double y = blazeUp(i, t);
            body(s, (BLAZES[i][0] - SPAWNER_X) / 16, y, 0.5 + BLAZES[i][2]);
        }
        body(s, (px - SPAWNER_X) / 16, 0, 0.5);
        return s.ratio();
    }

    /** 幅 0.6・高さ 1.8 の体(ブレイズもプレイヤーも同じ) */
    private static void body(SpawnSpace s, double x, double y, double z) {
        s.addBody(x - 0.3, y, z - 0.3, x + 0.3, y + 1.8, z + 0.3);
    }

    /** 湧いたときの粒子: スポナー = 煙と炎 20 個(ワールドイベント 2004)、mob = POOF 20 個(playSpawnEffects) */
    private static void particles(MatrixStack m, long u, float sx, float sy, float[][] mobs) {
        Random r = new Random(7);
        SpriteAtlasTexture atlas = (SpriteAtlasTexture) mc().getTextureManager().getTexture(SpriteAtlasTexture.PARTICLE_ATLAS_TEX);
        flat();
        mc().getTextureManager().bindTexture(SpriteAtlasTexture.PARTICLE_ATLAS_TEX);
        for (int i = 0; i < 20; i++) {
            float x = sx + (r.nextFloat() - 0.5F) * 32, y = sy + (r.nextFloat() - 0.5F) * 32;
            int life = 300 + r.nextInt(500);
            if (u < life) {
                double p = u / (double) life;
                int frame = Math.min(7, (int) ((1 - p) * 8));
                // 煙: 色は 0〜0.3(暗い灰)、上へ
                float c = 0.1F + r.nextFloat() * 0.2F;
                RenderSystem.color4f(c, c, c, 1);
                sprite(m, atlas.getSprite(id("particle/generic_" + frame)), x, y - (float) (p * 4), 2.4F);
                RenderSystem.color4f(1, 1, 1, 1);
                if (u < life / 2) {
                    sprite(m, atlas.getSprite(id("particle/flame")), x, y, 1.6F);
                }
            } else {
                r.nextFloat();
            }
        }
        for (float[] mob : mobs) {
            for (int i = 0; i < 20; i++) {
                float x = mob[0] + (r.nextFloat() - 0.5F) * 10, y = mob[1] - r.nextFloat() * 29;
                int life = 400 + r.nextInt(400);
                if (u < life) {
                    double p = u / (double) life;
                    int frame = Math.min(7, (int) ((1 - p) * 8));
                    float c = 0.7F + r.nextFloat() * 0.3F;
                    RenderSystem.color4f(c, c, c, 1);
                    sprite(m, atlas.getSprite(id("particle/generic_" + frame)), x, y - (float) (p * 2), 3F);
                    RenderSystem.color4f(1, 1, 1, 1);
                }
            }
        }
    }

    private static void sprite(MatrixStack m, Sprite sp, float cx, float cy, float size) {
        m.push();
        m.translate(cx - size / 2, cy - size / 2, 360);
        m.scale(size / 16F, size / 16F, 1);
        DrawableHelper.drawSprite(m, 0, 0, 0, 16, 16, sp);
        m.pop();
    }

    /** 横から見たスポナーの中のブレイズ(本物のモデル。上向き +Y で回す) */
    private static void caged(MatrixStack m, float cx, float bottom, float spin) {
        Models.BLAZE.setAngles(null, 0, 0, 0, 0, 0);
        spawnerMob(side(m, cx, bottom, 250), 0, 0, 0, spin, Models.BLAZE, BLAZE_TEX, 0.6F, 1.8F);
        flat();
    }

    /** 飛んでいるブレイズ(左のプレイヤーの方を向く) */
    private static void blaze(MatrixStack m, float cx, float feet, float age) {
        Models.BLAZE.setAngles(null, 0, 0, age, 0, 0);
        MatrixStack ms = side(m, cx, feet, 200);
        // LivingEntityRenderer
        ms.multiply(Vector3f.POSITIVE_Y.getDegreesQuaternion(90));
        ms.scale(-1, -1, 1);
        ms.translate(0, -1.501F, 0);
        VertexConsumerProvider.Immediate vc = mc().getBufferBuilders().getEntityVertexConsumers();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        DiffuseLighting.disableGuiDepthLighting();
        Models.BLAZE.render(ms, vc.getBuffer(Models.BLAZE.getLayer(BLAZE_TEX)), 0xF000F0, OverlayTexture.DEFAULT_UV, 1, 1, 1, 1);
        vc.draw();
        flat();
    }

    /** 見本の (x, y) を原点に、上向き +Y・1 ブロック 16px にした座標 */
    private static MatrixStack side(MatrixStack m, float x, float y, float z) {
        MatrixStack ms = new MatrixStack();
        ms.peek().getModel().loadIdentity();
        ms.peek().getModel().multiply(m.peek().getModel());
        ms.translate(x, y, z);
        ms.scale(16, -16, 16);
        return ms;
    }
}
