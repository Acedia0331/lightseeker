package dev.acedia.mcsrpractice.record;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.acedia.mcsrpractice.config.PracticeConfig;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

/**
 * ルート: 自分の通った道をワールド内に白い線で描く(比べる相手・ゴーストをやめて自分の線だけにした)。
 * - 毎 tick の足元の位置をためる(記録の ON/OFF とは別。シングルプレイのみ)
 * - テレポート・死亡・クイックロードで位置が飛んだら、そこから引き直す
 * - エンダーパールでの移動は、設定で線をつなぐかを選ぶ。つなぐときは、パールが実際に飛んだ軌道で描く(投げた所の足元から、パールの毎 tick の位置を通って移った所まで)
 * - ディメンションが変わったら線は切れる(行った先のディメンションの線だけ描く)
 * - スペクテイター・クリエイティブの間に動いた所は線にしない(クリエイティブは。見返すために飛び回った所は自分のルートではない)。戻ったら、そこから線を切って続ける
 * カメラから 96 ブロック以内の部分だけ描く。線は透けない(見本に合わせた)。
 */
public final class RouteRenderer {
    public enum When {
        ALWAYS("常時"),
        SPECTATOR("スペクテイターのみ");

        public final String label;

        When(String label) {
            this.label = label;
        }
    }

    private static final int[] LINE = {230, 230, 230};
    private static final double RANGE = 96.0D;
    /** 1 tick でこれ以上動いたら、位置が飛んだとみなす(ブロック) */
    private static final double JUMP = 6.0D;
    /** 位置が飛んだ後、パールの着地を待つ tick */
    private static final int PEARL_WAIT = 4;
    /** ためる点の上限(1時間分) */
    private static final int MAX = 20 * 60 * 60;

    private static final class Point {
        final int dim;
        final double x;
        final double y;
        final double z;
        /** 前の点からここまでがエンダーパールでの移動 */
        boolean pearl;
        /** パールの軌道({投げた人の足元, 毎 tick のパールの位置…, 移った所})。null なら前の点からまっすぐ */
        double[][] arc;
        /** 前の点からここまではつながない(ディメンションが変わった) */
        final boolean cut;

        Point(int dim, double x, double y, double z, boolean cut) {
            this.dim = dim;
            this.x = x;
            this.y = y;
            this.z = z;
            this.cut = cut;
        }
    }

    private static final List<Point> points = new ArrayList<>();
    private static Object server;
    private static boolean dead;
    /** スペクテイター・クリエイティブから戻った最初の点は、前の点とつながない */
    private static boolean afterSpectator;
    /** 飛んだ点(パールの着地を待っている)。-1 = 待っていない */
    private static int jumpAt = -1;
    private static int jumpWait;
    /** パールの着地(サーバースレッドから)。中身はその軌道 */
    private static final AtomicReference<double[][]> pearlLanded = new AtomicReference<>();
    private static double[][] lastArc;
    private static int sincePearl = 100;

    private RouteRenderer() {
    }

    /** RecordPearlMixin から(サーバースレッド)。arc: {投げた人の足元, 毎 tick のパールの位置…, 移った所} */
    public static void pearlLanded(double[][] arc) {
        pearlLanded.set(arc);
    }

    /** 表示の ON/OFF(キー) */
    public static void toggle() {
        PracticeConfig.routeShow = !PracticeConfig.routeShow;
        PracticeConfig.save();
    }

    /** 毎 tick(クライアント) */
    public static void tick(MinecraftClient mc) {
        ClientPlayerEntity p = mc.player;
        Object srv = mc.getServer();
        if (!PracticeConfig.routeShow || srv == null || p == null || mc.world == null) {
            if (srv != server || !PracticeConfig.routeShow) {
                clear();
                server = srv;
            }
            return;
        }
        if (srv != server) {
            clear();
            server = srv;
        }
        if (mc.isPaused()) {
            return;
        }
        double[][] arc = pearlLanded.getAndSet(null);
        if (arc != null) {
            sincePearl = 0;
            lastArc = arc;
            if (jumpAt >= 0) {
                points.get(jumpAt).pearl = true; // 飛んだ後にパールの着地が届いた
                points.get(jumpAt).arc = arc;
                jumpAt = -1;
            }
        } else {
            sincePearl++;
        }
        if (p.isDead()) {
            dead = true;
            return;
        }
        if (dead) {
            dead = false;
            clear(); // 死んだら、生き返った所から引き直す
        }
        if (p.isSpectator() || p.isCreative()) {
            afterSpectator = true;
            jumpAt = -1;
            return;
        }
        int dim = RunRecorder.dimOf(mc.world.getRegistryKey());
        Point last = points.isEmpty() ? null : points.get(points.size() - 1);
        Point now = new Point(dim, p.getX(), p.getY(), p.getZ(), last != null && (last.dim != dim || afterSpectator));
        afterSpectator = false;
        if (last != null && last.dim == dim && !now.cut) {
            double dx = now.x - last.x;
            double dy = now.y - last.y;
            double dz = now.z - last.z;
            if (dx * dx + dy * dy + dz * dz >= JUMP * JUMP) {
                if (sincePearl <= PEARL_WAIT) {
                    now.pearl = true;
                    now.arc = lastArc;
                } else {
                    jumpAt = points.size();
                    jumpWait = 0;
                }
            }
        }
        points.add(now);
        if (jumpAt >= 0 && ++jumpWait > PEARL_WAIT) {
            // パールではなかった(テレポート・クイックロード): 飛んだ所から引き直す
            points.subList(0, jumpAt).clear();
            jumpAt = -1;
        }
        if (points.size() > MAX) {
            int n = points.size() - MAX;
            points.subList(0, n).clear();
            jumpAt = jumpAt < 0 ? -1 : Math.max(-1, jumpAt - n);
        }
    }

    private static void clear() {
        points.clear();
        jumpAt = -1;
        dead = false;
        afterSpectator = false;
    }

    public static void render() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null || mc.player == null || !PracticeConfig.routeShow || points.size() < 2) {
            return;
        }
        if (PracticeConfig.routeWhen == When.SPECTATOR && !mc.player.isSpectator()) {
            return;
        }
        int dim = RunRecorder.dimOf(mc.world.getRegistryKey());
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
        RenderSystem.enableDepthTest();
        RenderSystem.lineWidth(2.0F);

        Tessellator tes = Tessellator.getInstance();
        BufferBuilder b = tes.getBuffer();
        b.begin(GL11.GL_LINES, VertexFormats.POSITION_COLOR);
        // 最後の数 tick は自分と重なるので省く(スペクテイター・クリエイティブの間は線が伸びないので、全部描く)
        int end = mc.player.isSpectator() || mc.player.isCreative() ? points.size() : points.size() - 10;
        for (int i = 1; i < end; i++) {
            Point a = points.get(i - 1);
            Point s = points.get(i);
            if (s.cut || s.dim != dim || a.dim != dim || s.pearl && !PracticeConfig.routePearl || !near(cam, a) && !near(cam, s)) {
                continue;
            }
            if (s.pearl && s.arc != null && s.arc.length >= 2) {
                for (int k = 1; k < s.arc.length; k++) {
                    double[] p = s.arc[k - 1];
                    double[] q = s.arc[k];
                    b.vertex(p[0] - cam.x, p[1] + 0.05D - cam.y, p[2] - cam.z).color(LINE[0], LINE[1], LINE[2], 255).next();
                    b.vertex(q[0] - cam.x, q[1] + 0.05D - cam.y, q[2] - cam.z).color(LINE[0], LINE[1], LINE[2], 255).next();
                }
                continue;
            }
            b.vertex(a.x - cam.x, a.y + 0.05D - cam.y, a.z - cam.z).color(LINE[0], LINE[1], LINE[2], 255).next();
            b.vertex(s.x - cam.x, s.y + 0.05D - cam.y, s.z - cam.z).color(LINE[0], LINE[1], LINE[2], 255).next();
        }
        tes.draw();

        RenderSystem.lineWidth(1.0F);
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
        RenderSystem.enableAlphaTest();
        RenderSystem.enableTexture();
        RenderSystem.popMatrix();
    }

    private static boolean near(Vec3d cam, Point s) {
        double dx = s.x - cam.x;
        double dy = s.y - cam.y;
        double dz = s.z - cam.z;
        return dx * dx + dy * dy + dz * dz < RANGE * RANGE;
    }
}
