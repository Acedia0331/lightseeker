package dev.acedia.mcsrpractice.mixin;
import net.minecraft.client.Keyboard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;
@Mixin(Keyboard.class)
public interface PrenavKeyboardInvoker {
    @Invoker("onKey") void prenav$dispatchKey(long window,int key,int scanCode,int action,int modifiers);
}
