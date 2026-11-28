package dev.acedia.mcsrpractice.mixin;

import net.minecraft.client.network.ClientPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 最後にサーバーへ送った位置と、そこから何tick経ったか(20tickで強制送信) */
@Mixin(ClientPlayerEntity.class)
public interface ClientPlayerEntityAccessor {
    @Accessor("lastX")
    double mcsrpractice$getLastX();

    @Accessor("lastBaseY")
    double mcsrpractice$getLastBaseY();

    @Accessor("lastZ")
    double mcsrpractice$getLastZ();

    @Accessor("ticksSinceLastPositionPacketSent")
    int mcsrpractice$getTicksSinceLastPositionPacketSent();
}
