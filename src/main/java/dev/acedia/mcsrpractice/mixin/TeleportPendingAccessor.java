package dev.acedia.mcsrpractice.mixin;

import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 区間の練習: テレポートの返事を待っている間(位置がまだ前のまま)は、その時点を残さない */
@Mixin(ServerPlayNetworkHandler.class)
public interface TeleportPendingAccessor {
    @Accessor("requestedTeleportPos")
    Vec3d mcsrpractice$getRequestedTeleportPos();
}
