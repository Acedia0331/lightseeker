package dev.acedia.mcsrpractice.gui.ui;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.util.math.MatrixStack;
import org.lwjgl.opengl.GL11;

/**
 * mob の模型を、画面に出さない枠で描いて絵にする。
 * prenav の円グラフの対象のシルバーフィッシュ(FinderPanel)は、
 * Minecraft のテクスチャで描いた絵を配らないよう、遊んでいる人のゲームのテクスチャで描く。
 */
public final class MobImages {
    private MobImages() {
    }

    /** シルバーフィッシュ(設定画面の mob のボタンと同じ見え方)。背景は透明 */
    public static NativeImage silverfish(int size) {
        return render(MobModels.mobPainter("silverfish"), size);
    }

    private static NativeImage render(UiModel.IconPainter painter, int size) {
        MinecraftClient mc = MinecraftClient.getInstance();
        boolean scissor = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
        Framebuffer fb = new Framebuffer(size, size, true, MinecraftClient.IS_SYSTEM_MAC);
        RenderSystem.matrixMode(GL11.GL_PROJECTION);
        RenderSystem.pushMatrix();
        RenderSystem.loadIdentity();
        RenderSystem.ortho(0, size, size, 0, 1000, 3000);
        RenderSystem.matrixMode(GL11.GL_MODELVIEW);
        RenderSystem.pushMatrix();
        RenderSystem.loadIdentity();
        RenderSystem.translatef(0, 0, -2000);
        try {
            fb.setClearColor(0F, 0F, 0F, 0F);
            fb.clear(MinecraftClient.IS_SYSTEM_MAC);
            fb.beginWrite(true);
            RenderSystem.enableDepthTest();
            painter.paint(new MatrixStack(), 0, 0, size);
            NativeImage img = new NativeImage(size, size, false);
            RenderSystem.bindTexture(fb.colorAttachment);
            img.loadFromTextureImage(0, false);
            img.mirrorVertically();
            return img;
        } finally {
            RenderSystem.matrixMode(GL11.GL_PROJECTION);
            RenderSystem.popMatrix();
            RenderSystem.matrixMode(GL11.GL_MODELVIEW);
            RenderSystem.popMatrix();
            fb.endWrite();
            fb.delete();
            mc.getFramebuffer().beginWrite(true);
            if (scissor) {
                GL11.glEnable(GL11.GL_SCISSOR_TEST);
            }
        }
    }
}
