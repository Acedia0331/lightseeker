package dev.acedia.mcsrpractice.seed;

import net.minecraft.util.registry.RegistryKey;
import net.minecraft.world.World;
import net.minecraft.world.dimension.DimensionOptions;

/** JSON 名とバニラの次元キーの対応を一か所に置く。 */
public enum SeedDimension {
    OVERWORLD("overworld", World.OVERWORLD, DimensionOptions.OVERWORLD),
    NETHER("nether", World.NETHER, DimensionOptions.NETHER),
    END("end", World.END, DimensionOptions.END);
    public final String id;
    public final RegistryKey<World> worldKey;
    public final RegistryKey<DimensionOptions> optionsKey;

    SeedDimension(String id, RegistryKey<World> w, RegistryKey<DimensionOptions> o) {
        this.id = id;
        worldKey = w;
        optionsKey = o;
    }

    public static SeedDimension of(RegistryKey<World> key) {
        for (SeedDimension d : values()) if (d.worldKey.equals(key)) return d;
        return null;
    }
}
