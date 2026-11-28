package dev.acedia.mcsrpractice.mixin;

import net.minecraft.client.gui.hud.InGameHud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** ハートの揺れ(体力4以下)をバニラと同じ乱数で再現するための tick 数と、ロード直後のハートの点滅の打ち消し */
@Mixin(InGameHud.class)
public interface InGameHudAccessor {
    @Accessor("ticks")
    int mcsrpractice$getTicks();

    // クイックロード直後にハートの点滅を打ち消す(QuickSave.settleHearts)
    @Accessor("renderHealthValue")
    void mcsrpractice$setRenderHealthValue(int v);

    @Accessor("lastHealthValue")
    void mcsrpractice$setLastHealthValue(int v);

    @Accessor("heartJumpEndTick")
    void mcsrpractice$setHeartJumpEndTick(long v);

    @Accessor("lastHealthCheckTime")
    void mcsrpractice$setLastHealthCheckTime(long v);
}
