package dev.acedia.mcsrpractice.gui.ui;

import static dev.acedia.mcsrpractice.gui.ui.ProjectilePreviews.*;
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

/** 軌道予測の説明アニメで使う地形・投げた物の飛び方・描画の部品。 */
final class ProjectileScene {
    private ProjectileScene() {
    }

    static final int COLS = 8, ROWS = 6;
    static final int W = COLS * 16, H = ROWS * 16;
    /** 1 ブロックの大きさ(px)。見本ごとに描く前に決める(遠くまで飛ぶ場面は小さく) */
    static float S = 8;
    /** 地形の配列の大きさ(ブロック) */
    static final int MAXW = 40, MAXH = 30;

    /** 今の大きさで窓に入る幅と高さ(ブロック) */
    static int bw() {
        return (int) Math.ceil(W / S);
    }

    static int bh() {
        return (int) Math.ceil(H / S);
    }

    static final Identifier GRASS = id("block/grass_block_side");
    static final Identifier DIRT = id("block/dirt");
    static final Identifier STONE = id("block/stone");
    static final Identifier LOG = id("block/oak_log");
    static final Identifier LEAVES = id("block/oak_leaves");
    static final Identifier PEARL_ITEM = id("item/ender_pearl");
    static final ItemStack PEARL = new ItemStack(Items.ENDER_PEARL);
    static final ItemStack BOW = new ItemStack(Items.BOW);

    /** TrajectoryRenderer の色 */
    static final int LINE = 0xFFFFFFFF;
    /** 壁越しの薄い線(TrajectoryRenderer の 1 回目、alpha 70) */
    static final int THROUGH_ALPHA = 70;

    static MinecraftClient mc() {
        return MinecraftClient.getInstance();
    }

    static Identifier id(String path) {
        return new Identifier("minecraft", path);
    }

    static float sx(double x) {
        return (float) (x * S);
    }

    static float sy(double y) {
        return (float) (H - y * S);
    }

    // ------------------------------------------------------------ 地形

    /** 場面の地形: 列ごとの地面の高さと、それ以外の固いブロック */
    static final class Terrain {
        final int[] ground = new int[MAXW + 2];
        final boolean[][] extra = new boolean[MAXW + 2][MAXH + 2];
        final Identifier[][] tex = new Identifier[MAXW + 2][MAXH + 2];
        /** 液体(溶岩など)。パールは液体に当たらない(RaycastContext の FluidHandling.NONE) */
        final Identifier[][] fluid = new Identifier[MAXW + 2][MAXH + 2];
        /** 地面の一番上と、その下のブロック */
        Identifier top = GRASS, fill = DIRT;
        /** 地面のマスの絵を決める(null なら top と fill)。depth は上から何マス目か(0 が一番上) */
        Painter painter;

        /** 断面の高さ。窓より上は、一番上の行と同じブロックが続くものとする(天井の上に埋まる割合を数えるため) */
        int dataH;

        /** 奥の地形(手前が空いている所に暗く描く。当たり判定はない) */
        final Identifier[][] back = new Identifier[MAXW + 2][MAXH + 2];

        /**
         * 本物のワールドから切り取った断面で作る。rows・backRows は上の行から、1 文字 = 1 ブロック(BLOCK_CHARS)。
         * '.' は空気、'L' は溶岩(当たらない)
         */
        Terrain data(String[] rows, String[] backRows) {
            for (int c = 0; c < ground.length; c++) {
                ground[c] = 0;
            }
            int h = rows.length;
            dataH = h;
            for (int i = 0; i < h; i++) {
                int r = h - 1 - i;
                for (int c = 0; c < rows[i].length(); c++) {
                    char f = rows[i].charAt(c), b = backRows[i].charAt(c);
                    if (f == 'L') {
                        fluid[c + 1][r] = LAVA;
                    } else if (f == '~') {
                        fluid[c + 1][r] = WATER;
                    } else if (f != '.') {
                        extra[c + 1][r] = true;
                        tex[c + 1][r] = blockTex(f);
                    }
                    if (b != '.') {
                        back[c + 1][r] = b == 'L' ? LAVA : blockTex(b);
                    }
                }
            }
            return this;
        }

        Terrain look(Identifier top, Identifier fill) {
            this.top = top;
            this.fill = fill;
            return this;
        }

        Terrain flat(int h) {
            for (int c = 0; c < ground.length; c++) {
                ground[c] = h;
            }
            return this;
        }

        Terrain ground(int from, int to, int h) {
            for (int c = from; c <= to; c++) {
                ground[c + 1] = h;
            }
            return this;
        }

        Terrain block(int c0, int c1, int r0, int r1, Identifier t) {
            for (int c = c0; c <= c1; c++) {
                for (int r = r0; r <= r1; r++) {
                    extra[c + 1][r] = true;
                    tex[c + 1][r] = t;
                }
            }
            return this;
        }

        boolean solid(int c, int r) {
            if (r < 0) {
                return true;
            }
            if (dataH > 0 && r >= dataH) {
                r = dataH - 1;
            }
            int i = Math.max(0, Math.min(ground.length - 1, c + 1));
            if (r < ground[i]) {
                return true;
            }
            return c >= -1 && c <= MAXW && r <= MAXH && extra[i][r];
        }

        /** その場所の地面の高さ(上にブロックがなければ) */
        int top(double x) {
            return ground[Math.max(0, Math.min(ground.length - 1, (int) Math.floor(x) + 1))];
        }

        void draw(MatrixStack m) {
            for (int c = -1; c <= bw(); c++) {
                for (int r = 0; r <= bh(); r++) {
                    Identifier t = null;
                    if (r < ground[c + 1]) {
                        int depth = ground[c + 1] - 1 - r;
                        t = painter != null ? painter.at(c, r, depth) : depth == 0 ? top : fill;
                    } else if (extra[c + 1][r]) {
                        t = tex[c + 1][r];
                    } else if (fluid[c + 1][r] != null) {
                        t = fluid[c + 1][r];
                    }
                    if (t != null) {
                        tile(m, t, sx(c), sy(r + 1), S);
                    } else if (back[c + 1][r] != null) {
                        tile(m, back[c + 1][r], sx(c), sy(r + 1), S, 0.42F);
                    }
                }
            }
        }
    }

    /**
     * 地形の 1 マス。1 ブロックが端数の px になると、隣の絵(テクスチャアトラス)がにじんで継ぎ目に線が出るので、
     * 絵の端を少し内側から取り、マスも少し重ねて描く
     */
    static void tile(MatrixStack m, Identifier id, float x, float y, float size) {
        tile(m, id, x, y, size, 1);
    }

    /** bright: 明るさ(奥の地形は暗く) */
    static void tile(MatrixStack m, Identifier id, float x, float y, float size, float bright) {
        net.minecraft.client.texture.Sprite sp = mc().getSpriteAtlas(SpriteAtlasTexture.BLOCK_ATLAS_TEX).apply(id);
        PreviewScene.flat();
        // 葉と水は灰色の絵に色を掛ける(トウヒの葉 0x619961・水 0x3F76E4)。葉は透ける所を抜き、水は半透明
        int tint = id.equals(SPRUCE_LEAVES) ? 0x619961 : id.equals(WATER) ? 0x3F76E4 : 0xFFFFFF;
        RenderSystem.color4f(bright * (tint >> 16 & 255) / 255F, bright * (tint >> 8 & 255) / 255F, bright * (tint & 255) / 255F, 1);
        mc().getTextureManager().bindTexture(SpriteAtlasTexture.BLOCK_ATLAS_TEX);
        RenderSystem.disableAlphaTest();
        if (id.equals(SPRUCE_LEAVES)) {
            RenderSystem.enableAlphaTest();
        } else if (id.equals(WATER)) {
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
        }
        // 半透明の水は重ねると継ぎ目が濃くなるので重ねない
        float in = 0.25F, o = id.equals(WATER) ? 0 : 0.15F;
        float u0 = sp.getFrameU(in), u1 = sp.getFrameU(16 - in), v0 = sp.getFrameV(in), v1 = sp.getFrameV(16 - in);
        Matrix4f mat = m.peek().getModel();
        BufferBuilder b = Tessellator.getInstance().getBuffer();
        b.begin(7, VertexFormats.POSITION_TEXTURE);
        b.vertex(mat, x - o, y + size + o, 0).texture(u0, v1).next();
        b.vertex(mat, x + size + o, y + size + o, 0).texture(u1, v1).next();
        b.vertex(mat, x + size + o, y - o, 0).texture(u1, v0).next();
        b.vertex(mat, x - o, y - o, 0).texture(u0, v0).next();
        b.end();
        BufferRenderer.draw(b);
        if (id.equals(WATER)) {
            RenderSystem.disableBlend();
        }
        RenderSystem.enableAlphaTest();
        RenderSystem.color4f(1, 1, 1, 1);
    }

    /** 断面の文字 → ブロックの絵(見づらくならないよう、種類はまとめてある) */
    static Identifier blockTex(char c) {
        switch (c) {
            case 'C': return id("block/crimson_nylium_side");
            case 'W': return id("block/warped_nylium_side");
            case 'q': return id("block/nether_quartz_ore");
            case 'g': return id("block/glowstone");
            case 'b': return id("block/nether_bricks");
            case 'P': return id("block/polished_blackstone_bricks");
            case 'k': return id("block/blackstone");
            case 'G': return id("block/gilded_blackstone");
            case 's': return STONE;
            case 'd': return DIRT;
            case 'r': return GRASS;
            case 'c': return id("block/coal_ore");
            case 'v': return id("block/gravel");
            case 'E': return id("block/end_stone");
            case 'O': return id("block/obsidian");
            case 'B': return id("block/bedrock");
            case 'S': return id("block/sand");
            case 'p': return id("block/spruce_log");
            case 'e': return SPRUCE_LEAVES;
            default: return id("block/netherrack");
        }
    }

    interface Painter {
        Identifier at(int c, int r, int depth);
    }

    static void sprite(MatrixStack m, Identifier id, float x, float y, float size, int tint) {
        PreviewScene.flat();
        mc().getTextureManager().bindTexture(SpriteAtlasTexture.BLOCK_ATLAS_TEX);
        RenderSystem.color4f(((tint >> 16) & 255) / 255.0F, ((tint >> 8) & 255) / 255.0F, (tint & 255) / 255.0F, 1);
        RenderSystem.disableAlphaTest();
        m.push();
        m.translate(x, y, 0);
        m.scale(size / 16.0F, size / 16.0F, 1);
        DrawableHelper.drawSprite(m, 0, 0, 0, 16, 16, mc().getSpriteAtlas(SpriteAtlasTexture.BLOCK_ATLAS_TEX).apply(id));
        m.pop();
        RenderSystem.enableAlphaTest();
        RenderSystem.color4f(1, 1, 1, 1);
    }

    // ------------------------------------------------------------ 飛び方

    /** 当たり判定の箱(ブロック単位、z は奥行き) */
    static final class Box {
        final double x0, y0, x1, y1, z0, z1;

        Box(double x0, double y0, double x1, double y1, double z0, double z1) {
            this.x0 = x0;
            this.y0 = y0;
            this.x1 = x1;
            this.y1 = y1;
            this.z0 = z0;
            this.z1 = z1;
        }
    }

    /** 飛んだ結果: 毎 tick の位置(最後は当たった点)、当たる前の位置、何に当たったか */
    static final class Flight {
        final List<double[]> points = new ArrayList<>();
        double[] hit;
        double[] before;
        boolean entity;
    }

    enum Kind {
        PEARL(1.5, 0.03), ARROW(3.0, 0.05);

        final double speed, gravity;

        Kind(double speed, double gravity) {
            this.speed = speed;
            this.gravity = gravity;
        }
    }

    /**
     * 目の高さ eyeY・向き pitch(度、下が正)で投げたときの飛び方。noise は {x, y, z} の正規乱数(ぶれ。null ならなし)。
     * ぶれは ProjectileEntity.setVelocity と同じく、向きの単位ベクトルに 正規乱数 × 0.0075 を足してから速さを掛ける
     */
    static Flight fly(Kind kind, Terrain t, double x, double eyeY, double pitch, double[] noise, Box target) {
        return fly(kind, t, x, eyeY, pitch, noise, target, 1);
    }

    /**
     * scale: 飛ぶ大きさを縮める割合。本物の飛距離(10° 上で約 24 ブロック)は見本の窓に入らないので、
     * 速さと重力に同じ割合を掛ける。空気抵抗は掛け算なので、軌道の形はそのままで、横も高さも scale 倍になる(時間は同じ)
     */
    static Flight fly(Kind kind, Terrain t, double x, double eyeY, double pitch, double[] noise, Box target, double scale) {
        double p = Math.toRadians(pitch);
        double dx = Math.cos(p), dy = -Math.sin(p), dz = 0;
        if (noise != null) {
            dx += noise[0] * 0.0075;
            dy += noise[1] * 0.0075;
            dz += noise[2] * 0.0075;
        }
        double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
        double vx = dx / len * kind.speed * scale, vy = dy / len * kind.speed * scale, vz = dz / len * kind.speed * scale;
        double px = x, py = eyeY - 0.1, pz = 0;
        Flight f = new Flight();
        f.points.add(new double[]{px, py});
        for (int i = 0; i < 200; i++) {
            double best = 2;
            boolean ent = false;
            // ブロック: 線分が通るマスを調べる
            int steps = (int) Math.ceil(Math.max(Math.abs(vx), Math.abs(vy)) * 8) + 1;
            for (int k = 1; k <= steps && best > 1; k++) {
                double a = k / (double) steps;
                int c = (int) Math.floor(px + vx * a), r = (int) Math.floor(py + vy * a);
                if (t.solid(c, r)) {
                    best = Math.min(best, enter(px, py, vx, vy, c, r, c + 1, r + 1));
                }
            }
            // エンティティ: 当たり判定を 0.3 広げた箱(ProjectileUtil.getEntityCollision)
            if (target != null) {
                double e = enter3(px, py, pz, vx, vy, vz, target.x0 - 0.3, target.y0 - 0.3, target.z0 - 0.3,
                        target.x1 + 0.3, target.y1 + 0.3, target.z1 + 0.3);
                if (e <= 1 && e < best) {
                    best = e;
                    ent = true;
                }
            }
            if (best <= 1) {
                f.hit = new double[]{px + vx * best, py + vy * best};
                f.before = new double[]{px, py};
                f.entity = ent;
                f.points.add(f.hit);
                return f;
            }
            px += vx;
            py += vy;
            pz += vz;
            f.points.add(new double[]{px, py});
            vx *= 0.99;
            vy *= 0.99;
            vz *= 0.99;
            vy -= kind.gravity * scale;
            if (px > 200 || py < -4) {
                return f;
            }
        }
        return f;
    }

    /** 線分 (px,py)+(vx,vy)*a が箱に入る a(0〜1、入らなければ 2) */
    static double enter(double px, double py, double vx, double vy, double x0, double y0, double x1, double y1) {
        double lo = 0, hi = 1;
        double[][] ax = {{px, vx, x0, x1}, {py, vy, y0, y1}};
        for (double[] a : ax) {
            if (Math.abs(a[1]) < 1e-12) {
                if (a[0] < a[2] || a[0] > a[3]) {
                    return 2;
                }
            } else {
                double t0 = (a[2] - a[0]) / a[1], t1 = (a[3] - a[0]) / a[1];
                lo = Math.max(lo, Math.min(t0, t1));
                hi = Math.min(hi, Math.max(t0, t1));
            }
        }
        return lo <= hi ? lo : 2;
    }

    static double enter3(double px, double py, double pz, double vx, double vy, double vz,
                                 double x0, double y0, double z0, double x1, double y1, double z1) {
        double lo = 0, hi = 1;
        double[][] ax = {{px, vx, x0, x1}, {py, vy, y0, y1}, {pz, vz, z0, z1}};
        for (double[] a : ax) {
            if (Math.abs(a[1]) < 1e-12) {
                if (a[0] < a[2] || a[0] > a[3]) {
                    return 2;
                }
            } else {
                double t0 = (a[2] - a[0]) / a[1], t1 = (a[3] - a[0]) / a[1];
                lo = Math.max(lo, Math.min(t0, t1));
                hi = Math.min(hi, Math.max(t0, t1));
            }
        }
        return lo <= hi ? lo : 2;
    }

    /** 飛んでいる途中(ticks)の位置 */
    static double[] at(Flight f, double ticks) {
        int i = (int) Math.floor(ticks);
        if (i >= f.points.size() - 1) {
            return f.points.get(f.points.size() - 1);
        }
        double[] a = f.points.get(i), b = f.points.get(i + 1);
        double k = ticks - i;
        return new double[]{a[0] + (b[0] - a[0]) * k, a[1] + (b[1] - a[1]) * k};
    }

    /** 飛んでいる時間(tick)。最後の tick は当たった所までの割合 */
    static double duration(Flight f) {
        return f.points.size() - 1;
    }

    // ------------------------------------------------------------ 描く

    /** 線(幅 1px) */
    static void line(MatrixStack m, double x0, double y0, double x1, double y1, int argb) {
        line(m, x0, y0, x1, y1, argb, 1);
    }

    /** width: 線の太さ(px) */
    static void line(MatrixStack m, double x0, double y0, double x1, double y1, int argb, float width) {
        float ax = sx(x0), ay = sy(y0), bx = sx(x1), by = sy(y1);
        float dx = bx - ax, dy = by - ay;
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        if (len < 1e-4) {
            return;
        }
        float nx = -dy / len * width / 2, ny = dx / len * width / 2;
        Matrix4f mat = m.peek().getModel();
        PreviewScene.flat();
        RenderSystem.disableTexture();
        BufferBuilder b = Tessellator.getInstance().getBuffer();
        b.begin(7, VertexFormats.POSITION_COLOR);
        int a = (argb >>> 24) & 255, r = (argb >> 16) & 255, g = (argb >> 8) & 255, bl = argb & 255;
        float z = 250;
        b.vertex(mat, ax + nx, ay + ny, z).color(r, g, bl, a).next();
        b.vertex(mat, bx + nx, by + ny, z).color(r, g, bl, a).next();
        b.vertex(mat, bx - nx, by - ny, z).color(r, g, bl, a).next();
        b.vertex(mat, ax - nx, ay - ny, z).color(r, g, bl, a).next();
        b.end();
        BufferRenderer.draw(b);
        RenderSystem.enableTexture();
    }

    /** 軌道線の太さ(px)。枠や十字より少し細く */
    static final float PATH_WIDTH = 0.7F;

    static void path(MatrixStack m, List<double[]> pts, int argb) {
        for (int i = 0; i + 1 < pts.size(); i++) {
            line(m, pts.get(i)[0], pts.get(i)[1], pts.get(i + 1)[0], pts.get(i + 1)[1], argb, PATH_WIDTH);
        }
    }

    /** 投げてから ticks までに通った所(実際の軌道線) */
    static List<double[]> trail(Flight f, double ticks) {
        List<double[]> out = new ArrayList<>();
        int whole = (int) Math.floor(ticks);
        for (int i = 0; i <= whole && i < f.points.size(); i++) {
            out.add(f.points.get(i));
        }
        out.add(at(f, ticks));
        return out;
    }

    /** 枠(ブロック単位の箱の、横から見た四角) */
    static void rect(MatrixStack m, double x0, double y0, double x1, double y1, int argb) {
        line(m, x0, y0, x1, y0, argb);
        line(m, x1, y0, x1, y1, argb);
        line(m, x1, y1, x0, y1, argb);
        line(m, x0, y1, x0, y0, argb);
    }

    /** 人(右向き)を 1 ブロック 8px の大きさで。x・feet はブロック単位 */
    static void person(MatrixStack m, double x, double feet, MobModels.Pose p) {
        m.push();
        m.translate(sx(x), sy(feet), 0);
        m.scale(S / 16, S / 16, 1);
        MobModels.biped(m, Who.PLAYER, 0, 0, true, p);
        m.pop();
    }

    /** パールを持って狙う人。throwP は投げる腕の振り(0〜1、範囲外は振らない)、pitch は頭の向き(度) */
    static void pearlThrower(MatrixStack m, double x, double feet, double pitch, double throwP, boolean hurt) {
        double arm = throwP > 0 && throwP < 1 ? -Math.PI / 10 - Math.sin(Math.sqrt(throwP) * Math.PI) * 1.6 : -Math.PI / 10;
        MobModels.Pose p = MobModels.pose().still().holdRight(PEARL).right(arm).left(0)
                .head(Math.toRadians(pitch)).hurt(hurt);
        person(m, x, feet, p);
    }

    /** 弓を引き切って構える人(BipedEntityModel の BOW_AND_ARROW: 両腕を前へ、頭の向きに合わせる) */
    static void archer(MatrixStack m, double x, double feet, double pitch) {
        double head = Math.toRadians(pitch);
        MobModels.Pose p = MobModels.pose().still().holdRight(BOW)
                .right(-Math.PI / 2 + head).left(-Math.PI / 2 + head).leftYaw(0.5).head(head);
        p.rightArmYaw = -0.1F;
        person(m, x, feet, p);
    }

    /** 飛んでいるパール */
    static void pearl(MatrixStack m, double[] pos) {
        float size = S * 0.6F;
        sprite(m, PEARL_ITEM, sx(pos[0]) - size / 2, sy(pos[1]) - size / 2, size, 0xFFFFFF);
    }

    /** 目の高さ(足元から) */
    static final double EYE = 1.62;

    // ------------------------------------------------------------ 場面

    static final Identifier NETHERRACK = id("block/netherrack");
    static final Identifier LAVA = id("block/lava_still");
    static final Identifier WATER = id("block/water_still");
    static final Identifier SPRUCE_LEAVES = id("block/spruce_leaves");
    static final Identifier GRAVEL = id("block/gravel");
    static final Identifier NETHER_BRICKS = id("block/nether_bricks");
    /** 飛ぶ大きさ(本物の 2/3)。どの見本も同じ */
    static final double FAR = 2.0 / 3.0;

    /**
     * 狙いのつけ方: 下(from)から上(to)へ見上げていき、ちょうどいい所で止めて投げる(行き過ぎて戻らない)。
     * aimFrom から aimTo の間で動き、終わりはゆっくり止まる
     */
    static double aim(long t, long aimFrom, long aimTo, double from, double to) {
        double k = span(t, aimFrom, aimTo);
        k = 1 - (1 - k) * (1 - k);
        return from + (to - from) * k;
    }

    /** テレポートした先(パールの当たる前の位置)から、下のブロックへ落ちる(重力 0.08、空気抵抗 0.98) */
    static double settle(Terrain t, double[] at, long ms) {
        int c = (int) Math.floor(at[0]);
        int r = (int) Math.floor(at[1]);
        while (r > 0 && !t.solid(c, r - 1)) {
            r--;
        }
        double g = Math.min(at[1], r);
        double y = at[1], vy = 0;
        for (int i = 0; i < ms / 50 && y > g; i++) {
            vy = (vy - 0.08) * 0.98;
            y += vy;
        }
        return Math.max(g, y);
    }

    /**
     * 狙って投げ、着いた所へ移る、までの共通の流れ。line は投げる前に予測の線を出すか、actual は投げた後に実際の線を出すか。
     * 投げてから 1 秒(パールのクールダウン)たつと、移った先から next の向きの予測の線がまた出る(line のとき)
     */
    static void throwScene(MatrixStack m, Terrain ter, long t, double startX, double startFeet,
                                   long aimFrom, long throwAt, double fromPitch, double toPitch,
                                   boolean line, boolean actual, double next, Runnable beforePlayer) {
        throwScene(m, ter, t, startX, startFeet, u -> aim(u, aimFrom, throwAt - 200, fromPitch, toPitch), throwAt,
                line, actual, next, beforePlayer);
    }

    /** pitchAt: 時刻ごとの狙い(度)。投げた後は throwAt の向きのまま */
    static void throwScene(MatrixStack m, Terrain ter, long t, double startX, double startFeet,
                                   java.util.function.LongToDoubleFunction pitchAt, long throwAt,
                                   boolean line, boolean actual, double next, Runnable beforePlayer) {
        double pitch = pitchAt.applyAsDouble(Math.min(t, throwAt));
        Flight f = fly(Kind.PEARL, ter, startX, startFeet + EYE, pitch, null, null, FAR);
        long landAt = throwAt + (long) (duration(f) * 50);
        boolean moved = t >= landAt && f.before != null;
        double px = moved ? f.before[0] : startX, feet = moved ? settle(ter, f.before, t - landAt) : startFeet;
        if (line && t < throwAt) {
            path(m, f.points, LINE);
        } else if (line && moved && t >= throwAt + 1000 && !Double.isNaN(next)) {
            path(m, fly(Kind.PEARL, ter, px, feet + EYE, next, null, null, FAR).points, LINE);
        }
        if (actual && t >= throwAt && t < landAt) {
            // 実際の軌道線は、パールが通った所だけ
            path(m, trail(f, (t - throwAt) / 50.0), LINE);
        }
        if (t >= throwAt && t < landAt) {
            pearl(m, at(f, (t - throwAt) / 50.0));
        }
        if (beforePlayer != null) {
            beforePlayer.run();
        }
        double head = moved ? (Double.isNaN(next) ? 0 : next) : pitch;
        pearlThrower(m, px, feet, head, span(t, throwAt - 150, throwAt + 150), moved && t - landAt < 500);
    }
}
