package dev.acedia.mcsrpractice.mixin;

import dev.acedia.mcsrpractice.projectile.ProjectileTracker;
import net.minecraft.entity.Entity;
import dev.acedia.mcsrpractice.state.SyncMonitor;
import net.minecraft.server.world.ServerWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.function.BooleanSupplier;

/** 投射物がワールドに追加された瞬間(=撃った瞬間。初速はもう決まっている)を捕まえる */
@Mixin(ServerWorld.class)
public abstract class ServerWorldMixin {
    @Inject(method = "addEntity", at = @At("HEAD"))
    private void mcsrpractice$onAddEntity(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (dev.acedia.mcsrpractice.prenav.PrenavCalibration.isActive()) return;
        ProjectileTracker.onSpawn(entity);
    }

    /** 飛行中の弾がハングしているか、エンティティが動くチャンクの一覧などを毎tick更新する */
    @Inject(method = "tick", at = @At("TAIL"))
    private void mcsrpractice$afterTick(BooleanSupplier shouldKeepTicking, CallbackInfo ci) {
        if (dev.acedia.mcsrpractice.prenav.PrenavCalibration.isActive()) return;
        ProjectileTracker.onServerTick((ServerWorld) (Object) this);
        ServerWorld self = (ServerWorld) (Object) this;
        SyncMonitor.INSTANCE.onServerTick(self);
        dev.acedia.mcsrpractice.state.GhostItems.INSTANCE.onServerTick(self);
        dev.acedia.mcsrpractice.analysis.OneCycleJudge.INSTANCE.onServerTick(self);
        net.minecraft.server.network.ServerPlayerEntity player = self.getPlayers().isEmpty() ? null : self.getPlayers().get(0);
        if (player != null) {
            dev.acedia.mcsrpractice.analysis.SpawnerMonitor.INSTANCE.onServerTick(self, player);
            dev.acedia.mcsrpractice.analysis.PiglinMonitor.INSTANCE.onServerTick(self, player);
        }
        // 廃要塞脱出の判定はプレイヤーのいるワールドに関係なく毎tick(ディメンション移動も見る)
        if (self.getServer() != null && !self.getServer().getPlayerManager().getPlayerList().isEmpty()
                && self.getRegistryKey() == net.minecraft.world.World.OVERWORLD) {
            dev.acedia.mcsrpractice.record.RunRecorder.INSTANCE.onServerTick(self,
                    self.getServer().getPlayerManager().getPlayerList().get(0));
        }
    }
}
