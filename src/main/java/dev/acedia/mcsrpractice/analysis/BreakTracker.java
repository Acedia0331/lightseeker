package dev.acedia.mcsrpractice.analysis;

import dev.acedia.mcsrpractice.mixin.ClientPlayerInteractionManagerAccessor;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;

/**
 * ブロック破壊の残りtick(⑤)。
 *
 * <pre>
 * ClientPlayerInteractionManager.updateBlockBreakingProgress (1.16.1):
 * - 毎tick currentBreakingProgress += state.calcBlockBreakingDelta(player, world, pos)
 * - 1.0 以上になった tick に壊れる。壊した後は blockBreakingCooldown = 5 (次のブロックを叩き始められない)
 * - 1tick 目で 1.0 以上なら即壊し(クールダウンなし)
 * </pre>
 */
public final class BreakTracker {
    public static final BreakTracker INSTANCE = new BreakTracker();

    public boolean breaking;
    public BlockPos pos;
    public float progress;
    public float delta;
    /** 壊れるまでの残り tick(この tick を含む) */
    public int remaining;
    /** 叩き始めてから壊れるまでの合計 tick */
    public int total;
    public int cooldown;

    private BreakTracker() {
    }

    public void tick(MinecraftClient mc) {
        breaking = false;
        cooldown = 0;
        if (mc.player == null || mc.world == null || mc.interactionManager == null) {
            return;
        }
        ClientPlayerInteractionManagerAccessor acc = (ClientPlayerInteractionManagerAccessor) mc.interactionManager;
        cooldown = acc.mcsrpractice$getBlockBreakingCooldown();
        if (!acc.mcsrpractice$isBreakingBlock()) {
            return;
        }
        pos = acc.mcsrpractice$getCurrentBreakingPos();
        if (pos == null) {
            return;
        }
        BlockState state = mc.world.getBlockState(pos);
        delta = state.calcBlockBreakingDelta(mc.player, mc.world, pos);
        if (delta <= 0.0F) {
            return; // 壊せない
        }
        breaking = true;
        progress = acc.mcsrpractice$getCurrentBreakingProgress();
        remaining = Math.max(1, MathHelper.ceil((1.0F - progress) / delta));
        total = MathHelper.ceil(1.0F / delta);
    }
}
