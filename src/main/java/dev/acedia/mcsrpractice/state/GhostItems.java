package dev.acedia.mcsrpractice.state;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.acedia.mcsrpractice.config.PracticeConfig;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawableHelper;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;

/**
 * ゴーストアイテム。
 *
 * <pre>
 * 自分のインベントリ(PlayerInventory の 41 欄: main 0〜35、armor 36〜39、offHand 40)を、
 * クライアント(見た目)とサーバー(実際)で比べ、食い違った欄を紫の枠で囲む。シングルプレイのみ。
 * - サーバーの欄はサーバースレッドで写す(ServerWorldMixin → onServerTick)。約5tick ごと
 * - 比べるのは ItemStack.areEqual(種類・数・NBT)
 * - 拾った直後・使った直後は1〜2tick 食い違うので、ゴーストブロックと同じく 3 回続けて(約0.5秒)違った欄だけにする
 * 表示: ホットバーとオフハンド(InGameHudMixin.renderHotbar の後)、インベントリを開いた画面の自分の欄(GhostItemSlotMixin)
 * </pre>
 */
public final class GhostItems {
    public static final GhostItems INSTANCE = new GhostItems();
    private static final int SLOTS = 41;
    private static final int ROUNDS = 3;
    /** ゴーストブロックの枠と同じ紫(StateRenderer.GHOST) */
    private static final int COLOR = 0xFFFF3CFF;

    private final boolean[] ghost = new boolean[SLOTS];
    private final int[] rounds = new int[SLOTS];
    private volatile Snapshot request;
    private volatile Snapshot ready;
    private int cooldown;

    private static final class Snapshot {
        final ServerPlayerEntity player;
        final ItemStack[] stacks = new ItemStack[SLOTS];
        final long ms = System.currentTimeMillis();

        Snapshot(ServerPlayerEntity player) {
            this.player = player;
        }
    }

    private GhostItems() {
    }

    public boolean isGhost(int index) {
        return PracticeConfig.ghostItems && index >= 0 && index < SLOTS && ghost[index];
    }

    private void clear() {
        java.util.Arrays.fill(ghost, false);
        java.util.Arrays.fill(rounds, 0);
        request = null;
        ready = null;
    }

    /** StateTracker から毎tick(クライアントスレッド) */
    public void tick(MinecraftClient mc) {
        ClientPlayerEntity p = mc.player;
        ServerPlayerEntity sp = p == null || !PracticeConfig.ghostItems ? null : ServerView.player(mc);
        if (sp == null) {
            clear();
            return;
        }
        Snapshot done = ready;
        if (done != null) {
            ready = null;
            if (done.player == sp) {
                PlayerInventory inv = p.inventory;
                for (int i = 0; i < SLOTS; i++) {
                    boolean differ = !ItemStack.areEqual(inv.getStack(i), done.stacks[i]);
                    rounds[i] = differ ? rounds[i] + 1 : 0;
                    ghost[i] = rounds[i] >= ROUNDS;
                }
            }
        }
        Snapshot pending = request;
        if (pending != null && (pending.player != sp || System.currentTimeMillis() - pending.ms > 2000L)) {
            request = null; // プレイヤーが変わった、またはサーバーが止まっている(ポーズ中など)
        }
        if (--cooldown <= 0 && request == null) {
            cooldown = 5;
            request = new Snapshot(sp);
        }
    }

    /** ServerWorldMixin から毎tick(サーバースレッド) */
    public void onServerTick(ServerWorld world) {
        Snapshot req = request;
        if (req == null || req.player.world != world) {
            return;
        }
        PlayerInventory inv = req.player.inventory;
        for (int i = 0; i < SLOTS; i++) {
            req.stacks[i] = inv.getStack(i).copy();
        }
        ready = req;
        request = null;
    }

    /** 16×16 のアイテムの欄 (x, y) の外側に 1px の紫の枠 */
    public static void outline(MatrixStack m, int x, int y) {
        RenderSystem.disableDepthTest();
        DrawableHelper.fill(m, x - 1, y - 1, x + 17, y, COLOR);
        DrawableHelper.fill(m, x - 1, y + 16, x + 17, y + 17, COLOR);
        DrawableHelper.fill(m, x - 1, y, x, y + 16, COLOR);
        DrawableHelper.fill(m, x + 16, y, x + 17, y + 16, COLOR);
        RenderSystem.enableDepthTest();
    }

    /** InGameHudMixin から: ホットバー(0〜8)とオフハンド(40) */
    public void renderHotbar(MinecraftClient mc, MatrixStack m, int scaledWidth, int scaledHeight) {
        if (!PracticeConfig.ghostItems || mc.player == null) {
            return;
        }
        int cx = scaledWidth / 2;
        int y = scaledHeight - 16 - 3;
        for (int i = 0; i < 9; i++) {
            if (ghost[i]) {
                outline(m, cx - 90 + i * 20 + 2, y);
            }
        }
        if (ghost[40]) {
            // InGameHud.renderHotbar と同じ位置(利き手の反対側)
            boolean left = mc.player.getMainArm().getOpposite() == net.minecraft.util.Arm.LEFT;
            outline(m, left ? cx - 91 - 26 : cx + 91 + 10, y);
        }
    }
}
