package dev.acedia.mcsrpractice.mixin;

import net.minecraft.server.world.ChunkHolder;
import net.minecraft.server.world.ThreadedAnvilChunkStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** クイックセーブ: 別のディメンションの読み込まれているチャンクを数えるため、ThreadedAnvilChunkStorage.entryIterator を呼ぶ */
@Mixin(ThreadedAnvilChunkStorage.class)
public interface ChunkStorageInvoker {
    @Invoker("entryIterator")
    Iterable<ChunkHolder> mcsrpractice$entryIterator();
}
