package dev.acedia.mcsrpractice.mixin;

import dev.acedia.mcsrpractice.analysis.OneCycleJudge;
import net.minecraft.world.explosion.Explosion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 爆発がエンティティにダメージを与える処理の前後(One cycle の判定)。
 * ベッド・リスポーンアンカーの爆発は World.createExplosion(ServerWorld が上書き)→ この処理を通る。
 */
@Mixin(Explosion.class)
public abstract class ExplosionMixin {
    @Inject(method = "collectBlocksAndDamageEntities()V", at = @At("HEAD"), require = 0)
    private void mcsrpractice$before(CallbackInfo ci) {
        OneCycleJudge.INSTANCE.beforeExplosion((Explosion) (Object) this);
        dev.acedia.mcsrpractice.analysis.DamageWave.INSTANCE.onExplosion((Explosion) (Object) this);
    }

    @Inject(method = "collectBlocksAndDamageEntities()V", at = @At("RETURN"), require = 0)
    private void mcsrpractice$after(CallbackInfo ci) {
        OneCycleJudge.INSTANCE.afterExplosion((Explosion) (Object) this);
    }
}
