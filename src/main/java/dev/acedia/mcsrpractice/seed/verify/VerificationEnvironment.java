package dev.acedia.mcsrpractice.seed.verify;

import com.google.gson.*;
import com.mojang.serialization.JsonOps;

import dev.acedia.mcsrpractice.mixin.SeedWeightedProviderAccessor;

import net.minecraft.world.gen.feature.DefaultBiomeFeatures;
import net.minecraft.world.gen.stateprovider.*;

import java.util.*;
import java.util.concurrent.*;

/** 各比較を同じ初期状態から行う。1.16.1のWeightedList.shuffleは共有リストを並べ替える。 */
public final class VerificationEnvironment {
    private static final Map<WeightedBlockStateProvider, JsonElement> INITIAL =
            new IdentityHashMap<>();
    private static final ExecutorService WORKER =
            Executors.newSingleThreadExecutor(
                    r -> {
                        Thread t = new Thread(r, "seed-verification-generation");
                        t.setDaemon(true);
                        return t;
                    });

    public static Executor executor() {
        return WORKER;
    }

    public static synchronized void resetProviders() {
        BlockStateProvider[] providers = {
            DefaultBiomeFeatures.TAIGA_GRASS_CONFIG.stateProvider,
            DefaultBiomeFeatures.LUSH_GRASS_CONFIG.stateProvider,
            DefaultBiomeFeatures.DEFAULT_FLOWER_CONFIG.stateProvider,
            DefaultBiomeFeatures.PUMPKIN_PILE_CONFIG.stateProvider,
            DefaultBiomeFeatures.BLUE_ICE_PILE_CONFIG.stateProvider,
            DefaultBiomeFeatures.CRIMSON_ROOTS_CONFIG.stateProvider,
            DefaultBiomeFeatures.WARPED_ROOTS_CONFIG.stateProvider
        };
        for (BlockStateProvider p : providers)
            if (p instanceof WeightedBlockStateProvider) {
                WeightedBlockStateProvider weighted = (WeightedBlockStateProvider) p;
                JsonElement initial =
                        INITIAL.computeIfAbsent(
                                weighted,
                                k ->
                                        WeightedBlockStateProvider.CODEC
                                                .encodeStart(JsonOps.INSTANCE, k)
                                                .result()
                                                .orElseThrow(IllegalStateException::new));
                WeightedBlockStateProvider fresh =
                        WeightedBlockStateProvider.CODEC
                                .parse(JsonOps.INSTANCE, initial)
                                .result()
                                .orElseThrow(IllegalStateException::new);
                ((SeedWeightedProviderAccessor) weighted)
                        .seedpicker$setStates(
                                ((SeedWeightedProviderAccessor) fresh).seedpicker$getStates());
            }
    }

    private VerificationEnvironment() {}
}
