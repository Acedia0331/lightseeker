package dev.acedia.mcsrpractice.mixin;
import net.minecraft.entity.player.ItemCooldownManager;
import net.minecraft.item.Item;
import java.util.Map;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
@Mixin(ItemCooldownManager.class)
public interface CooldownAccessor {
 @Accessor("entries") Map<Item,Object> p1$entries();
 @Accessor("tick") int p1$tick();
 @Accessor("tick") void p1$tick(int value);
}
