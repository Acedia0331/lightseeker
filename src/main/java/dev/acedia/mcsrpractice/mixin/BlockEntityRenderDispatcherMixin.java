package dev.acedia.mcsrpractice.mixin;

import dev.acedia.mcsrpractice.analysis.SilverfishFinder;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.block.entity.BlockEntityRenderDispatcher;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * ブロックエンティティが描画された瞬間(F3 の円グラフの blockentities に時間が乗るもの)。
 * バニラも Sodium も、見えるサブチャンクのブロックエンティティごとにここを呼ぶ。
 */
@Mixin(BlockEntityRenderDispatcher.class)
public abstract class BlockEntityRenderDispatcherMixin {
    @Inject(method = "render(Lnet/minecraft/block/entity/BlockEntity;FLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;)V",
            at = @At("HEAD"), require = 0)
    private void mcsrpractice$onRender(BlockEntity blockEntity, float tickDelta, MatrixStack matrices,
                                       VertexConsumerProvider vertexConsumers, CallbackInfo ci) {
        if (dev.acedia.mcsrpractice.prenav.PrenavCalibration.isActive()) return;
        if (dev.acedia.mcsrpractice.state.PieGuard.quiet()) {
            return; // 補助表示の停止中は探知用の描画記録も行わない
        }
        SilverfishFinder.onBlockEntityRendered(blockEntity);
    }
}
