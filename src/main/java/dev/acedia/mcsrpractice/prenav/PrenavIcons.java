package dev.acedia.mcsrpractice.prenav;

import net.minecraft.client.MinecraftClient;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.resource.Resource;
import net.minecraft.util.Identifier;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

/**
 * prenav基準値の結果に出すアイコン。設定画面ではアイテムをそのまま描き、画像では同じアイテムの絵を使う。
 *
 * <pre>
 * 配置の id → アイコン
 *   スポナーだけ = スポナー / ＋チェスト = チェスト / ＋スケルトン = 弓 / ＋後ろに豚 = 生の豚肉
 *   何もなし = バリア / チェスト4個 = チェスト / ほかのスポナー = そのモブ
 * 見出し → アイコン: シルバーフィッシュ = シルバーフィッシュ / チェストのみ = チェスト / ほかのスポナー = スポナー
 * 設定画面では、mob の行は MobModels.mobPainter の模型を描く(それまではスポーンエッグ)。
 * 画像用の絵は、ゲームのリソース(リソースパック込み)から読む。モブはテクスチャから顔(シルバーフィッシュは横から見た姿)を切り出す。
 * チェストのアイテムは絵が1枚ではない(ブロックエンティティの模型)ので、画像では PrenavResults が簡単な形で描く。
 * </pre>
 */
public final class PrenavIcons {
    private PrenavIcons() {
    }

    private static final Map<String, ItemStack> STACKS = new HashMap<>();

    /** 設定画面に出すアイテム(毎フレーム作らないように覚えておく) */
    public static ItemStack stack(String id) {
        return STACKS.computeIfAbsent(id, k -> new ItemStack(item(CalibrationCase.baseId(k))));
    }

    public static ItemStack groupStack(String group) {
        String type = CalibrationCase.typeOfGroup(group);
        return STACKS.computeIfAbsent("group:" + group, k -> new ItemStack(
                type != null ? egg(type)
                        : CalibrationCase.GROUP_NONE.equals(group) ? Items.CHEST
                        : CalibrationCase.baseIdOfGroup(group) != null ? item(CalibrationCase.baseIdOfGroup(group)) : Items.SPAWNER));
    }

    /** スポナーの見出しのスポーンエッグ */
    private static Item egg(String type) {
        switch (type) {
            case "silverfish":
                return Items.SILVERFISH_SPAWN_EGG;
            case "zombie":
                return Items.ZOMBIE_SPAWN_EGG;
            case "skeleton":
                return Items.SKELETON_SPAWN_EGG;
            case "spider":
                return Items.SPIDER_SPAWN_EGG;
            case "cave_spider":
                return Items.CAVE_SPIDER_SPAWN_EGG;
            default:
                return Items.SPAWNER;
        }
    }

    private static Item item(String id) {
        // スポナーごとの配置(zombie_front・zombie_behind・zombie_skeleton1 など)
        if (id.endsWith("_front") || id.endsWith("_behind")) {
            return Items.CHEST;
        }
        if (id.matches(".+_skeleton\\d+")) {
            return Items.BOW;
        }
        switch (id) {
            case "silverfish":
                return Items.SPAWNER;
            case "sf_front":
            case "sf_behind":
            case "chests1":
            case "chests2":
            case "chests3":
            case "chests4":
            case "chests5":
                return Items.CHEST;
            case "sf_zombie1":
            case "sf_zombie2":
            case "sf_zombie3":
            case "sf_zombie4":
            case "sf_zombie5":
                return Items.ROTTEN_FLESH;
            case "sf_skeleton1": // までの結果(1体・5体)と
            case "sf_skeleton2":
            case "sf_skeleton3":
            case "sf_skeleton5":
                return Items.BOW;
            case "sf_hidden150":
                return Items.PORKCHOP;
            case "empty":
                return Items.BARRIER;
            case "zombie": // スポナーのみ(見出しの下の行はスポナー)
            case "skeleton":
            case "spider":
            case "cave_spider":
                return Items.SPAWNER;
            case "blaze":
                return Items.BLAZE_SPAWN_EGG;
            case "pig":
                return Items.PIG_SPAWN_EGG;
            case "magma_cube":
                return Items.MAGMA_CUBE_SPAWN_EGG;
            default:
                return Items.SPAWNER;
        }
    }

    /** 画像で使う絵の名前(チェストは null = 形で描く) */
    static String imageKey(String id) {
        Item it = item(CalibrationCase.baseId(id));
        return it == Items.CHEST ? null : id;
    }

    /**
     * 画像用の絵を読む(描画スレッドで呼ぶ。リソースはゲームのもの)。キーは配置の id と、見出し用の "group:<見出し>"。
     * 読めなかった絵は入れない(画像ではアイコンなしで描く)。
     */
    static Map<String, BufferedImage> load() {
        return load(PrenavIcons::read);
    }

    /** 絵の読み方を外から渡せる形(試験で、ゲームを起動せずに jar の絵から作るため) */
    static Map<String, BufferedImage> load(Function<String, BufferedImage> tex) {
        Map<String, BufferedImage> out = new HashMap<>();
        BufferedImage spawner = tex.apply("textures/block/spawner.png");
        put(out, "silverfish", spawner);
        put(out, "group:" + CalibrationCase.GROUP_OTHER, spawner);
        BufferedImage barrier = tex.apply("textures/item/barrier.png");
        put(out, "empty", barrier); // までの結果の「何もなし」
        BufferedImage bow = tex.apply("textures/item/bow.png");
        for (int n : new int[]{1, 2, 3, 5}) {
            put(out, "sf_skeleton" + n, bow);
        }
        for (String t : new String[]{"zombie", "skeleton", "spider", "cave_spider"}) {
            put(out, t, spawner); // スポナーのみの行
            for (int n = 1; n <= 3; n++) {
                put(out, t + "_skeleton" + n, bow);
            }
        }
        BufferedImage flesh = tex.apply("textures/item/rotten_flesh.png");
        for (int n = 1; n <= 5; n++) {
            put(out, "sf_zombie" + n, flesh);
        }
        BufferedImage porkchop = tex.apply("textures/item/porkchop.png");
        put(out, "sf_hidden150", porkchop);

        put(out, "group:" + CalibrationCase.GROUP_SF, silverfish(tex));
        put(out, "group:" + CalibrationCase.groupOf("zombie"), headFront(tex, "textures/entity/zombie/zombie.png", true));
        put(out, "group:" + CalibrationCase.groupOf("skeleton"), headFront(tex, "textures/entity/skeleton/skeleton.png", true));
        put(out, "group:" + CalibrationCase.groupOf("spider"), spider(tex, "textures/entity/spider/spider.png"));
        put(out, "group:" + CalibrationCase.groupOf("cave_spider"), caveSpider(tex));
        put(out, "blaze", headFront(tex, "textures/entity/blaze.png", false));
        put(out, "pig", pig(tex));
        put(out, "magma_cube", magmaCube(tex));
        return out;
    }

    private static void put(Map<String, BufferedImage> m, String k, BufferedImage v) {
        if (v != null) {
            m.put(k, v);
        }
    }

    private static BufferedImage read(String path) {
        try {
            Resource r = MinecraftClient.getInstance().getResourceManager().getResource(new Identifier("minecraft", path));
            try (InputStream in = r.getInputStream()) {
                return ImageIO.read(in);
            }
        } catch (Exception e) {
            return null;
        }
    }

    // ---- mobの顔: モブの絵(テクスチャ)から、模型の面を切り出して並べる ----
    // 座標はバニラの絵(幅64)のもの。リソースパックで大きい絵のときは、幅/64 倍して読む。
    // 箱の模型の絵の並び: 箱の絵の左上 (u,v)、大きさ 幅w・高さh・奥行きd のとき、正面は (u+d, v+d) から w×h、横は (u, v+d) から d×h。

    /** 頭の正面(8×8)。ゾンビ・スケルトン・ブレイズは頭の箱が (0,0)。ゾンビとスケルトンは帽子の層 (32,0) も重ねる */
    private static BufferedImage headFront(Function<String, BufferedImage> tex, String path, boolean hat) {
        BufferedImage t = tex.apply(path);
        if (t == null) {
            return null;
        }
        int s = scale(t);
        BufferedImage out = new BufferedImage(8 * s, 8 * s, BufferedImage.TYPE_INT_ARGB);
        copy(t, 8, 8, 8, 8, s, out, 0, 0);
        if (hat) {
            copy(t, 40, 8, 8, 8, s, out, 0, 0);
        }
        return out;
    }

    /** クモ・洞窟グモ: 頭の箱は (32,4)。光る目の絵(spider_eyes)も重ねる */
    private static BufferedImage spider(Function<String, BufferedImage> tex, String path) {
        BufferedImage t = tex.apply(path);
        if (t == null) {
            return null;
        }
        int s = scale(t);
        BufferedImage out = new BufferedImage(8 * s, 8 * s, BufferedImage.TYPE_INT_ARGB);
        copy(t, 40, 12, 8, 8, s, out, 0, 0);
        BufferedImage eyes = tex.apply("textures/entity/spider_eyes.png");
        if (eyes != null && scale(eyes) == s) {
            copy(eyes, 40, 12, 8, 8, s, out, 0, 0);
        }
        return out;
    }

    /** ブタ: 頭の正面に鼻(箱 (16,16)、4×3×1。頭の正面の横2〜5・縦4〜6)を重ねる */
    private static BufferedImage pig(Function<String, BufferedImage> tex) {
        BufferedImage t = tex.apply("textures/entity/pig/pig.png");
        if (t == null) {
            return null;
        }
        int s = scale(t);
        BufferedImage out = new BufferedImage(8 * s, 8 * s, BufferedImage.TYPE_INT_ARGB);
        copy(t, 8, 8, 8, 8, s, out, 0, 0);
        copy(t, 17, 17, 4, 3, s, out, 2 * s, 4 * s);
        return out;
    }

    /** マグマキューブ: 1段ずつ8枚の板(8×1×8)。i 段目の板の絵は (0,i)、ただし2段目は (24,10)、3段目は (24,19) */
    private static BufferedImage magmaCube(Function<String, BufferedImage> tex) {
        BufferedImage t = tex.apply("textures/entity/slime/magmacube.png");
        if (t == null) {
            return null;
        }
        int s = scale(t);
        BufferedImage out = new BufferedImage(8 * s, 8 * s, BufferedImage.TYPE_INT_ARGB);
        for (int i = 0; i < 8; i++) {
            int u = i == 2 || i == 3 ? 24 : 0;
            int v = i == 2 ? 10 : i == 3 ? 19 : i;
            copy(t, u + 8, v + 8, 8, 1, s, out, 0, i * s);
        }
        return out;
    }

    /**
     * シルバーフィッシュ: 顔は 3×2 と小さく、横から見ただけでは灰色の帯にしか見えないので、模型を斜め上から見た立体で描く。
     * 7つの節と背中の3枚の毛を、SilverfishEntityModel と同じ大きさ・位置・絵で置く。
     */
    private static BufferedImage silverfish(Function<String, BufferedImage> tex) {
        BufferedImage t = tex.apply("textures/entity/silverfish.png");
        if (t == null) {
            return null;
        }
        int[][] size = {{3, 2, 2}, {4, 3, 2}, {6, 4, 3}, {3, 3, 3}, {2, 2, 3}, {2, 1, 2}, {1, 1, 2}};
        int[][] uv = {{0, 0}, {0, 4}, {0, 9}, {0, 16}, {0, 22}, {11, 0}, {13, 4}};
        float[] z = new float[7];
        z[0] = -3.5f;
        for (int i = 1; i < 7; i++) {
            z[i] = z[i - 1] + (size[i - 1][2] + size[i][2]) * 0.5f;
        }
        ModelIcon m = new ModelIcon(t);
        for (int i = 0; i < 7; i++) {
            int w = size[i][0], h = size[i][1], d = size[i][2];
            m.box(uv[i][0], uv[i][1], -w * 0.5f, 24 - h, z[i] - d * 0.5f, w, h, d);
        }
        m.box(20, 0, -5, 16, z[2] - 1.5f, 10, 8, 3);
        m.box(20, 11, -3, 20, z[4] - 1.5f, 6, 4, 3);
        m.box(20, 18, -3, 19, z[1] - 1.5f, 6, 5, 2);
        return m.render(35, -25, 64);
    }

    /** 洞窟グモ: クモの顔の右下に、毒の効果のアイコン(インベントリの横に出るもの)を小さく重ねる */
    private static BufferedImage caveSpider(Function<String, BufferedImage> tex) {
        BufferedImage face = spider(tex, "textures/entity/spider/cave_spider.png");
        if (face == null) {
            return null;
        }
        BufferedImage poison = tex.apply("textures/mob_effect/poison.png");
        if (poison == null) {
            return face;
        }
        // 顔 8 マスを 9 倍(72px)、毒(18px)を 1.5 倍(27px)にして右下に
        int n = 72;
        BufferedImage out = new BufferedImage(n, n, BufferedImage.TYPE_INT_ARGB);
        java.awt.Graphics2D g = out.createGraphics();
        g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        g.drawImage(face, 0, 0, n, n, null);
        int p = n * 3 / 8;
        g.drawImage(poison, n - p, n - p, p, p, null);
        g.dispose();
        return out;
    }

    /**
     * 箱の模型を、絵(テクスチャ)を貼って斜めから描く小さな描画器。ゲームの描画は使わない(画像はゲームの外でも作れるように)。
     * 座標は模型のもの(y は下向き)。面の絵の位置は ModelPart.Cuboid と同じ並び。
     */
    static final class ModelIcon {
        private final BufferedImage tex;
        private final int s;
        private final java.util.List<float[][]> quads = new java.util.ArrayList<>();
        private final java.util.List<Float> shades = new java.util.ArrayList<>();

        ModelIcon(BufferedImage tex) {
            this.tex = tex;
            this.s = scale(tex);
        }

        /** 箱1つ。(u,v) は絵の左上、(x,y,z) は箱の角、(w,h,d) は大きさ */
        void box(int u, int v, float x, float y, float z, float w, float h, float d) {
            float f = x + w, g = y + h, k = z + d;
            float j0 = u, k0 = u + d, l0 = u + d + w, m0 = u + d + w + w, n0 = u + d + w + d, o0 = u + d + w + d + w;
            float p0 = v, q0 = v + d, r0 = v + d + h;
            float[] a = {x, y, z}, b = {f, y, z}, c = {f, g, z}, e = {x, g, z};
            float[] a2 = {x, y, k}, b2 = {f, y, k}, c2 = {f, g, k}, e2 = {x, g, k};
            // 模型の y は下向きなので、y が小さい面が上(ゲームの DOWN の面が、見た目の上)
            quad(new float[][]{b2, a2, a, b}, k0, p0, l0, q0, 1.0f);
            quad(new float[][]{c, e, e2, c2}, l0, q0, m0, p0, 0.5f);
            quad(new float[][]{a, a2, e2, e}, j0, q0, k0, r0, 0.7f);
            quad(new float[][]{b, a, e, c}, k0, q0, l0, r0, 0.85f);
            quad(new float[][]{b2, b, c, c2}, l0, q0, n0, r0, 0.7f);
            quad(new float[][]{a2, b2, c2, e2}, n0, q0, o0, r0, 0.85f);
        }

        private void quad(float[][] p, float u1, float v1, float u2, float v2, float shade) {
            float[][] q = new float[4][];
            float[][] t = {{u2, v1}, {u1, v1}, {u1, v2}, {u2, v2}};
            for (int i = 0; i < 4; i++) {
                q[i] = new float[]{p[i][0], p[i][1], p[i][2], t[i][0], t[i][1]};
            }
            quads.add(q);
            shades.add(shade);
        }

        /** yaw(度)で縦軸まわり、pitch(度。負で見下ろす)で傾けて、平行投影で描く。出来上がりは size×size(縦横の比は保って真ん中) */
        BufferedImage render(double yawDeg, double pitchDeg, int size) {
            double cy = Math.cos(Math.toRadians(yawDeg)), sy = Math.sin(Math.toRadians(yawDeg));
            double cp = Math.cos(Math.toRadians(pitchDeg)), sp = Math.sin(Math.toRadians(pitchDeg));
            java.util.List<double[][]> proj = new java.util.ArrayList<>();
            double minX = Double.MAX_VALUE, minY = Double.MAX_VALUE, maxX = -Double.MAX_VALUE, maxY = -Double.MAX_VALUE;
            for (float[][] q : quads) {
                double[][] r = new double[4][];
                for (int i = 0; i < 4; i++) {
                    double x = q[i][0], y = -q[i][1], z = q[i][2];
                    double x1 = x * cy + z * sy, z1 = -x * sy + z * cy;
                    double y2 = y * cp - z1 * sp, z2 = y * sp + z1 * cp;
                    r[i] = new double[]{x1, -y2, z2, q[i][3], q[i][4]};
                    minX = Math.min(minX, x1);
                    maxX = Math.max(maxX, x1);
                    minY = Math.min(minY, -y2);
                    maxY = Math.max(maxY, -y2);
                }
                proj.add(r);
            }
            double scale = (size - 2) / Math.max(maxX - minX, maxY - minY);
            double ox = (size - (maxX - minX) * scale) / 2 - minX * scale;
            double oy = (size - (maxY - minY) * scale) / 2 - minY * scale;
            BufferedImage out = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
            double[] depth = new double[size * size];
            java.util.Arrays.fill(depth, Double.MAX_VALUE);
            for (int qi = 0; qi < proj.size(); qi++) {
                double[][] r = proj.get(qi);
                for (double[] v : r) {
                    v[0] = v[0] * scale + ox;
                    v[1] = v[1] * scale + oy;
                }
                tri(r[0], r[1], r[2], shades.get(qi), out, depth);
                tri(r[0], r[2], r[3], shades.get(qi), out, depth);
            }
            return out;
        }

        /** 三角形1つ。手前(z が小さい)を残し、絵の透明なところは描かない */
        private void tri(double[] a, double[] b, double[] c, float shade, BufferedImage out, double[] depth) {
            double area = (b[0] - a[0]) * (c[1] - a[1]) - (b[1] - a[1]) * (c[0] - a[0]);
            if (Math.abs(area) < 1e-9) {
                return;
            }
            int x0 = Math.max(0, (int) Math.floor(Math.min(a[0], Math.min(b[0], c[0]))));
            int x1 = Math.min(out.getWidth() - 1, (int) Math.ceil(Math.max(a[0], Math.max(b[0], c[0]))));
            int y0 = Math.max(0, (int) Math.floor(Math.min(a[1], Math.min(b[1], c[1]))));
            int y1 = Math.min(out.getHeight() - 1, (int) Math.ceil(Math.max(a[1], Math.max(b[1], c[1]))));
            for (int py = y0; py <= y1; py++) {
                for (int px = x0; px <= x1; px++) {
                    double x = px + 0.5, y = py + 0.5;
                    double w0 = ((b[0] - x) * (c[1] - y) - (b[1] - y) * (c[0] - x)) / area;
                    double w1 = ((c[0] - x) * (a[1] - y) - (c[1] - y) * (a[0] - x)) / area;
                    double w2 = 1 - w0 - w1;
                    if (w0 < -1e-6 || w1 < -1e-6 || w2 < -1e-6) {
                        continue;
                    }
                    double z = w0 * a[2] + w1 * b[2] + w2 * c[2];
                    int i = py * out.getWidth() + px;
                    if (z >= depth[i]) {
                        continue;
                    }
                    double u = w0 * a[3] + w1 * b[3] + w2 * c[3];
                    double v = w0 * a[4] + w1 * b[4] + w2 * c[4];
                    int tx = Math.min(tex.getWidth() - 1, Math.max(0, (int) Math.floor(u * s)));
                    int ty = Math.min(tex.getHeight() - 1, Math.max(0, (int) Math.floor(v * s)));
                    int p = tex.getRGB(tx, ty);
                    if ((p >>> 24) == 0) {
                        continue;
                    }
                    depth[i] = z;
                    int rr = (int) (((p >> 16) & 0xFF) * shade);
                    int gg = (int) (((p >> 8) & 0xFF) * shade);
                    int bb = (int) ((p & 0xFF) * shade);
                    out.setRGB(px, py, 0xFF000000 | (rr << 16) | (gg << 8) | bb);
                }
            }
        }
    }

    private static int scale(BufferedImage t) {
        return Math.max(1, t.getWidth() / 64);
    }

    /** 絵の (u,v) から w×h(バニラの大きさ)を、s 倍で dst の (x,y) に重ねる(透明なところは下を残す) */
    private static void copy(BufferedImage src, int u, int v, int w, int h, int s, BufferedImage dst, int x, int y) {
        for (int j = 0; j < h * s; j++) {
            for (int i = 0; i < w * s; i++) {
                int sx = u * s + i;
                int sy = v * s + j;
                int dx = x + i;
                int dy = y + j;
                if (sx >= src.getWidth() || sy >= src.getHeight() || dx < 0 || dy < 0 || dx >= dst.getWidth() || dy >= dst.getHeight()) {
                    continue;
                }
                int p = src.getRGB(sx, sy);
                if ((p >>> 24) != 0) {
                    dst.setRGB(dx, dy, p | 0xFF000000);
                }
            }
        }
    }
}
