package dev.acedia.mcsrpractice.gui.ui;

import dev.acedia.mcsrpractice.Lang;
import static dev.acedia.mcsrpractice.gui.ui.PreviewScene.argb;
import static dev.acedia.mcsrpractice.gui.ui.PreviewScene.fill;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.acedia.mcsrpractice.gui.ui.UiModel.Preview;
import dev.acedia.mcsrpractice.projectile.TrajectoryRenderer;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawableHelper;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;

/** 飛距離と詳しい数値の説明画像(表示だけ)。数値は見本で、実際の測定値ではない。 */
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
    /** 10×5 の枠の右上に表示だけ(画面の右上に出るもの)。値はパールを 13° で投げたときのもの */
    static Preview panel() {
        return (dh,m,x,y,w)-> {
            MinecraftClient mc=MinecraftClient.getInstance();
            String[] lines=Lang.t(new String[]{"§b軌道予測: §fエンダーパール","§7入力: サーバー","§7着弾まで: §f27 tick §7(1.35 s)",
                    "§7水平 §f34.60 §7/ 高低差 §f-1.62","§7テレポート先: §f128.42, 63.00, -305.17"});
            float fit=w/160F;int h;
            m.push();m.translate(x,y,0);m.scale(fit,fit,1);
            try(PreviewScene s=new PreviewScene(160)) {
                h=s.window(m,0,0,10,5,PreviewScene.Sky.OVERWORLD);
                fill(m,0,0,160,80,0xFF283E50);
                int tw=0;
                for(String l:lines)tw=Math.max(tw,mc.textRenderer.getWidth(l));
                float k=Math.min(.85F,152F/tw);
                m.push();m.translate(160-4-tw*k,4,0);m.scale(k,k,1);
                int yy=0;for(String l:lines){mc.textRenderer.drawWithShadow(m,l,0,yy,WHITE);yy+=10;}
                m.pop();
            } finally {m.pop();}
            return (int)Math.ceil(h*fit)+4;
        };
    }
}
