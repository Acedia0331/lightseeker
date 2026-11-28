package dev.acedia.mcsrpractice.mixin;

import net.minecraft.client.gui.hud.ChatHud;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * prenav基準値の自動測定の進み具合をチャットに出す。
 * ChatHud.addMessage(Text, int) は private。同じ id のメッセージは置き換わるので、進み具合が1行で更新される。
 */
@Mixin(ChatHud.class)
public interface PrenavChatInvoker {
    @Invoker("addMessage")
    void prenav$addMessage(Text message, int messageId);
}
