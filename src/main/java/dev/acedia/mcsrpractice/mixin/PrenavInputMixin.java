package dev.acedia.mcsrpractice.mixin;
import dev.acedia.mcsrpractice.prenav.PrenavCalibration;
import net.minecraft.client.Keyboard;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(Keyboard.class)
public abstract class PrenavInputMixin {
    @Inject(method="onKey",at=@At("HEAD"),cancellable=true)
    private void prenav$key(long window,int key,int scanCode,int action,int modifiers,CallbackInfo ci){
        if(PrenavCalibration.isActive()){if(key==GLFW.GLFW_KEY_ESCAPE && action==GLFW.GLFW_PRESS)PrenavCalibration.INSTANCE.cancel();ci.cancel();}
    }
}
