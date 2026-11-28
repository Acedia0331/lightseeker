package dev.acedia.mcsrpractice.mixin;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
@Mixin(PlayerEntity.class)
public interface PlayerCombatAccessor {
 @Accessor("selectedItem") ItemStack p1$getSelectedItem();
 @Accessor("selectedItem") void p1$setSelectedItem(ItemStack value);
}
