package dev.acedia.mcsrpractice.gui.ui;

import static dev.acedia.mcsrpractice.gui.ui.PreviewScene.fill;
import static dev.acedia.mcsrpractice.gui.ui.PreviewScene.outline;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawableHelper;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;

/** 軌道予測の説明画像で使う部品(地面・軌道の曲線・枠)。 */
final class StaticProjectilePreviews {
    private static final Identifier GRASS=new Identifier("minecraft","block/grass_block_side");
    private static final Identifier OVERLAY=new Identifier("minecraft","block/grass_block_side_overlay");
    private static final Identifier TUFT=new Identifier("minecraft","block/grass");
    private static final Identifier FLOWER=new Identifier("minecraft","block/oxeye_daisy");

    static void ground(PreviewScene s,MatrixStack m,int y) {
        for(int i=0;i<10;i++) {
            s.block(m,GRASS,i*16,y,1);
            RenderSystem.color4f(.4F,.62F,.25F,1);
            // Block sprites reset the tint, so apply the overlay via an atlas sprite explicitly.
            tintSprite(m,OVERLAY,i*16,y,16,.4F,.62F,.25F);
        }
        tintSprite(m,TUFT,63,y-12,12,.4F,.62F,.25F);
        s.item(m,FLOWER,96,y-10,10);
    }

    private static void tintSprite(MatrixStack m,Identifier id,int x,int y,int size,float r,float g,float b) {
        MinecraftClient mc=MinecraftClient.getInstance();
        net.minecraft.client.texture.Sprite sprite=mc.getSpriteAtlas(net.minecraft.client.texture.SpriteAtlasTexture.BLOCK_ATLAS_TEX).apply(id);
        mc.getTextureManager().bindTexture(net.minecraft.client.texture.SpriteAtlasTexture.BLOCK_ATLAS_TEX);
        RenderSystem.enableBlend();RenderSystem.color4f(r,g,b,1);
        DrawableHelper.drawSprite(m,x,y,0,size,size,sprite);
        RenderSystem.color4f(1,1,1,1);
    }

    static void curve(MatrixStack m,int x0,int y0,int x1,int y1,int bend,int color,int cover) {
        int oldY=y0;
        for(int x=x0;x<=x1;x++) {
            double t=(x-x0)/(double)(x1-x0);
            int y=(int)Math.round(y0+(y1-y0)*t-bend*t*(1-t));
            boolean hidden=cover!=0&&x>=78&&x<94;
            if(!hidden||cover==2)fill(m,x,Math.min(y,oldY),x+1,Math.max(y,oldY)+1,
                    hidden?(color&0x00FFFFFF)|0x46000000:color);
            oldY=y;
        }
    }
}
