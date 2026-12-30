package dev.acedia.mcsrpractice.mixin;

import dev.acedia.mcsrpractice.seed.world.SharedGeneration;

import net.minecraft.util.collection.WeightedList;
import net.minecraft.world.gen.stateprovider.WeightedBlockStateProvider;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;

import java.util.Random;

/** 重み付きのブロック選びは中身を並べ替えるので、選び終わるまでほかのスレッドを待たせる(SharedGeneration) */
@Mixin(value = WeightedBlockStateProvider.class, priority = 500)
public abstract class SeedSharedWeightedMixin {
    @Redirect(method = "getBlockState", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/util/collection/WeightedList;pickRandom(Ljava/util/Random;)Ljava/lang/Object;"))
    private Object seedpicker$pick(WeightedList<?> states, Random random) {
        if (SharedGeneration.disabled) return states.pickRandom(random);
        synchronized (states) {
            return states.pickRandom(random);
        }
    }
}
