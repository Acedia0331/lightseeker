package dev.acedia.mcsrpractice.mixin;
import dev.acedia.mcsrpractice.prenav.PrenavCalibration;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(GameRenderer.class)
public class PrenavProjectionMixin {
 @Inject(method="getFov",at=@At("RETURN"))
 private void prenav$fov(Camera camera,float dt,boolean changing,CallbackInfoReturnable<Double> ci){if(changing && PrenavCalibration.isActive())PrenavCalibration.projectionFov=ci.getReturnValue();}
}
