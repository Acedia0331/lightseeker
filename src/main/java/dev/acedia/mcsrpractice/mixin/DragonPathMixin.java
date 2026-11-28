package dev.acedia.mcsrpractice.mixin;

import dev.acedia.mcsrpractice.seed.DragonPath;
import net.minecraft.entity.boss.dragon.EnderDragonEntity;
import net.minecraft.entity.boss.dragon.phase.AbstractPhase;
import net.minecraft.entity.boss.dragon.phase.HoldingPatternPhase;
import net.minecraft.server.world.ServerWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.Random;

/** ドラゴンの最初の飛び方 diagonal / straight を、SeedPicker の条件どおりにする(DragonPath) */
@Mixin(HoldingPatternPhase.class)
public abstract class DragonPathMixin extends AbstractPhase {
    public DragonPathMixin(EnderDragonEntity dragon) {
        super(dragon);
    }

    @Redirect(method = "method_6841", at = @At(value = "INVOKE", target = "Ljava/util/Random;nextInt(I)I", ordinal = 3), require = 0)
    private int mcsrpractice$dragonPath(Random random, int bound) {
        int vanilla = random.nextInt(bound);
        if (bound != 8 || !(this.dragon.world instanceof ServerWorld)) {
            return vanilla;
        }
        ServerWorld w = (ServerWorld) this.dragon.world;
        String path = DragonPath.pending(w.getServer());
        if (path == null) {
            return vanilla;
        }
        DragonPath.done(w.getServer());
        // 0 = straight(向きを反対にして 6 つ先へ)、それ以外 = diagonal
        return path.equals("straight") ? 0 : 1;
    }
}
