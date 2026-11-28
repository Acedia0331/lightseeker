package dev.acedia.mcsrpractice.mixin;

import com.mojang.datafixers.util.Either;
import net.minecraft.server.world.ChunkHolder;
import net.minecraft.server.world.ServerChunkManager;
import net.minecraft.world.chunk.WorldChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.concurrent.CompletableFuture;
import java.util.function.Function;

/** パールハング判定用: ServerChunkManager.isFutureReady (private) を呼ぶ */
@Mixin(ServerChunkManager.class)
public interface ServerChunkManagerInvoker {
    @Invoker("isFutureReady")
    boolean mcsrpractice$isFutureReady(long pos,
            Function<ChunkHolder, CompletableFuture<Either<WorldChunk, ChunkHolder.Unloaded>>> futureFunction);
}
