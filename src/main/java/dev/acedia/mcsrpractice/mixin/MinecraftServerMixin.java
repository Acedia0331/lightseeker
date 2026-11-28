package dev.acedia.mcsrpractice.mixin;

import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * サーバーの tick が始まった時刻。右クリックのパケットは tick の外(次の tick が始まるまで)に処理されるので、
 * tick T の始まりから T+1 の始まりまでに届いたクリックが「tick T の終わりの状態」で爆発する。
 */
@Mixin(MinecraftServer.class)
public abstract class MinecraftServerMixin {
    @Inject(method = "tick(Ljava/util/function/BooleanSupplier;)V", at = @At("HEAD"), require = 0)
    private void mcsrpractice$tickStart(java.util.function.BooleanSupplier b, CallbackInfo ci) {
        dev.acedia.mcsrpractice.analysis.DamageWave.serverTickStartNanos = System.nanoTime();
    }

    /**
     * スローモーション: tick の間隔 50ms(runServer の中の 50L 全部: 次の tick の時刻・待ち・遅れの計算)を 50 / 速さ にする。
     * シングルプレイのサーバーだけ(GameSpeed.serverTickMs)。
     */
    @ModifyConstant(method = "runServer", constant = @Constant(longValue = 50L), require = 0)
    private long mcsrpractice$tickInterval(long vanilla) {
        return dev.acedia.mcsrpractice.speed.GameSpeed.serverTickMs((MinecraftServer) (Object) this, vanilla);
    }
}
