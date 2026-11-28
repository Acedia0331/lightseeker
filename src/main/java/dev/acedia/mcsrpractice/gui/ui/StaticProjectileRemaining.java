package dev.acedia.mcsrpractice.gui.ui;

import dev.acedia.mcsrpractice.Lang;
import static dev.acedia.mcsrpractice.gui.ui.PreviewScene.outline;
import static dev.acedia.mcsrpractice.gui.ui.PreviewScene.fill;
import dev.acedia.mcsrpractice.gui.ui.UiModel.Preview;
import dev.acedia.mcsrpractice.projectile.*;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawableHelper;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import java.util.*;

/** Remaining Projectile Projection examples, all fixed 2D images. */
final class StaticProjectileRemaining {
    private static final int LABEL=0xFFADB9C4, WHITE=0xFFFFFFFF;
    private static final Identifier PEARL=new Identifier("minecraft","item/ender_pearl");
    static Preview hang() {
        return (dh,m,x,y,w)-> {
            MinecraftClient mc=MinecraftClient.getInstance();
            mc.textRenderer.draw(m,Lang.t("範囲内"),x,y,LABEL);
            String outside=Lang.t("範囲外");mc.textRenderer.draw(m,outside,x+w-mc.textRenderer.getWidth(outside),y,LABEL);
            float fit=w/160F;int h;
            m.push();m.translate(x,y+12,0);m.scale(fit,fit,1);
            try(PreviewScene s=new PreviewScene(160)) {
                h=s.window(m,0,0,10,5,PreviewScene.Sky.OVERWORLD);
                fill(m,0,0,160,80,0xFF283E50);StaticProjectilePreviews.ground(s,m,64);
                // Keep the same terrain visible, but dull the part outside the ticking range.
                fill(m,96,0,160,80,0xAA4D5662);
                for(int yy=0;yy<80;yy+=6)fill(m,96,yy,97,yy+3,0x99FFFFFF);
                StaticProjectilePreviews.curve(m,16,48,105,27,45,TrajectoryRenderer.predictionArgb(),0);
                s.item(m,PEARL,101,23,8);
                outline(m,99,21,111,33,TrajectoryRenderer.hangArgb());
            } finally {m.pop();}
            h=(int)Math.ceil(h*fit);
            mc.textRenderer.draw(m,Lang.t("§dハング中 ×1"),x,y+12+h+3,WHITE);
            mc.textRenderer.draw(m,Lang.t("§7解除: 描画距離 3 以上"),x,y+12+h+14,WHITE);
            return h+39;
        };
    }

}
