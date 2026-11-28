package dev.acedia.mcsrpractice.mixin;

import net.minecraft.util.Identifier;
import net.minecraft.world.MobSpawnerLogic;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(MobSpawnerLogic.class)
public interface MobSpawnerLogicAccessor {
    @Accessor("spawnDelay")
    int mcsrpractice$getSpawnDelay();

    @Accessor("minSpawnDelay")
    int mcsrpractice$getMinSpawnDelay();

    @Accessor("maxSpawnDelay")
    int mcsrpractice$getMaxSpawnDelay();

    @Accessor("spawnCount")
    int mcsrpractice$getSpawnCount();

    @Accessor("maxNearbyEntities")
    int mcsrpractice$getMaxNearbyEntities();

    @Accessor("requiredPlayerRange")
    int mcsrpractice$getRequiredPlayerRange();

    @Accessor("spawnRange")
    int mcsrpractice$getSpawnRange();

    @Invoker("isPlayerInRange")
    boolean mcsrpractice$isPlayerInRange();

    @Invoker("getEntityId")
    Identifier mcsrpractice$getEntityId();
}
