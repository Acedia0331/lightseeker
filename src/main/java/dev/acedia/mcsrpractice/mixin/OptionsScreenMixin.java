package dev.acedia.mcsrpractice.mixin;

import dev.acedia.mcsrpractice.gui.ui.PracticeUi;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.options.OptionsScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.LiteralText;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** バニラの「設定」画面の右上に、このmodの設定画面を開くボタンを足す */
@Mixin(OptionsScreen.class)
public abstract class OptionsScreenMixin extends Screen {
    protected OptionsScreenMixin(Text title) {
        super(title);
    }

    @Inject(method = "init()V", at = @At("TAIL"))
    private void mcsrpractice$addSettingsButton(CallbackInfo ci) {
        this.addButton(new ButtonWidget(this.width - 104, 4, 100, 20, new LiteralText("lightseeker"),
                b -> this.client.openScreen(new PracticeUi(this))));
    }
}
