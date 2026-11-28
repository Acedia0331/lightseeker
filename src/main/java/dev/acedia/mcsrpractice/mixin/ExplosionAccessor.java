package dev.acedia.mcsrpractice.mixin;

import net.minecraft.world.World;
import net.minecraft.world.explosion.Explosion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** One cycle の判定用: 爆発の中心・強さ・ワールド */
@Mixin(Explosion.class)
public interface ExplosionAccessor {
    @Accessor("world")
    World mcsrpractice$getWorld();

    @Accessor("x")
    double mcsrpractice$getX();

    @Accessor("y")
    double mcsrpractice$getY();

    @Accessor("z")
    double mcsrpractice$getZ();

    @Accessor("power")
    float mcsrpractice$getPower();
}
