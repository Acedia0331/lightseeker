package dev.acedia.mcsrpractice.mixin;
import net.minecraft.client.render.debug.DebugRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
@Mixin(DebugRenderer.class)
public interface PrenavDebugAccessor {
    @Accessor("showChunkBorder") void prenav$setBorders(boolean enabled);
    @Accessor("showChunkBorder") boolean prenav$getBorders();
}
