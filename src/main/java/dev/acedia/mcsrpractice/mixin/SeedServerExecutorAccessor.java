package dev.acedia.mcsrpractice.mixin;

import net.minecraft.server.MinecraftServer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.concurrent.Executor;

/** 裏のワールドだけ、生成に使うスレッドを差し替える(HeadlessWorld) */
@Mixin(MinecraftServer.class)
public interface SeedServerExecutorAccessor {
    @Mutable
    @Accessor("workerExecutor")
    void seedpicker$setWorkerExecutor(Executor executor);
}
