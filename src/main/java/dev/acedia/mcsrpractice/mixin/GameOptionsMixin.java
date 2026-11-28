package dev.acedia.mcsrpractice.mixin;

import dev.acedia.mcsrpractice.KeyBinds;
import net.minecraft.client.options.GameOptions;
import net.minecraft.client.options.KeyBinding;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Fabric API なしでキー設定を追加する(SpeedRunIGT と同じ方式) */
@Mixin(GameOptions.class)
public abstract class GameOptionsMixin {
    @Mutable
    @Final
    @Shadow
    public KeyBinding[] keysAll;

    @Inject(method = "load()V", at = @At("HEAD"))
    private void mcsrpractice$addKeyBindings(CallbackInfo ci) {
        List<KeyBinding> list = new ArrayList<>(Arrays.asList(this.keysAll));
        for (KeyBinding k : KeyBinds.all()) {
            if (!list.contains(k)) {
                list.add(k);
            }
        }
        this.keysAll = list.toArray(new KeyBinding[0]);
    }
}
