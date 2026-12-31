package dev.acedia.mcsrpractice.projectile;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.acedia.mcsrpractice.config.PracticeConfig;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.opengl.GL11;

import java.util.List;

/**
 * WorldRenderer.render の最後に呼ばれ、軌道と着弾点をワールド内に描く。
 * 1.16.1 の固定機能パイプライン(RenderSystem の行列スタック)を使う。
 * 壁越しに薄く(深度テストなし)、見えている部分は濃く(深度テストあり)の2回描く。
 */
public final class TrajectoryRenderer {
    // 色 (r, g, b)
    private static final int[] PATH = {255, 255, 255};
    private static final int[] PATH_WATER = PATH;
    private static final int[] CONFIRMED = {255, 255, 255};
    public static int predictionArgb() { return argb(PATH); }
    public static int spreadArgb() { return argb(SPREAD); }
    public static int hangArgb() { return argb(HANG); }
    private static int argb(int[] rgb) { return 0xFF000000 | rgb[0] << 16 | rgb[1] << 8 | rgb[2]; }

    public static int[] entityColor(double chance) { return ProjectileColors.entity(chance); }
    private static final int[] SPREAD = {255, 40, 40};
    private static final int[] ACTUAL = {90, 255, 110};
    private static final int[] ACTUAL_PATH = {255, 160, 40};
    private static final int[] IDEAL = {160, 160, 160};
    /** パールハング: 止まる位置と、止まった後の(解除されたら飛ぶ)軌道 */
    private static final int[] HANG = {200, 90, 255};
    private TrajectoryRenderer() {
    }

    public static void render() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null || mc.player == null) {
            return;
        }
        TrajectoryPredictor pred = TrajectoryPredictor.INSTANCE;
        boolean trajectory = PracticeConfig.trajectory;
        boolean showConfirmed = trajectory && PracticeConfig.showConfirmed && !pred.confirmed.isEmpty();
        boolean showLive = trajectory && pred.active && PracticeConfig.isEnabled(pred.kind);
        boolean showHang = PracticeConfig.enableHang
                && ((pred.active && pred.kind == ProjectileKind.ENDER_PEARL) || !pred.confirmed.isEmpty());
        if (!showLive && !showConfirmed && !showHang) {
            return;
        }

        Camera camera = mc.gameRenderer.getCamera();
        Vec3d cam = camera.getPos();

        RenderSystem.matrixMode(GL11.GL_MODELVIEW);
        RenderSystem.pushMatrix();
        RenderSystem.loadIdentity();
        RenderSystem.rotatef(camera.getPitch(), 1.0F, 0.0F, 0.0F);
        RenderSystem.rotatef(camera.getYaw() + 180.0F, 0.0F, 1.0F, 0.0F);

        RenderSystem.disableTexture();
        RenderSystem.disableLighting();
        RenderSystem.disableFog();
        RenderSystem.disableAlphaTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(false);
        RenderSystem.lineWidth(2.0F);

        // 1回目: 壁の向こうも薄く見せる
        if (trajectory && PracticeConfig.seeThroughWalls) {
            RenderSystem.disableDepthTest();
            drawAll(cam, pred, showLive, showConfirmed, 70);
        }
        // 2回目: 見えている部分をはっきり
        RenderSystem.enableDepthTest();
        drawAll(cam, pred, showLive, showConfirmed, 255);

        RenderSystem.lineWidth(1.0F);
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
        RenderSystem.enableAlphaTest();
        RenderSystem.enableTexture();
        RenderSystem.popMatrix();
    }

    private static void drawAll(Vec3d cam, TrajectoryPredictor pred,
                                boolean showLive, boolean showConfirmed, int alpha) {
        if (showLive) {
            for (int i = 0; i < pred.paths.size(); i++) {
                double chance = i == 0 ? pred.entityHitChance : Double.NaN;
                drawPrediction(cam, pred.paths.get(i), PATH, true, chance, alpha, pred.teleportOverlap, PracticeConfig.trajLine);
            }
            // 乱数込みの着弾範囲(当たる面ごとの円。面がない部分は切れる)。線は乱数なしの中心
            for (SpreadRegions.Region region : pred.regions) {
                for (List<Vec3d> arc : region.arcs) {
                    drawStrip(cam, arc, SPREAD, alpha);
                }
            }
        }
        if (showConfirmed) {
            for (ProjectileTracker.Flight f : pred.confirmed) {
                if (!PracticeConfig.isEnabled(f.kind)) continue;
                // 実際の軌道線は、投射物が通った所だけ(投げた時の予測・この先の予測は描かない)。
                // 予測も重ねると、ジャンプしながら投げたときなどに線が二重に見えていた
                java.util.List<net.minecraft.util.math.Vec3d> trail = f.observed;
                if (f.currentPos != null && !trail.isEmpty()) {
                    trail = new java.util.ArrayList<>(trail);
                    trail.add(f.currentPos);
                }
                drawPath(cam, trail, null, CONFIRMED, alpha);
                // 着弾点の十字・テレポート先・当たる対象は、それぞれの設定で出す(線は描かない)
                drawPrediction(cam, f.path, CONFIRMED, false, Double.NaN, alpha, pred.teleportOverlapFor(f), false);
            }
        }
        // Hang markers belong to their own card, even if trajectory/confirmed lines are disabled.
        if (PracticeConfig.enableHang) {
            if (pred.active && pred.kind == ProjectileKind.ENDER_PEARL) drawHang(cam, pred.main(), alpha);
            for (ProjectileTracker.Flight f : pred.confirmed) {
                if (f.kind != ProjectileKind.ENDER_PEARL) continue;
                drawHang(cam, f.path, alpha);
                if (f.hanging && f.currentPos != null) drawHangBox(cam, f.currentPos, alpha);
            }
        }
    }

    private static void drawHang(Vec3d cam, TrajectoryPath path, int alpha) {
        if (path != null && path.kind == ProjectileKind.ENDER_PEARL && path.hangs() && path.hangPos != null)
            drawHangBox(cam, path.hangPos, alpha);
    }

    private static void drawHangBox(Vec3d cam, Vec3d p, int alpha) {
        drawBox(cam, p.x - 0.3D, p.y - 0.15D, p.z - 0.3D, p.x + 0.3D, p.y + 0.45D, p.z + 0.3D, HANG, alpha);
    }

    /** 軌道線・着弾点・当たるエンティティを描く。line は軌道線そのものを描くか */
    private static void drawPrediction(Vec3d cam, TrajectoryPath path, int[] lineColor,
                                       boolean waterColor, double entityChance, int alpha, double teleportOverlap, boolean line) {
        if (line) {
            if (PracticeConfig.enableHang && path.kind == ProjectileKind.ENDER_PEARL
                    && path.hangs() && path.hangIndex >= 0 && path.hangIndex < path.points.size()) {
                // ハングする位置までは普通に、その先(解除されたら飛ぶ分)も白い線で薄く
                drawPath(cam, path.points.subList(0, path.hangIndex + 1), waterColor ? path : null, lineColor, alpha);
                drawPath(cam, path.points.subList(path.hangIndex, path.points.size()), null, lineColor, alpha / 2);
            } else {
                drawPath(cam, path.points, waterColor ? path : null, lineColor, alpha);
            }
        }
        // テレポート直後の体だけを表示。色はブロックとの重複体積の割合。
        if (PracticeConfig.showPearlTeleport && path.kind == ProjectileKind.ENDER_PEARL && path.landed()) {
            drawLanding(cam, path.landingPos(), ProjectileColors.teleport(teleportOverlap), alpha);
        }
        // エンティティに当たるときは全モードで強調する(zero cycle でクリスタルを割らないように)
        // 当たる確率で色を変える: 低い = 黄色 → 高い = 赤(連続的に変わる)
        if (PracticeConfig.highlightEntity && path.hitEntity() && path.hitEntityBox != null) {
            Box b = path.hitEntityBox;
            int[] c = entityColor(entityChance);
            drawBox(cam, b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ, c, alpha);
        }
    }

    /** テレポート後の自分の当たり判定(0.6 x 1.8)。 */
    private static void drawLanding(Vec3d cam, Vec3d p, int[] c, int alpha) {
        if (p != null) drawBox(cam, p.x - 0.3D, p.y, p.z - 0.3D, p.x + 0.3D, p.y + 1.8D, p.z + 0.3D, c, alpha);
    }

    private static void drawStrip(Vec3d cam, List<Vec3d> pts, int[] c, int alpha) {
        if (pts.size() < 2) {
            return;
        }
        Tessellator t = Tessellator.getInstance();
        BufferBuilder b = t.getBuffer();
        b.begin(GL11.GL_LINE_STRIP, VertexFormats.POSITION_COLOR);
        for (Vec3d p : pts) {
            vertex(b, cam, p, c, alpha);
        }
        t.draw();
    }

    private static void drawPath(Vec3d cam, List<Vec3d> pts, TrajectoryPath waterInfo, int[] color, int alpha) {
        if (pts.size() < 2) {
            return;
        }
        Tessellator t = Tessellator.getInstance();
        BufferBuilder b = t.getBuffer();
        b.begin(GL11.GL_LINES, VertexFormats.POSITION_COLOR);
        for (int i = 0; i + 1 < pts.size(); i++) {
            int[] c = waterInfo != null && waterInfo.waterSegments.get(i) ? PATH_WATER : color;
            vertex(b, cam, pts.get(i), c, alpha);
            vertex(b, cam, pts.get(i + 1), c, alpha);
        }
        t.draw();
    }

    /**
     * 描画するフレームの位置に合わせた当たり判定。getBoundingBox は tick ごと(20回/秒)にしか動かないので、
     * そのまま描くとガタガタする。バニラがエンティティを描くのと同じく、前の tick との間を tickDelta で補間する。
     */
    /** 今のフレームの補間の割合(WorldRendererMixin) */
    public static float tickDelta = 1.0F;

    public static net.minecraft.util.math.Box renderBox(net.minecraft.entity.Entity e) {
        net.minecraft.util.math.Box b = e.getBoundingBox();
        float td = tickDelta;
        double dx = (e.lastRenderX + (e.getX() - e.lastRenderX) * td) - e.getX();
        double dy = (e.lastRenderY + (e.getY() - e.lastRenderY) * td) - e.getY();
        double dz = (e.lastRenderZ + (e.getZ() - e.lastRenderZ) * td) - e.getZ();
        return b.offset(dx, dy, dz);
    }

    public static void drawBox(Vec3d cam, double x1, double y1, double z1, double x2, double y2, double z2,
                                int[] c, int alpha) {
        Tessellator t = Tessellator.getInstance();
        BufferBuilder b = t.getBuffer();
        b.begin(GL11.GL_LINES, VertexFormats.POSITION_COLOR);
        // 底面
        line(b, cam, x1, y1, z1, x2, y1, z1, c, alpha);
        line(b, cam, x2, y1, z1, x2, y1, z2, c, alpha);
        line(b, cam, x2, y1, z2, x1, y1, z2, c, alpha);
        line(b, cam, x1, y1, z2, x1, y1, z1, c, alpha);
        // 上面
        line(b, cam, x1, y2, z1, x2, y2, z1, c, alpha);
        line(b, cam, x2, y2, z1, x2, y2, z2, c, alpha);
        line(b, cam, x2, y2, z2, x1, y2, z2, c, alpha);
        line(b, cam, x1, y2, z2, x1, y2, z1, c, alpha);
        // 縦
        line(b, cam, x1, y1, z1, x1, y2, z1, c, alpha);
        line(b, cam, x2, y1, z1, x2, y2, z1, c, alpha);
        line(b, cam, x2, y1, z2, x2, y2, z2, c, alpha);
        line(b, cam, x1, y1, z2, x1, y2, z2, c, alpha);
        t.draw();
    }

    private static void line(BufferBuilder b, Vec3d cam, double x1, double y1, double z1,
                             double x2, double y2, double z2, int[] c, int alpha) {
        b.vertex(x1 - cam.x, y1 - cam.y, z1 - cam.z).color(c[0], c[1], c[2], alpha).next();
        b.vertex(x2 - cam.x, y2 - cam.y, z2 - cam.z).color(c[0], c[1], c[2], alpha).next();
    }

    private static void vertex(BufferBuilder b, Vec3d cam, Vec3d p, int[] c, int alpha) {
        b.vertex(p.x - cam.x, p.y - cam.y, p.z - cam.z).color(c[0], c[1], c[2], alpha).next();
    }
}
