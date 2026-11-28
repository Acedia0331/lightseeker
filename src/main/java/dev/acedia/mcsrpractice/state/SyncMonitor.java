package dev.acedia.mcsrpractice.state;

import dev.acedia.mcsrpractice.config.PracticeConfig;
import dev.acedia.mcsrpractice.mixin.ClientPlayerEntityAccessor;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 同期(デシンク)の表示(③)。
 *
 * <pre>
 * クライアントは毎tick、前回送った位置から 0.03 ブロック(二乗で 9.0E-4)以上動いたとき、
 * または前回の送信から20tick経ったときだけ位置をサーバーへ送る(ClientPlayerEntity.sendMovementPackets)。
 * → 小さく動いた直後は「サーバーが知っている位置」と「画面の位置」が最大 0.03 ずれている。
 *   アイ・パール・ブロック設置などはサーバー側の位置で起きる。
 *
 * 見るもの:
 * - 未送信: 画面の位置 - 最後に送った位置 (クライアントだけでわかる。マルチでも出る)
 * - サーバー: 最後に送った位置 - サーバー側の本当の位置 (シングルのみ)。3tick以上続けば本物のずれ
 *   (ラバーバンド、テレポート待ちなど)。乗り物に乗っている間は乗り物どうしを比べる
 * - 「最後に送った位置」はバニラの lastX ではなく、ここで持つ sentX/Y/Z。
 *   サーバーからの瞬間移動(ボートを降りたとき、/tp など)を受けると、クライアントはその座標をそのまま送り返す
 *   (ClientPlayNetworkHandler.onPlayerPositionLook の PlayerMoveC2SPacket.Both)が、lastX は変えない。
 *   lastX のままだと、移動先が前に送った位置から 0.03 未満のとき、最大 20tick 実際にはないずれを出してしまう
 * - ゴーストブロック: 周り(水平±5、上下 -3〜+4)のブロックをサーバーと比べる (シングルのみ、5tickごと、3回続けて = 約0.5秒違うもの)
 * </pre>
 */
public final class SyncMonitor {
    public static final SyncMonitor INSTANCE = new SyncMonitor();

    public enum Level {
        OK("§a", "同期"),
        UNSENT("§e", "未送信"),
        DESYNC("§c", "デシンク");

        public final String color;
        public final String label;

        Level(String color, String label) {
            this.color = color;
            this.label = label;
        }
    }

    public Level level = Level.OK;
    /** 画面の位置と最後に送った位置の差(ブロック) */
    public double unsent;
    /** 画面の位置 - 最後に送った位置 (水平の成分) */
    public double unsentX;
    public double unsentZ;
    public int ticksSinceSent;
    /** 最後に送った位置(乗り物なら乗り物の位置)とサーバーの位置の差。シングル以外は NaN */
    public double serverDiff = Double.NaN;
    public boolean riding;
    private int serverDiffTicks;
    /** 最後にサーバーへ送った位置(バニラの送信 + 瞬間移動の返事) */
    private double sentX, sentY, sentZ;
    /** 前の tick に読んだ lastX/lastBaseY/lastZ と送信からの tick。変わったらバニラが位置を送った */
    private double prevLastX = Double.NaN, prevLastY, prevLastZ;
    private int prevTicksSince;
    public List<BlockPos> ghosts = Collections.emptyList();
    private int ghostCooldown;

    private SyncMonitor() {
    }

    public void tick(MinecraftClient mc) {
        ClientPlayerEntity p = mc.player;
        if (p == null || mc.world == null) {
            ghosts = Collections.emptyList();
            mismatchRounds = Collections.emptyMap();
            level = Level.OK;
            return;
        }
        // 同期表示が OFF でも、ボートのアイコンの判定に使うので位置の比較だけはする
        riding = p.hasVehicle();
        ClientPlayerEntityAccessor acc = (ClientPlayerEntityAccessor) p;
        double lx = acc.mcsrpractice$getLastX(), ly = acc.mcsrpractice$getLastBaseY(), lz = acc.mcsrpractice$getLastZ();
        int since = acc.mcsrpractice$getTicksSinceLastPositionPacketSent();
        if (Double.isNaN(prevLastX) || lx != prevLastX || ly != prevLastY || lz != prevLastZ || since < prevTicksSince) {
            sentX = lx;
            sentY = ly;
            sentZ = lz;
        }
        prevLastX = lx;
        prevLastY = ly;
        prevLastZ = lz;
        prevTicksSince = since;
        if (riding) {
            // 乗っている間は位置の代わりに乗り物の移動を送るので、未送信の概念がない
            unsent = 0.0D;
            unsentX = 0.0D;
            unsentZ = 0.0D;
        } else {
            double dx = p.getX() - sentX;
            double dy = p.getY() - sentY;
            double dz = p.getZ() - sentZ;
            unsent = Math.sqrt(dx * dx + dy * dy + dz * dz);
            unsentX = dx;
            unsentZ = dz;
        }
        ticksSinceSent = since;

        serverDiff = Double.NaN;
        ServerPlayerEntity sp = ServerView.player(mc);
        if (sp != null) {
            if (riding) {
                Entity cv = p.getVehicle();
                Entity sv = ServerView.entity(mc, cv);
                if (cv != null && sv != null) {
                    serverDiff = dist(cv.getX(), cv.getY(), cv.getZ(), sv.getX(), sv.getY(), sv.getZ());
                }
            } else {
                serverDiff = dist(sentX, sentY, sentZ, sp.getX(), sp.getY(), sp.getZ());
            }
        }
        // 送ったパケットがサーバーで処理されるまで1〜2tickかかるので、3tick続いたときだけ本物とみなす
        if (!Double.isNaN(serverDiff) && serverDiff > 1.0E-3D) {
            serverDiffTicks++;
        } else {
            serverDiffTicks = 0;
        }

        // 幽霊ブロックは同期表示とは別の設定(「その他」)。同期表示が OFF でも動く
        if (PracticeConfig.ghostBlocks) {
            updateGhosts(mc, p);
        } else {
            ghosts = Collections.emptyList();
            mismatchRounds = Collections.emptyMap();
        }

        if (serverDiffTicks >= 3) { // ゴーストブロックでは赤にしない(ゴーストブロックのカードで見る)
            level = Level.DESYNC;
        } else if (unsent > 1.0E-4D) {
            level = Level.UNSENT;
        } else {
            level = Level.OK;
        }
    }

    /** ClientPlayNetworkHandlerMixin から: サーバーからの瞬間移動を受けて、その座標を送り返した */
    public void onTeleportAck(double x, double y, double z) {
        sentX = x;
        sentY = y;
        sentZ = z;
    }

    public boolean persistentServerDiff() {
        return serverDiffTicks >= 3;
    }

    private static double dist(double x1, double y1, double z1, double x2, double y2, double z2) {
        double dx = x1 - x2;
        double dy = y1 - y2;
        double dz = z1 - z2;
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    // ---- 幽霊ブロック: サーバーのブロックはサーバースレッドで読む(クライアントスレッドから読むと待たされる)

    /** 横は足元から ±R(5 → 8。17×8×17) */
    private static final int R = 8;
    private static final int Y0 = -3;
    private static final int Y1 = 4;
    private static final int SIZE = (2 * R + 1) * (Y1 - Y0 + 1) * (2 * R + 1);

    private static final class Snapshot {
        final ServerWorld world;
        final int cx;
        final int cy;
        final int cz;
        final BlockState[] states = new BlockState[SIZE];
        final long ms = System.currentTimeMillis();

        Snapshot(ServerWorld world, int cx, int cy, int cz) {
            this.world = world;
            this.cx = cx;
            this.cy = cy;
            this.cz = cz;
        }
    }

    /** クライアントが頼んだ範囲 (サーバースレッドが埋める) */
    private volatile Snapshot request;
    private volatile Snapshot ready;
    /** 食い違いが続いている回数(位置ごと。続かなかった位置は消す) */
    private java.util.Map<BlockPos, Integer> mismatchRounds = Collections.emptyMap();
    /**
     * 何回続けて食い違ったらゴーストブロックとするか(比べるのは約5tick ごと)。
     * 2 → 4(約1秒)にしたが、食い違い続けたもの。
     * (2回だと約0.25秒で、置いた直後のずれでも一瞬紫の枠が出ていた)
     */
    private static final int GHOST_ROUNDS = 3;

    private void updateGhosts(MinecraftClient mc, ClientPlayerEntity p) {
        Snapshot done = ready;
        if (done != null && done.world != ServerView.world(mc)) {
            // 埋め終わる前にワールドが変わった。前のワールドのブロックと今のワールドを比べない
            ready = null;
            done = null;
            mismatchRounds = Collections.emptyMap();
            ghosts = Collections.emptyList();
        }
        if (done != null) {
            ready = null;
            java.util.Set<BlockPos> mismatch = new java.util.HashSet<>();
            BlockPos.Mutable m = new BlockPos.Mutable();
            int i = 0;
            for (int x = -R; x <= R; x++) {
                for (int y = Y0; y <= Y1; y++) {
                    for (int z = -R; z <= R; z++, i++) {
                        BlockState s = done.states[i];
                        if (s == null) {
                            continue;
                        }
                        m.set(done.cx + x, done.cy + y, done.cz + z);
                        BlockState c = mc.world.getBlockState(m);
                        if (c != s && !sameUnsynced(c, s)) {
                            mismatch.add(m.toImmutable());
                        }
                    }
                }
            }
            // 設置・破壊の直後はしばらく食い違うので、GHOST_ROUNDS 回続けて違ったものだけゴーストブロックとする
            java.util.Map<BlockPos, Integer> rounds = new java.util.HashMap<>();
            List<BlockPos> confirmed = new ArrayList<>();
            for (BlockPos b : mismatch) {
                int n = mismatchRounds.getOrDefault(b, 0) + 1;
                rounds.put(b, n);
                if (n >= GHOST_ROUNDS) {
                    confirmed.add(b);
                }
            }
            mismatchRounds = rounds;
            ghosts = confirmed;
        }
        Snapshot pending = request;
        if (pending != null && (pending.world != ServerView.world(mc) || System.currentTimeMillis() - pending.ms > 2000L)) {
            // ワールドが変わった、またはサーバーが止まっている(ポーズ中など)
            request = null;
        }
        if (--ghostCooldown <= 0 && request == null) {
            ServerWorld sw = ServerView.world(mc);
            if (sw == null) {
                ghosts = Collections.emptyList();
            mismatchRounds = Collections.emptyMap();
                return;
            }
            ghostCooldown = 5;
            request = new Snapshot(sw, MathHelper.floor(p.getX()), MathHelper.floor(p.getY()), MathHelper.floor(p.getZ()));
        }
    }

    /**
     * サーバーがクライアントに送らずに変える値だけが違うものは、幽霊ブロックにしない。
     * 火: 燃え広がりの処理で AGE を「クライアントに送らない」フラグ(4)で書き換えるので、
     * 燃え続ける火(エンドクリスタルの下の岩盤の火、ネザーラックの火など)は AGE がずっと食い違う。種類が同じなら同じとみなす
     */
    private static boolean sameUnsynced(BlockState client, BlockState server) {
        return client.getBlock() == server.getBlock() && server.getBlock() instanceof net.minecraft.block.AbstractFireBlock;
    }

    /** ServerWorldMixin から毎tick(サーバースレッド) */
    public void onServerTick(ServerWorld world) {
        Snapshot req = request;
        if (req == null || req.world != world) {
            return;
        }
        BlockPos.Mutable m = new BlockPos.Mutable();
        int i = 0;
        for (int x = -R; x <= R; x++) {
            for (int y = Y0; y <= Y1; y++) {
                for (int z = -R; z <= R; z++, i++) {
                    int bx = req.cx + x;
                    int bz = req.cz + z;
                    if (world.isChunkLoaded(bx >> 4, bz >> 4)) {
                        m.set(bx, req.cy + y, bz);
                        req.states[i] = world.getBlockState(m);
                    }
                }
            }
        }
        ready = req;
        request = null;
    }
}
