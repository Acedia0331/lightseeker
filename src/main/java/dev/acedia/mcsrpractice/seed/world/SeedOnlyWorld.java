package dev.acedia.mcsrpractice.seed.world;

import net.minecraft.block.*;
import net.minecraft.entity.*;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.fluid.Fluid;
import net.minecraft.resource.DataPackSettings;
import net.minecraft.sound.*;
import net.minecraft.util.math.*;
import net.minecraft.util.math.Direction;
import net.minecraft.util.profiler.DummyProfiler;
import net.minecraft.world.*;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.biome.source.BiomeAccess;
import net.minecraft.world.chunk.*;
import net.minecraft.world.dimension.*;
import net.minecraft.world.level.*;

import java.util.*;

/** 柱の処理にシードだけを渡す。ワールドを読み書きする呼び出しは明示的に拒否する。 */
public final class SeedOnlyWorld extends World implements ServerWorldAccess {
    private static final DimensionType END_TYPE =
            DimensionType.method_28517(0).get(DimensionOptions.END).getDimensionType();
    private final long seed;

    public SeedOnlyWorld(long s) {
        super(
                new LevelProperties(
                        new LevelInfo(
                                "seed probe",
                                GameMode.SURVIVAL,
                                false,
                                Difficulty.NORMAL,
                                false,
                                new GameRules(),
                                DataPackSettings.SAFE_MODE),
                        net.minecraft.world.gen.GeneratorOptions.DEMO_CONFIG,
                        com.mojang.serialization.Lifecycle.stable()),
                World.END,
                DimensionType.THE_END_REGISTRY_KEY,
                END_TYPE,
                () -> DummyProfiler.INSTANCE,
                false,
                false,
                BiomeAccess.hashSeed(s));
        seed = s;
    }

    public long getSeed() {
        return seed;
    }

    private UnsupportedOperationException unsupported() {
        return new UnsupportedOperationException("シード専用ワールド");
    }

    public ChunkManager getChunkManager() {
        throw unsupported();
    }

    public Entity getEntityById(int i) {
        throw unsupported();
    }

    public List<Entity> getEntities(
            Entity e, Box b, java.util.function.Predicate<? super Entity> p) {
        throw unsupported();
    }

    public <T extends Entity> List<T> getEntities(
            Class<? extends T> c, Box b, java.util.function.Predicate<? super T> p) {
        throw unsupported();
    }

    public List<? extends PlayerEntity> getPlayers() {
        throw unsupported();
    }

    public TickScheduler<Block> getBlockTickScheduler() {
        throw unsupported();
    }

    public TickScheduler<Fluid> getFluidTickScheduler() {
        throw unsupported();
    }

    public void playSound(
            PlayerEntity p,
            double x,
            double y,
            double z,
            SoundEvent s,
            SoundCategory c,
            float v,
            float pitch) {
        throw unsupported();
    }

    public void playSoundFromEntity(
            PlayerEntity p, Entity e, SoundEvent s, SoundCategory c, float v, float pitch) {
        throw unsupported();
    }

    public void updateListeners(BlockPos p, BlockState a, BlockState b, int flags) {
        throw unsupported();
    }

    public net.minecraft.item.map.MapState getMapState(String s) {
        throw unsupported();
    }

    public void putMapState(net.minecraft.item.map.MapState m) {
        throw unsupported();
    }

    public int getNextMapId() {
        throw unsupported();
    }

    public net.minecraft.scoreboard.Scoreboard getScoreboard() {
        throw unsupported();
    }

    public net.minecraft.recipe.RecipeManager getRecipeManager() {
        throw unsupported();
    }

    public net.minecraft.tag.RegistryTagManager getTagManager() {
        throw unsupported();
    }

    public String asString() {
        return "seed probe";
    }

    public void setBlockBreakingInfo(int i, BlockPos p, int j) {
        throw unsupported();
    }

    public void syncWorldEvent(PlayerEntity p, int i, BlockPos pos, int data) {
        throw unsupported();
    }

    public float getBrightness(Direction d, boolean shaded) {
        throw unsupported();
    }

    public int getColor(BlockPos p, ColorResolver r) {
        throw unsupported();
    }

    public Biome getGeneratorStoredBiome(int x, int y, int z) {
        throw unsupported();
    }
}
