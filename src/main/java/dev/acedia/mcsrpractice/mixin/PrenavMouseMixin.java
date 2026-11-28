package dev.acedia.mcsrpractice.mixin;
import dev.acedia.mcsrpractice.prenav.PrenavCalibration;
import net.minecraft.client.Mouse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(Mouse.class)
public abstract class PrenavMouseMixin {
    @Inject(method="updateMouse",at=@At("HEAD"),cancellable=true)
    private void prenav$mouse(CallbackInfo ci){if(PrenavCalibration.isActive())ci.cancel();}
}
