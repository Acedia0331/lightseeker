package dev.acedia.mcsrpractice.mixin;

import dev.acedia.mcsrpractice.state.BoatEye;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * アイを投げた(右クリックした)瞬間の、画面上の自分の位置を記録する。
 * クリックの処理はそのtickの移動より前に行われ、サーバーは「最後に送られた位置」からアイを出す。
 */
@Mixin(ClientPlayerInteractionManager.class)
public abstract class ClientPlayerInteractionManagerMixin {
    @Inject(method = "interactItem", at = @At("HEAD"))
    private void mcsrpractice$onInteractItem(PlayerEntity player, World world, Hand hand,
                                             CallbackInfoReturnable<ActionResult> cir) {
        BoatEye.onUseItem(player, hand);
    }

    /** ブロックを右クリックした瞬間(One cycle のベッド爆破の ms 判定) */
    @Inject(method = "interactBlock", at = @At("HEAD"), require = 0)
    private void mcsrpractice$onInteractBlock(net.minecraft.client.network.ClientPlayerEntity player,
                                              net.minecraft.client.world.ClientWorld world, Hand hand,
                                              net.minecraft.util.hit.BlockHitResult hit,
                                              CallbackInfoReturnable<ActionResult> cir) {
        long now = System.nanoTime();
        dev.acedia.mcsrpractice.analysis.OneCycleJudge.clickNanos = now;
        dev.acedia.mcsrpractice.analysis.DamageWave.clickNanos = now;
    }

    /** 攻撃が当たった瞬間(チャージ・クリティカル・届いた距離) */
    @Inject(method = "attackEntity", at = @At("HEAD"), require = 0)
    private void mcsrpractice$onAttack(PlayerEntity player, net.minecraft.entity.Entity target, CallbackInfo ci) {
        if (player instanceof net.minecraft.client.network.ClientPlayerEntity) {
            dev.acedia.mcsrpractice.analysis.AttackTracker.INSTANCE.onAttack(
                    (net.minecraft.client.network.ClientPlayerEntity) player, target);
        }
    }
}
