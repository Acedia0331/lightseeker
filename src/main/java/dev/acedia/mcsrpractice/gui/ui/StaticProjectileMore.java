package dev.acedia.mcsrpractice.gui.ui;

import static dev.acedia.mcsrpractice.gui.ui.PreviewScene.argb;
import static dev.acedia.mcsrpractice.gui.ui.PreviewScene.fill;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.acedia.mcsrpractice.gui.ui.UiModel.Preview;
import dev.acedia.mcsrpractice.projectile.TrajectoryRenderer;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawableHelper;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;

/** 飛距離の説明画像(表示だけ)。数値は見本で、実際の測定値ではない。 */
final class StaticProjectileMore {
    private static final int WHITE=0xFFFFFFFF;
    private static final Identifier WIDGETS=new Identifier("minecraft","textures/gui/widgets.png");
    private static final Identifier PEARL=new Identifier("minecraft","item/ender_pearl");

    /** 10×5 の枠の下端に表示だけ。ホットバーの右に飛距離(前半)/飛距離と命中確率(後半) */
    static Preview distance() {
        return (dh,m,x,y,w)-> {
            boolean chance=PreviewAnims.now()%4000L>=2000L;
            float fit=w/160F;int h;
            m.push();m.translate(x,y,0);m.scale(fit,fit,1);
            try(PreviewScene s=new PreviewScene(160)) {
                h=s.window(m,0,0,10,5,PreviewScene.Sky.OVERWORLD);
                fill(m,0,0,160,80,0xFF283E50);
                // 画面の下と同じく下端に。ホットバーは左が枠の外へ続く
                m.push();m.translate(-30,62,0);m.scale(.75F,.75F,1);
                distanceRow(s,m,chance);
                m.pop();
            } finally {m.pop();}
            return (int)Math.ceil(h*fit)+4;
        };
    }
    private static void distanceRow(PreviewScene s,MatrixStack m,boolean chance) {
        MinecraftClient mc=MinecraftClient.getInstance();
        mc.getTextureManager().bindTexture(WIDGETS);RenderSystem.enableBlend();RenderSystem.color4f(1,1,1,1);
        DrawableHelper.drawTexture(m,0,0,0F,0F,182,22,256,256);
        DrawableHelper.drawTexture(m,159,-1,0F,22F,24,24,256,256);
        s.item(m,PEARL,163,3,16);
        s.item(m,PEARL,188,3,16);
        int end=mc.textRenderer.drawWithShadow(m,"34.6",206,7,WHITE);
        if(chance)mc.textRenderer.drawWithShadow(m," 86%",end,7,argb(TrajectoryRenderer.entityColor(.86)));
    }
}
