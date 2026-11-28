package dev.acedia.mcsrpractice.visual;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.acedia.mcsrpractice.McsrPracticeClient;
import dev.acedia.mcsrpractice.config.PracticeConfig;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.Camera;
import net.minecraft.client.texture.AbstractTexture;
import net.minecraft.client.texture.SpriteAtlasTexture;
import net.minecraft.entity.Entity;
import net.minecraft.fluid.FluidState;
import net.minecraft.tag.FluidTags;
import net.minecraft.util.Identifier;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.biome.Biomes;

/**
 * 水の表面の濃さと、水の中の霧(どちらも「バニラを 100% とした割合」で初期値 100% = バニラのまま)。
 *
 * <pre>
 * 表面: 水はもともと半透明の描き方で、絵(water_still / water_flow / water_overlay)の不透明度で透け具合が決まる。
 *   バニラの絵は全部の画素が 180/255 ≒ 71%。各画素の不透明度に 設定% をかける(255 で頭打ち。140% ≒ 不透明)。
 *   100% = 絵に手を付けない。リソースパックの絵は、その絵の濃淡を保ったまま同じ割合。
 *   描き方は変えないのでチャンクの組み直しはいらない。
 * 水の中の霧: バニラは濃さ 0.05 の指数の霧(EXP2)で、水に入っている時間が長いほど 0.02 まで薄くなる(沼は +0.005)。
 *   この計算はそのままで、最後に 設定% をかける。100% = バニラ、0% = 霧なし。
 * </pre>
 */
public final class WaterVision {
    private static final Identifier[] WATER = {
            new Identifier("minecraft", "block/water_still"),
            new Identifier("minecraft", "block/water_flow"),
            new Identifier("minecraft", "block/water_overlay")};

    private WaterVision() {
    }

    /** 絵の不透明度にかける倍率(1 = 手を付けない) */
    private static double factor() {
        return PracticeConfig.waterOpacityNow() / 100.0D;
    }

    /** アトラスが作り直された直後(SpriteAtlasTexture.upload の最後) */
    public static void onAtlasUploaded(SpriteAtlasTexture atlas) {
        if (factor() != 1.0D) {
            SpriteOpacity.set(atlas, WATER, factor());
        }
    }

    /** 設定を変えたとき */
    public static void refresh() {
        MinecraftClient mc = MinecraftClient.getInstance();
        try {
            AbstractTexture t = mc.getTextureManager().getTexture(SpriteAtlasTexture.BLOCK_ATLAS_TEX);
            if (t instanceof SpriteAtlasTexture) {
                SpriteOpacity.set((SpriteAtlasTexture) t, WATER, factor());
            }
        } catch (RuntimeException e) {
            McsrPracticeClient.LOGGER.warn("[lightseeker] water texture could not be changed", e);
        }
    }

    /** BackgroundRenderer.applyFog の最後。水の中なら、バニラと同じ計算の霧の濃さに 設定% をかける */
    public static void afterFog(Camera camera) {
        if (PracticeConfig.waterFogNow() == 100) {
            return;
        }
        FluidState f;
        try {
            f = camera.getSubmergedFluidState();
        } catch (RuntimeException e) {
            return;
        }
        if (f == null || !f.isIn(FluidTags.WATER)) {
            return;
        }
        // BackgroundRenderer.applyFog(1.16.1)の水の場合と同じ
        float density = 0.05F;
        Entity entity = camera.getFocusedEntity();
        if (entity instanceof ClientPlayerEntity) {
            ClientPlayerEntity p = (ClientPlayerEntity) entity;
            density -= p.getUnderwaterVisibility() * p.getUnderwaterVisibility() * 0.03F;
            Biome biome = p.world.getBiome(p.getBlockPos());
            if (biome == Biomes.SWAMP || biome == Biomes.SWAMP_HILLS) {
                density += 0.005F;
            }
        }
        RenderSystem.fogDensity(density * PracticeConfig.waterFogNow() / 100.0F);
    }
}
