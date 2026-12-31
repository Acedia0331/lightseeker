package dev.acedia.mcsrpractice.projectile;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.List;
import java.util.function.LongPredicate;

/**
 * パールハングに必要な描画距離。
 *
 * <pre>
 * 1.16.1 のシングルプレイ:
 * - サーバーの描画距離 = max(2, 設定 - 1)(IntegratedServer.tick)。エンティティが動くのは、プレイヤーからその 1 つ内側のチャンクまで
 *   (ChunkTicketManager のプレイヤーのチケット)。設定が 3 以上なら「設定 - 2」、2 なら 1
 * - 描画距離に関係なく動き続ける所:
 *     スポーンチャンク … START のチケット(レベル 22)。スポーン地点から 9 チャンク以内
 *     エンドの中央の島 … ドラゴンのチケット(レベル 24)。0,0 から 7 チャンク以内。生きているプレイヤーが (0, 128, 0) から 192 ブロック以内にいる間
 *     forceload で読み込んだチャンク
 * </pre>
 */
final class PearlHang {
    static final int SPAWN_RADIUS = 9;
    static final int DRAGON_RADIUS = 7;
    /** 描画距離を一番小さくしても、隣のチャンクまでは動く */
    private static final int MIN_RADIUS = 1;
    private static final int MAX_RENDER_DISTANCE = 32;

    private PearlHang() {
    }

    /** 着地する前に止めるには、描画距離をいくつ以下にすればよいか。どうやっても止まらなければ -1 */
    static int renderDistance(List<Vec3d> points, int playerChunkX, int playerChunkZ, LongPredicate always) {
        int far = 0;
        for (int i = 0; i < points.size() - 1; i++) {
            int cx = MathHelper.floor(points.get(i).x) >> 4, cz = MathHelper.floor(points.get(i).z) >> 4;
            int d = Math.max(Math.abs(cx - playerChunkX), Math.abs(cz - playerChunkZ));
            if (d > far && !always.test(ChunkPos.toLong(cx, cz))) {
                far = d;
            }
        }
        return far <= MIN_RADIUS ? -1 : Math.min(MAX_RENDER_DISTANCE, far + 1);
    }

    /** 止まっているパール(プレイヤーから distance チャンク先)をまた動かすのに必要な描画距離。届かなければ -1 */
    static int releaseDistance(int distance) {
        int need = distance <= MIN_RADIUS ? 2 : distance + 2;
        return need > MAX_RENDER_DISTANCE ? -1 : need;
    }

    /** 描画距離に関係なく、いつもエンティティが動くチャンクか(サーバースレッドで作る。判定はどのスレッドでもよい) */
    static LongPredicate alwaysTicking(ServerWorld world) {
        final long[] forced = world.getForcedChunks().toLongArray();
        final boolean overworld = world.getRegistryKey() == World.OVERWORLD;
        final boolean dragon = world.getRegistryKey() == World.END && dragonTicket(world);
        final int sx = world.getSpawnPos().getX() >> 4, sz = world.getSpawnPos().getZ() >> 4;
        return c -> {
            int x = ChunkPos.getPackedX(c), z = ChunkPos.getPackedZ(c);
            if (overworld && within(x, z, sx, sz, SPAWN_RADIUS) || dragon && within(x, z, 0, 0, DRAGON_RADIUS)) {
                return true;
            }
            for (long f : forced) {
                if (f == c) {
                    return true;
                }
            }
            return false;
        };
    }

    static boolean within(int x, int z, int cx, int cz, int radius) {
        return Math.max(Math.abs(x - cx), Math.abs(z - cz)) <= radius;
    }

    private static boolean dragonTicket(ServerWorld world) {
        for (PlayerEntity p : world.getPlayers()) {
            if (p.isAlive() && p.squaredDistanceTo(0.0D, 128.0D, 0.0D) < 192.0D * 192.0D) {
                return true;
            }
        }
        return false;
    }
}
