package dev.acedia.mcsrpractice.mixin;
import java.util.Map;
import net.minecraft.util.profiler.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
@Mixin(ProfileResultImpl.class)
public interface PrenavProfileAccessor {
    @Accessor("locationInfos") Map<String,? extends ProfileLocationInfo> prenav$getInfos();
}
