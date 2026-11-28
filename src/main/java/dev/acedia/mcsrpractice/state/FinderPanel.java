package dev.acedia.mcsrpractice.state;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.acedia.mcsrpractice.analysis.SilverfishFinder;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawableHelper;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import java.util.List;

/** Flat, fixed-size symbols. No entity or item renderer is used. Coordinates are framebuffer pixels. */
public final class FinderPanel {
    private static Identifier silverfishSprite;
    private static int fishU,fishV,fishW,fishH,fishTextureW,fishTextureH;
    private static Identifier silverfishTexture(MinecraftClient mc) {
        if(silverfishSprite==null) {
            // 同梱の PNG ではなく、ゲームのテクスチャで模型を描いた絵(MobImages)
            try {
                net.minecraft.client.texture.NativeImage image=dev.acedia.mcsrpractice.gui.ui.MobImages.silverfish(128);
                fishTextureW=image.getWidth();fishTextureH=image.getHeight();int minX=fishTextureW,minY=fishTextureH,maxX=-1,maxY=-1;
                for(int y=0;y<fishTextureH;y++)for(int x=0;x<fishTextureW;x++)if((image.getPixelColor(x,y)>>>24)>0){minX=Math.min(minX,x);minY=Math.min(minY,y);maxX=Math.max(maxX,x);maxY=Math.max(maxY,y);}
                if(maxX<0){image.close();throw new java.io.IOException("empty silverfish sprite");}
                fishU=minX;fishV=minY;fishW=maxX-minX+1;fishH=maxY-minY+1;
                silverfishSprite=mc.getTextureManager().registerDynamicTexture("lightseeker_finder_silverfish",new net.minecraft.client.texture.NativeImageBackedTexture(image));
            }catch(java.io.IOException e){throw new IllegalStateException("Could not draw silverfish sprite",e);}
        }
        return silverfishSprite;
    }
    /** 設定画面を開いたときに、先に絵を作っておく(見本の途中で作ると、その画面の描画の状態が崩れることがあるため) */
    public static void preload(MinecraftClient mc){try{silverfishTexture(mc);}catch(RuntimeException e){System.err.println("[mcsrpractice] silverfish sprite: "+e);}}
    public static final int CELL=52, HEIGHT=68, GAP=4, COLUMNS=4;
    public static int width(int count,boolean chest){return Math.min(COLUMNS,count)*CELL+(chest?CELL+(count>0?GAP:0):0);}
    public static int size(SilverfishFinder.Kind kind) { return kind==SilverfishFinder.Kind.SILVERFISH?32:24; }
    public static int spawnerWidth(List<SilverfishFinder.Summary> list) {
        int widest=0,row=0;for(int i=0;i<list.size();i++){if(i%COLUMNS==0)row=0;row+=size(list.get(i).kind)*2+4;widest=Math.max(widest,row);}return widest;
    }
    public static int rows(int count){return Math.max(1,(count+COLUMNS-1)/COLUMNS);}
    public static int left(int framebufferWidth,int framebufferHeight,int count,boolean chest){return left(framebufferWidth,framebufferHeight,count,width(count,chest));}
    private static int left(int framebufferWidth,int framebufferHeight,int count,int w){return Math.max(4,Math.min(framebufferWidth-w-4,above(framebufferHeight,count)?framebufferWidth-170-w/2:framebufferWidth-340-w-12));}
    private static boolean above(int h,int count){return h-320-104-rows(count)*HEIGHT>=4;}
    public static int top(int framebufferHeight,int count){return above(framebufferHeight,count)?framebufferHeight-320-104-rows(count)*HEIGHT:Math.max(4,framebufferHeight-320-HEIGHT/2);}
    private static final Identifier ZOMBIE=new Identifier("minecraft:textures/entity/zombie/zombie.png"),SKELETON=new Identifier("minecraft:textures/entity/skeleton/skeleton.png"),BLAZE=new Identifier("minecraft:textures/entity/blaze.png"),MAGMA=new Identifier("minecraft:textures/entity/slime/magmacube.png"),SPIDER=new Identifier("minecraft:textures/entity/spider/spider.png"),CAVE=new Identifier("minecraft:textures/entity/spider/cave_spider.png");
    public static java.util.List<SilverfishFinder.Summary> visible(java.util.List<SilverfishFinder.Summary> source) {
        java.util.List<SilverfishFinder.Summary> out=new java.util.ArrayList<>();
        for(SilverfishFinder.Summary s:source)if(s.inView&&s.inViewCount>0)out.add(s);
        return out;
    }
    public static String countLabel(int count) { return count>1?String.valueOf(count):""; }
    public static float iconAlpha(boolean drawn) { return drawn?1:.4F; }
    public static void render(MinecraftClient mc,List<SilverfishFinder.Summary> source,SilverfishFinder.ChestCount chest){
        List<SilverfishFinder.Summary> list=visible(source);boolean showChest=chest!=null&&chest.inView>0;
        if(list.isEmpty()&&!showChest)return;
        MatrixStack m=new MatrixStack();int x=left(mc.getWindow().getFramebufferWidth(),mc.getWindow().getFramebufferHeight(),list.size(),spawnerWidth(list)+(showChest?CELL+(list.isEmpty()?0:GAP):0)),y=top(mc.getWindow().getFramebufferHeight(),list.size());
        RenderSystem.disableDepthTest();RenderSystem.enableBlend();RenderSystem.defaultBlendFunc();
        try{
            int cursor=x;for(int i=0;i<list.size();i++){if(i%COLUMNS==0)cursor=x;SilverfishFinder.Summary s=list.get(i);badge(mc,m,s.kind,cursor,y+(i/COLUMNS)*HEIGHT+(64-size(s.kind)*2)/2,s.drawn,s.inViewCount,false,2);cursor+=size(s.kind)*2+4;}
            if(showChest)badge(mc,m,null,x+spawnerWidth(list)+(list.isEmpty()?0:GAP),y+8,chest.drawn>0,chest.inView,true,2);
        }finally{RenderSystem.color4f(1,1,1,1);RenderSystem.enableTexture();RenderSystem.enableDepthTest();}
    }
    /** 32px silverfish, 24px other icons, with a fixed 4px gap and count at the lower right. */
    public static void badge(MinecraftClient mc,MatrixStack m,SilverfishFinder.Kind kind,int x,int y,boolean drawn,int count,boolean chest) {
        badge(mc,m,kind,x,y,drawn,count,chest,1);
    }
    public static void badge(MinecraftClient mc,MatrixStack m,SilverfishFinder.Kind kind,int x,int y,boolean drawn,int count,boolean chest,float factor) {
        float alpha=iconAlpha(drawn);int pixels=Math.round((chest?24:size(kind))*factor);float scale=pixels/20F;
        m.push();m.translate(x,y,0);m.scale(scale,scale,1);icon(mc,m,kind,0,0,alpha,chest);m.pop();
        String text=countLabel(count);
        if(!text.isEmpty()){float font=factor>1?2:1;m.push();m.translate(x+pixels,y+pixels-8*font,200);m.scale(font,font,1);mc.textRenderer.drawWithShadow(m,text,-mc.textRenderer.getWidth(text),0,((int)(alpha*255)<<24)|0xFFFFFF);m.pop();}
    }
    public static void icon(MinecraftClient mc,MatrixStack m,SilverfishFinder.Kind kind,int x,int y,float alpha,boolean chest){
        if(chest){rect(m,x,y,20,20,0xFF533317,alpha);rect(m,x+2,y+2,16,16,0xFFB17B36,alpha);rect(m,x,y+6,20,2,0xFF68451F,alpha);rect(m,x+9,y+6,3,6,0xFFDDDDCC,alpha);return;}
        if(kind==SilverfishFinder.Kind.SILVERFISH){
            RenderSystem.enableBlend();RenderSystem.defaultBlendFunc();RenderSystem.color4f(1,1,1,alpha);
            mc.getTextureManager().bindTexture(silverfishTexture(mc));int dw=fishW>=fishH?20:Math.max(1,Math.round(20F*fishW/fishH)),dh=fishH>=fishW?20:Math.max(1,Math.round(20F*fishH/fishW));DrawableHelper.drawTexture(m,x+(20-dw)/2,y+(20-dh)/2,dw,dh,fishU,fishV,fishW,fishH,fishTextureW,fishTextureH);RenderSystem.color4f(1,1,1,1);return;
        }
        Identifier texture;int th=64,u=8,v=8;
        if(kind==null)kind=SilverfishFinder.Kind.OTHER;
        switch(kind){case ZOMBIE:texture=ZOMBIE;break;case SKELETON:texture=SKELETON;th=32;break;case BLAZE:texture=BLAZE;th=32;break;case MAGMA_CUBE:texture=MAGMA;th=32;break;case SPIDER:texture=SPIDER;th=32;u=40;v=12;break;case CAVE_SPIDER:texture=CAVE;th=32;u=40;v=12;break;default:rect(m,x+3,y+3,14,14,0xFF687C90,alpha);mc.textRenderer.drawWithShadow(m,"?",x+7,y+6,0xFFFFFF);return;}
        RenderSystem.enableBlend();RenderSystem.defaultBlendFunc();RenderSystem.color4f(1,1,1,alpha);mc.getTextureManager().bindTexture(texture);DrawableHelper.drawTexture(m,x,y,20,20,u,v,8,8,64,th);if(kind==SilverfishFinder.Kind.MAGMA_CUBE){DrawableHelper.drawTexture(m,x,y+5,20,2,32,18,8,1,64,32);DrawableHelper.drawTexture(m,x,y+7,20,3,32,27,8,1,64,32);}RenderSystem.color4f(1,1,1,1);
    }
    private static void rect(MatrixStack m,int x,int y,int w,int h,int color,float alpha){DrawableHelper.fill(m,x,y,x+w,y+h,((int)(255*alpha)<<24)|(color&0xFFFFFF));}
    private FinderPanel(){}
}
