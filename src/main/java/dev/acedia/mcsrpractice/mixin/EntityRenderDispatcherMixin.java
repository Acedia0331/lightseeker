package dev.acedia.mcsrpractice.mixin;

import dev.acedia.mcsrpractice.state.HitboxColors;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.render.entity.EntityRenderDispatcher;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Box;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * F3+B の当たり判定の枠(EntityRenderDispatcher.renderHitbox → drawBox(matrices, vertices, entity, r, g, b))の色を差し替える。
 * 投げたアイは同期の色、無敵中のモブは赤。
 */
@Mixin(EntityRenderDispatcher.class)
public abstract class EntityRenderDispatcherMixin {
    @Inject(method = "drawBox(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumer;Lnet/minecraft/entity/Entity;FFF)V",
            at = @At("HEAD"), cancellable = true, require = 0)
    private void mcsrpractice$hitboxColor(MatrixStack matrices, VertexConsumer vertices, Entity entity, float r, float g, float b,
                                          CallbackInfo ci) {
        if (dev.acedia.mcsrpractice.prenav.PrenavCalibration.isActive()) return;
        if (dev.acedia.mcsrpractice.state.PieGuard.quiet()) {
            return; // 補助表示の停止中はバニラの当たり判定色を維持
        }
        int[] c = HitboxColors.colorFor(entity);
        if (c == null) {
            return;
        }
        Box box = entity.getBoundingBox().offset(-entity.getX(), -entity.getY(), -entity.getZ());
        WorldRenderer.drawBox(matrices, vertices, box, c[0] / 255.0F, c[1] / 255.0F, c[2] / 255.0F, 1.0F);
        ci.cancel();
    }
}
