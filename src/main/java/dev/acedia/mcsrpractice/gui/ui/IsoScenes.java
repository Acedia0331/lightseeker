package dev.acedia.mcsrpractice.gui.ui;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.texture.SpriteAtlasTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Matrix4f;
import org.lwjgl.opengl.GL11;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;

/**
 * 目標の見本の場面を斜め上から(アイソメトリック)描く。
 *
 * <pre>
 * 面の並びは、PreviewTerrainDump で書き出した本物の地形(scenes-big.jsonl)から、開発用のスクリプトで先に作っておく
 * (assets/mcsrpractice/preview/iso/場面.txt.gz)。ここでは並んでいる順に描くだけ(奥から手前の順になっている)。
 * 見え方: 上の面の菱形は横 2:縦 1、縦の辺は横幅の半分。1 ブロックの横幅は 24 単位(画面で 12px)。
 * ブロックの絵はミップマップを使わず最近傍で取る(縮めたときに隣の絵がにじんで線が出るのを防ぐ)。
 * 明るさは上の面 1・東 0.85・南 0.7、ターゲットより奥ほど暗い(霧)。手前の地形(足元より上)と上の天井は切り落としてある。
 * ファイル: P 何枚目の面の前にプレイヤーを描くか・足元(×4)・持ち物 / T 絵の名前 / 面ごとに 絵・4 つの角(×4)・uv(16 分の 1)・色・透明度
 * </pre>
 */
final class IsoScenes {
    private IsoScenes() {
    }

    static final class Scene {
        Identifier[] tex;
        /** 面ごとに 8 つの座標(16 単位)と uv 4 つ */
        float[][] q;
        int[] texOf;
        int[] color;
        float[] alpha;
        int playerAt;
        float px, py;
        String item;
    }

    private static final Map<String, Scene> CACHE = new HashMap<>();

    /** 場面(なければ null) */
    static Scene get(String key) {
        if (CACHE.containsKey(key)) {
            return CACHE.get(key);
        }
        Scene s = load(key);
        CACHE.put(key, s);
        return s;
    }

    private static Scene load(String key) {
        try (InputStream in = IsoScenes.class.getResourceAsStream("/assets/mcsrpractice/preview/iso/" + key + ".txt.gz")) {
            if (in == null) {
                return null;
            }
            BufferedReader r = new BufferedReader(new InputStreamReader(new GZIPInputStream(in), StandardCharsets.UTF_8));
            Scene s = new Scene();
            List<float[]> qs = new ArrayList<>();
            List<int[]> meta = new ArrayList<>();
            List<Float> alphas = new ArrayList<>();
            String line;
            while ((line = r.readLine()) != null) {
                if (line.isEmpty() || line.startsWith("#")) {
                    continue;
                }
                String[] p = line.split(" ");
                if (p[0].equals("P")) {
                    s.playerAt = Integer.parseInt(p[1]);
                    s.px = Integer.parseInt(p[2]) / 4F;
                    s.py = Integer.parseInt(p[3]) / 4F;
                    s.item = p[4];
                } else if (p[0].equals("T")) {
                    s.tex = new Identifier[p.length - 1];
                    for (int i = 1; i < p.length; i++) {
                        s.tex[i - 1] = new Identifier("minecraft", "block/" + p[i]);
                    }
                } else {
                    float[] f = new float[12];
                    for (int i = 0; i < 8; i++) {
                        f[i] = Integer.parseInt(p[1 + i]) / 4F;
                    }
                    for (int i = 0; i < 4; i++) {
                        f[8 + i] = Float.parseFloat(p[9 + i]);
                    }
                    qs.add(f);
                    meta.add(new int[]{Integer.parseInt(p[0]), Integer.parseInt(p[13], 16)});
                    alphas.add(Integer.parseInt(p[14]) / 100F);
                }
            }
            s.q = qs.toArray(new float[0][]);
            s.texOf = new int[qs.size()];
            s.color = new int[qs.size()];
            s.alpha = new float[qs.size()];
            for (int i = 0; i < qs.size(); i++) {
                s.texOf[i] = meta.get(i)[0];
                s.color[i] = meta.get(i)[1];
                s.alpha[i] = alphas.get(i);
            }
            return s;
        } catch (Exception e) {
            return null;
        }
    }

    /** 半分の枠の左上 (ox, 0) から描く。プレイヤーは決まった順番で player を呼ぶ(足元は (ox + s.px, s.py)) */
    static void draw(MatrixStack m, Scene s, float ox, Runnable player) {
        MinecraftClient mc = MinecraftClient.getInstance();
        Sprite[] sp = new Sprite[s.tex.length];
        for (int i = 0; i < sp.length; i++) {
            sp[i] = mc.getSpriteAtlas(SpriteAtlasTexture.BLOCK_ATLAS_TEX).apply(s.tex[i]);
        }
        Matrix4f mat = m.peek().getModel();
        Tessellator ts = Tessellator.getInstance();
        BufferBuilder bb = ts.getBuffer();
        mc.getTextureManager().bindTexture(SpriteAtlasTexture.BLOCK_ATLAS_TEX);
        int minFilter = GL11.glGetTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER);
        int magFilter = GL11.glGetTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER);
        try {
            begin(mc, bb);
            for (int i = 0; i < s.q.length; i++) {
                if (i == s.playerAt) {
                    ts.draw();
                    player.run();
                    begin(mc, bb);
                }
                float[] f = s.q[i];
                Sprite t = sp[s.texOf[i]];
                int c = s.color[i];
                float r = ((c >> 16) & 255) / 255F, g = ((c >> 8) & 255) / 255F, b = (c & 255) / 255F, a = s.alpha[i];
                // 絵の端を少しだけ内側から取る(隣の絵を拾わない)
                float u0 = t.getFrameU(inset(f[8], f[10])), v0 = t.getFrameV(inset(f[9], f[11]));
                float u1 = t.getFrameU(inset(f[10], f[8])), v1 = t.getFrameV(inset(f[11], f[9]));
                bb.vertex(mat, ox + f[0], f[1], 0).color(r, g, b, a).texture(u0, v0).next();
                bb.vertex(mat, ox + f[2], f[3], 0).color(r, g, b, a).texture(u1, v0).next();
                bb.vertex(mat, ox + f[4], f[5], 0).color(r, g, b, a).texture(u1, v1).next();
                bb.vertex(mat, ox + f[6], f[7], 0).color(r, g, b, a).texture(u0, v1).next();
            }
            ts.draw();
            if (s.playerAt >= s.q.length) {
                player.run();
            }
        } finally {
            mc.getTextureManager().bindTexture(SpriteAtlasTexture.BLOCK_ATLAS_TEX);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, minFilter);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, magFilter);
            RenderSystem.enableCull();
        }
    }

    /** uv(16 分の 1)を相手の側へ 0.02 だけ寄せる */
    private static float inset(float v, float other) {
        return v < other ? v + 0.02F : v > other ? v - 0.02F : v;
    }

    private static void begin(MinecraftClient mc, BufferBuilder bb) {
        PreviewScene.flat();
        RenderSystem.disableCull();
        mc.getTextureManager().bindTexture(SpriteAtlasTexture.BLOCK_ATLAS_TEX);
        // ミップマップを使わず最近傍(プレイヤーを描いた後にも毎回かけ直す)
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        bb.begin(GL11.GL_QUADS, VertexFormats.POSITION_COLOR_TEXTURE);
    }
}
