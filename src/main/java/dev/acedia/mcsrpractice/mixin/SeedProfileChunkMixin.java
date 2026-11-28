package dev.acedia.mcsrpractice.mixin;

import dev.acedia.mcsrpractice.seed.profile.SeedProfile;
import net.minecraft.server.world.ServerChunkManager;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.ChunkStatus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 1.16.1 ServerChunkManager#getChunkの同期呼出し(生成待ちを含む)の壁時計時間。計測CLI以外は記録しない。 */
@Mixin(ServerChunkManager.class)
public abstract class SeedProfileChunkMixin {
    @Inject(method="getChunk(IILnet/minecraft/world/chunk/ChunkStatus;Z)Lnet/minecraft/world/chunk/Chunk;", at=@At("HEAD"))
    private void seedprofile$start(int x,int z,ChunkStatus status,boolean create,CallbackInfoReturnable<Chunk> ci) {
        SeedProfile.enterChunk();
    }
    @Inject(method="getChunk(IILnet/minecraft/world/chunk/ChunkStatus;Z)Lnet/minecraft/world/chunk/Chunk;", at=@At("RETURN"))
    private void seedprofile$end(int x,int z,ChunkStatus status,boolean create,CallbackInfoReturnable<Chunk> ci) {
        SeedProfile.leaveChunk();
    }
}
