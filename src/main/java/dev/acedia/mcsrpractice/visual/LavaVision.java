package dev.acedia.mcsrpractice.visual;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.acedia.mcsrpractice.McsrPracticeClient;
import dev.acedia.mcsrpractice.config.PracticeConfig;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.client.texture.AbstractTexture;
import net.minecraft.client.texture.SpriteAtlasTexture;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.fluid.FluidState;
import net.minecraft.tag.FluidTags;
import net.minecraft.util.Identifier;

/**
 * 溶岩の表面の濃さと、溶岩の中の霧(どちらも「バニラを 100% とした割合」で初期値 100% = バニラのまま)。
 *
 * <pre>
 * 1. 表面: バニラの溶岩は不透明の描き方(solid)で、絵も不透明。100% 未満にしたら
 *    RenderLayers.getFluidLayer を半透明(translucent)に差し替え(Sodium もチャンクを組むときにこのメソッドを使う)、
 *    絵(lava_still / lava_flow)の不透明度を 設定% にする(SpriteOpacity。水と共用)。100% なら何も変えない。
 *    描き方が変わる(100% をまたぐ)ときだけチャンクを組み直す(F3+A と同じ)。
 * 2. 溶岩の中の霧: バニラは 0.25〜1 ブロックの直線の霧(火炎耐性があると 0〜3 ブロック)。その距離を 100÷設定% 倍にする。
 *    50% = 2倍先まで見える、10% = 10倍、0% = 霧なし(普段の霧)。100% より上はバニラより手前で見えなくなる。
 * </pre>
 */
public final class LavaVision {
    private static final Identifier[] LAVA = {new Identifier("minecraft", "block/lava_still"), new Identifier("minecraft", "block/lava_flow")};
    /** 今のチャンクが半透明の描き方で組まれているか(起動したときの設定で組まれる) */
    private static boolean builtTranslucent = PracticeConfig.lavaOpacityNow() < 100;

    private LavaVision() {
    }

    /** 溶岩を半透明の描き方にするか */
    public static boolean translucentLayer() {
        return PracticeConfig.lavaOpacityNow() < 100;
    }

    /** アトラスが作り直された直後(SpriteAtlasTexture.upload の最後) */
    public static void onAtlasUploaded(SpriteAtlasTexture atlas) {
        if (PracticeConfig.lavaOpacityNow() != 100) {
            SpriteOpacity.set(atlas, LAVA, PracticeConfig.lavaOpacityNow() / 100.0D);
        }
    }

    /** 設定を変えたとき。絵を塗り直す。描き方が変わるときだけチャンクを組み直す */
    public static void refresh() {
        MinecraftClient mc = MinecraftClient.getInstance();
        try {
            AbstractTexture t = mc.getTextureManager().getTexture(SpriteAtlasTexture.BLOCK_ATLAS_TEX);
            if (t instanceof SpriteAtlasTexture) {
                SpriteOpacity.set((SpriteAtlasTexture) t, LAVA, PracticeConfig.lavaOpacityNow() / 100.0D);
            }
        } catch (RuntimeException e) {
            McsrPracticeClient.LOGGER.warn("[lightseeker] lava texture could not be changed", e);
        }
        boolean want = translucentLayer();
        if (want != builtTranslucent && mc.worldRenderer != null && mc.world != null) {
            mc.worldRenderer.reload();
        }
        builtTranslucent = want;
    }

    // ------------------------------------------------------------ 溶岩の中

    /** BackgroundRenderer.applyFog の最後。溶岩の中なら、バニラの霧の距離を 100÷設定% 倍にする */
    public static void afterFog(Camera camera, float viewDistance) {
        int v = PracticeConfig.lavaFogNow();
        if (v == 100 || !inLava(camera)) {
            return;
        }
        // BackgroundRenderer.applyFog(1.16.1)の溶岩の場合と同じ
        float start = 0.25F;
        float end = 1.0F;
        Entity e = camera.getFocusedEntity();
        if (e instanceof LivingEntity && ((LivingEntity) e).hasStatusEffect(StatusEffects.FIRE_RESISTANCE)) {
            start = 0.0F;
            end = 3.0F;
        }
        if (v == 0) {
            // 霧なし = 普段の地上と同じ霧
            start = viewDistance * 0.75F;
            end = viewDistance;
        } else {
            float k = 100.0F / v;
            start = Math.min(start * k, viewDistance * 0.75F);
            end = Math.min(end * k, viewDistance);
        }
        RenderSystem.fogStart(start);
        RenderSystem.fogEnd(end);
        RenderSystem.fogMode(com.mojang.blaze3d.platform.GlStateManager.FogMode.LINEAR);
    }

    public static boolean inLava(Camera camera) {
        try {
            FluidState f = camera.getSubmergedFluidState();
            return f != null && f.isIn(FluidTags.LAVA);
        } catch (RuntimeException e) {
            return false;
        }
    }
}
