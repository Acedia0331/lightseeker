package dev.acedia.mcsrpractice.gui.ui;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.texture.SpriteAtlasTexture;
import net.minecraft.client.util.ScreenshotUtils;
import net.minecraft.util.Identifier;
import org.lwjgl.opengl.GL11;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.GZIPInputStream;

/**
 * SeedPicker の構造物の見本を、ゲームの中でテクスチャから描く。
 *
 * <pre>
 * 面の並び(assets/mcsrpractice/preview/seed/構造物[_型].txt.gz)は、本物の 1.16.1 のワールドから切り取った地形を
 * 開発用のスクリプトで斜め上から見た形にしたもの(奥から手前の順)。
 * Minecraft のテクスチャで描いた絵を配らないよう、遊んでいる人のゲームのテクスチャで描く。
 * 小さく描くとテクスチャがざらつくので、設定画面を開いたときに 1 回だけ、画面に出さない枠へ 4 倍(2048 × 1536)で描き、
 * Lanczos でなめらかに 512 × 384 へ縮めた絵を作っておく(廃要塞・ネザー要塞は面積の平均)。
 * 明るさは 1 を超えることがある(ネザー要塞は 1.2 倍)ので、色は半分で持ち、テクスチャとの掛け算を 2 倍にする。
 * </pre>
 */
final class SeedScenes {
    private SeedScenes() {
    }

    private static final int FRAME_W = 256, FRAME_H = 192, SCALE = 8, OUT_W = 512, OUT_H = 384;

    private static final class Scene {
        int bg;
        String[] tex;
        float[][] q;
        int[] texOf;
        int[] color;
        float[] alpha;
    }

    private static final Map<String, Identifier> DONE = new HashMap<>();
    private static final Set<String> FAILED = new HashSet<>();

    /** 作っている途中の見本 */
    private static final Set<String> PENDING = new HashSet<>();
    /** 面の並びを読むのと縮めるのは別のスレッドで(画面が止まらないように) */
    private static final java.util.concurrent.ExecutorService WORKER = java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "mcsrpractice-seed-preview");
        t.setDaemon(true);
        return t;
    });
    /** 設定画面を開いたときに、先に作っておく見本 */
    private static final String[] PRELOAD = {"village", "buried_treasure", "shipwreck", "desert_pyramid", "ruined_portal",
            "bastion_housing", "bastion_stable", "bastion_treasure", "bastion_bridge", "fortress", "route_lava"};

    /** 見本の絵(512 × 384)。まだできていない・描けなければ null(まだなら作り始める) */
    static Identifier texture(String key) {
        Identifier id = DONE.get(key);
        if (id == null && !FAILED.contains(key) && !PENDING.contains(key)) {
            start(key);
        }
        return id;
    }

    /**
     * 設定画面を開いている間、まだできていない見本を1つずつ作る。前の1つができてから次を始める。
     * 描くのは画面のスレッドで1回だけ。読むのと縮めるのは別のスレッド
     */
    public static void preloadOne() {
        if (!PENDING.isEmpty()) {
            return;
        }
        for (String k : PRELOAD) {
            if (!DONE.containsKey(k) && !FAILED.contains(k)) {
                start(k);
                return;
            }
        }
    }

    private static void start(String key) {
        PENDING.add(key);
        MinecraftClient mc = MinecraftClient.getInstance();
        WORKER.execute(() -> {
            Scene s;
            try {
                s = load(key);
            } catch (Throwable e) {
                s = null;
                System.err.println("[mcsrpractice] seed preview " + key + ": " + e);
            }
            final Scene scene = s;
            mc.execute(() -> {
                if (scene == null) {
                    fail(key);
                    return;
                }
                final NativeImage big;
                try {
                    big = render(scene);
                } catch (Throwable e) {
                    System.err.println("[mcsrpractice] seed preview " + key + ": " + e);
                    fail(key);
                    return;
                }
                WORKER.execute(() -> {
                    NativeImage small = null;
                    try {
                        // 廃要塞・ネザー要塞は壁の模様がざらつくので、Lanczos ではなく面積の平均で縮める
                        small = key.startsWith("bastion") || key.startsWith("fortress") || key.startsWith("route") ? boxShrink(big) : shrink(big);
                        String dump = System.getProperty("mcsr.seed.dump"); // 開発用: 描いた絵を書き出す
                        if (dump != null) {
                            java.nio.file.Path dir = mc.runDirectory.toPath().resolve(dump);
                            java.nio.file.Files.createDirectories(dir);
                            small.writeFile(dir.resolve(key + ".png"));
                        }
                    } catch (Throwable e) {
                        System.err.println("[mcsrpractice] seed preview " + key + ": " + e);
                    } finally {
                        big.close();
                    }
                    final NativeImage done = small;
                    mc.execute(() -> {
                        PENDING.remove(key);
                        if (done == null) {
                            FAILED.add(key);
                            return;
                        }
                        Identifier id = new Identifier("mcsrpractice", "seed_preview/" + key);
                        mc.getTextureManager().registerTexture(id, new NativeImageBackedTexture(done));
                        DONE.put(key, id);
                    });
                });
            });
        });
    }

    private static void fail(String key) {
        PENDING.remove(key);
        FAILED.add(key);
    }

    private static Scene load(String key) throws Exception {
        try (InputStream in = SeedScenes.class.getResourceAsStream("/assets/mcsrpractice/preview/seed/" + key + ".txt.gz")) {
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
                if (p[0].equals("B")) {
                    s.bg = Integer.parseInt(p[1], 16);
                } else if (p[0].equals("T")) {
                    s.tex = new String[p.length - 1];
                    System.arraycopy(p, 1, s.tex, 0, s.tex.length);
                } else {
                    float[] f = new float[12];
                    for (int i = 0; i < 8; i++) {
                        f[i] = Integer.parseInt(p[1 + i]) / 16F;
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
        }
    }

    // ---- 4 倍で描く

    private static final int TEXTURE_ENV = 0x2300, TEXTURE_ENV_MODE = 0x2200, COMBINE = 0x8570, COMBINE_RGB = 0x8571,
            COMBINE_ALPHA = 0x8572, RGB_SCALE = 0x8573, SOURCE0_RGB = 0x8580, SOURCE1_RGB = 0x8581, SOURCE0_ALPHA = 0x8588,
            SOURCE1_ALPHA = 0x8589, OPERAND0_RGB = 0x8590, OPERAND1_RGB = 0x8591, OPERAND0_ALPHA = 0x8598, OPERAND1_ALPHA = 0x8599,
            PRIMARY_COLOR = 0x8577;

    private static NativeImage render(Scene s) {
        MinecraftClient mc = MinecraftClient.getInstance();
        int w = FRAME_W * SCALE, h = FRAME_H * SCALE;
        boolean scissor = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
        Framebuffer fb = new Framebuffer(w, h, true, MinecraftClient.IS_SYSTEM_MAC);
        RenderSystem.matrixMode(GL11.GL_PROJECTION);
        RenderSystem.pushMatrix();
        RenderSystem.loadIdentity();
        RenderSystem.ortho(0, FRAME_W, FRAME_H, 0, -1, 1);
        RenderSystem.matrixMode(GL11.GL_MODELVIEW);
        RenderSystem.pushMatrix();
        RenderSystem.loadIdentity();
        try {
            fb.setClearColor(((s.bg >> 16) & 255) / 255F, ((s.bg >> 8) & 255) / 255F, (s.bg & 255) / 255F, 1F);
            fb.clear(MinecraftClient.IS_SYSTEM_MAC);
            fb.beginWrite(true);
            RenderSystem.disableDepthTest();
            RenderSystem.disableCull();
            RenderSystem.disableAlphaTest();
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.color4f(1, 1, 1, 1);
            drawFaces(mc, s);
            return ScreenshotUtils.takeScreenshot(w, h, fb);
        } finally {
            RenderSystem.activeTexture(0x84C0);
            GL11.glTexEnvf(TEXTURE_ENV, RGB_SCALE, 1F);
            GL11.glTexEnvi(TEXTURE_ENV, TEXTURE_ENV_MODE, GL11.GL_MODULATE);
            RenderSystem.enableTexture();
            RenderSystem.enableAlphaTest();
            RenderSystem.enableCull();
            RenderSystem.enableDepthTest();
            RenderSystem.matrixMode(GL11.GL_PROJECTION);
            RenderSystem.popMatrix();
            RenderSystem.matrixMode(GL11.GL_MODELVIEW);
            RenderSystem.popMatrix();
            fb.endWrite();
            fb.delete();
            mc.getFramebuffer().beginWrite(true);
            if (scissor) {
                GL11.glEnable(GL11.GL_SCISSOR_TEST);
            }
        }
    }

    private static void drawFaces(MinecraftClient mc, Scene s) {
        java.util.function.Function<Identifier, Sprite> atlas = mc.getSpriteAtlas(SpriteAtlasTexture.BLOCK_ATLAS_TEX);
        Sprite[] sprites = new Sprite[s.tex.length];
        Identifier[] files = new Identifier[s.tex.length];
        for (int i = 0; i < s.tex.length; i++) {
            String t = s.tex[i];
            if (t.startsWith("b:")) {
                sprites[i] = atlas.apply(new Identifier("minecraft", "block/" + t.substring(2)));
            } else if (t.startsWith("e:")) {
                files[i] = new Identifier("minecraft", "textures/" + t.substring(2) + ".png");
            }
        }
        Tessellator ts = Tessellator.getInstance();
        BufferBuilder bb = ts.getBuffer();
        int current = -2; // -1 = 塗りつぶし
        boolean open = false;
        for (int i = 0; i < s.q.length; i++) {
            int ti = s.texOf[i];
            int kind = s.tex[ti].startsWith("#") ? -1 : ti;
            boolean sameBinding = kind == current || (kind >= 0 && current >= 0 && sprites[kind] != null && sprites[current] != null);
            if (!sameBinding || !open) {
                if (open) {
                    ts.draw();
                }
                bind(mc, kind, sprites, files);
                bb.begin(GL11.GL_QUADS, kind < 0 ? VertexFormats.POSITION_COLOR : VertexFormats.POSITION_COLOR_TEXTURE);
                open = true;
            }
            current = kind;
            float[] f = s.q[i];
            float a = s.alpha[i];
            if (kind < 0) {
                float c = 8 / 255F;
                for (int k = 0; k < 4; k++) {
                    bb.vertex(f[k * 2], f[k * 2 + 1], 0).color(c, c, 20 / 255F, a).next();
                }
                continue;
            }
            int col = s.color[i];
            float r = ((col >> 16) & 255) / 255F, g = ((col >> 8) & 255) / 255F, b = (col & 255) / 255F;
            float u0, v0, u1, v1;
            Sprite sp = sprites[kind];
            if (sp != null) {
                u0 = sp.getFrameU(f[8]);
                v0 = sp.getFrameV(f[9]);
                u1 = sp.getFrameU(f[10]);
                v1 = sp.getFrameV(f[11]);
            } else {
                u0 = f[8] / 64F;
                v0 = f[9] / 64F;
                u1 = f[10] / 64F;
                v1 = f[11] / 64F;
            }
            bb.vertex(f[0], f[1], 0).color(r, g, b, a).texture(u0, v0).next();
            bb.vertex(f[2], f[3], 0).color(r, g, b, a).texture(u1, v0).next();
            bb.vertex(f[4], f[5], 0).color(r, g, b, a).texture(u1, v1).next();
            bb.vertex(f[6], f[7], 0).color(r, g, b, a).texture(u0, v1).next();
        }
        if (open) {
            ts.draw();
        }
    }

    /** 次の面の絵を使えるようにする(最近傍で取る。色の掛け算は 2 倍) */
    private static void bind(MinecraftClient mc, int kind, Sprite[] sprites, Identifier[] files) {
        if (kind < 0) {
            RenderSystem.disableTexture();
            return;
        }
        RenderSystem.enableTexture();
        mc.getTextureManager().bindTexture(sprites[kind] != null ? SpriteAtlasTexture.BLOCK_ATLAS_TEX : files[kind]);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        RenderSystem.activeTexture(0x84C0);
        GL11.glTexEnvi(TEXTURE_ENV, TEXTURE_ENV_MODE, COMBINE);
        GL11.glTexEnvi(TEXTURE_ENV, COMBINE_RGB, GL11.GL_MODULATE);
        GL11.glTexEnvi(TEXTURE_ENV, SOURCE0_RGB, GL11.GL_TEXTURE);
        GL11.glTexEnvi(TEXTURE_ENV, OPERAND0_RGB, GL11.GL_SRC_COLOR);
        GL11.glTexEnvi(TEXTURE_ENV, SOURCE1_RGB, PRIMARY_COLOR);
        GL11.glTexEnvi(TEXTURE_ENV, OPERAND1_RGB, GL11.GL_SRC_COLOR);
        GL11.glTexEnvi(TEXTURE_ENV, COMBINE_ALPHA, GL11.GL_MODULATE);
        GL11.glTexEnvi(TEXTURE_ENV, SOURCE0_ALPHA, GL11.GL_TEXTURE);
        GL11.glTexEnvi(TEXTURE_ENV, OPERAND0_ALPHA, GL11.GL_SRC_ALPHA);
        GL11.glTexEnvi(TEXTURE_ENV, SOURCE1_ALPHA, PRIMARY_COLOR);
        GL11.glTexEnvi(TEXTURE_ENV, OPERAND1_ALPHA, GL11.GL_SRC_ALPHA);
        GL11.glTexEnvf(TEXTURE_ENV, RGB_SCALE, 2F);
    }

    // ---- Lanczos(a = 3)で 4 分の 1 に縮める

    /** 面積の平均で縮める(4 × 4 画素の平均) */
    private static NativeImage boxShrink(NativeImage big) {
        int fx = big.getWidth() / OUT_W, fy = big.getHeight() / OUT_H;
        NativeImage out = new NativeImage(OUT_W, OUT_H, false);
        for (int y = 0; y < OUT_H; y++) {
            for (int x = 0; x < OUT_W; x++) {
                int r = 0, g = 0, b = 0;
                for (int dy = 0; dy < fy; dy++) {
                    for (int dx = 0; dx < fx; dx++) {
                        int c = big.getPixelColor(x * fx + dx, y * fy + dy);
                        r += c & 255;
                        g += (c >> 8) & 255;
                        b += (c >> 16) & 255;
                    }
                }
                int n = fx * fy;
                out.setPixelColor(x, y, 0xFF000000 | ((b + n / 2) / n << 16) | ((g + n / 2) / n << 8) | (r + n / 2) / n);
            }
        }
        return out;
    }

    private static NativeImage shrink(NativeImage big) {
        int bw = big.getWidth(), bh = big.getHeight();
        float[][] rows = new float[3][OUT_W * bh];
        int[][] idx = new int[OUT_W][];
        float[][] wts = new float[OUT_W][];
        weights(bw, OUT_W, idx, wts);
        for (int y = 0; y < bh; y++) {
            for (int x = 0; x < OUT_W; x++) {
                float r = 0, g = 0, b = 0;
                for (int k = 0; k < idx[x].length; k++) {
                    int c = big.getPixelColor(idx[x][k], y);
                    float wt = wts[x][k];
                    r += (c & 255) * wt;
                    g += ((c >> 8) & 255) * wt;
                    b += ((c >> 16) & 255) * wt;
                }
                rows[0][y * OUT_W + x] = r;
                rows[1][y * OUT_W + x] = g;
                rows[2][y * OUT_W + x] = b;
            }
        }
        int[][] yi = new int[OUT_H][];
        float[][] yw = new float[OUT_H][];
        weights(bh, OUT_H, yi, yw);
        NativeImage out = new NativeImage(OUT_W, OUT_H, false);
        for (int y = 0; y < OUT_H; y++) {
            for (int x = 0; x < OUT_W; x++) {
                float r = 0, g = 0, b = 0;
                for (int k = 0; k < yi[y].length; k++) {
                    int p = yi[y][k] * OUT_W + x;
                    float wt = yw[y][k];
                    r += rows[0][p] * wt;
                    g += rows[1][p] * wt;
                    b += rows[2][p] * wt;
                }
                out.setPixelColor(x, y, 0xFF000000 | (clamp(b) << 16) | (clamp(g) << 8) | clamp(r));
            }
        }
        return out;
    }

    private static int clamp(float v) {
        return Math.max(0, Math.min(255, Math.round(v)));
    }

    /** 縮める先の各画素が、元のどの画素をどの重みで足すか(端は内側の画素を使う) */
    private static void weights(int src, int dst, int[][] idx, float[][] wts) {
        double scale = src / (double) dst;
        double support = 3 * scale;
        for (int o = 0; o < dst; o++) {
            double center = (o + 0.5) * scale;
            int lo = (int) Math.floor(center - support), hi = (int) Math.ceil(center + support);
            int n = hi - lo;
            int[] is = new int[n];
            float[] ws = new float[n];
            double sum = 0;
            for (int k = 0; k < n; k++) {
                int i = lo + k;
                double x = (i + 0.5 - center) / scale;
                double wt = lanczos(x);
                is[k] = Math.max(0, Math.min(src - 1, i));
                ws[k] = (float) wt;
                sum += wt;
            }
            for (int k = 0; k < n; k++) {
                ws[k] /= sum;
            }
            idx[o] = is;
            wts[o] = ws;
        }
    }

    private static double lanczos(double x) {
        if (x == 0) {
            return 1;
        }
        if (Math.abs(x) >= 3) {
            return 0;
        }
        double px = Math.PI * x;
        return 3 * Math.sin(px) * Math.sin(px / 3) / (px * px);
    }
}
