package dev.acedia.mcsrpractice.prenav;

import dev.acedia.mcsrpractice.Lang;
import com.google.gson.JsonObject;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.options.GameOptions;
import java.util.*;

/** Checked before suspension/resumption and before accepting any more samples. */
final class CalibrationGuard {
    private final double fov;private final float ed;
    private final int rd,fps,width,height,gui,mipmap,blend,perspective;
    private final double gamma;
    private final boolean vsync,fullscreen,bob,shadows,unicode,hud,debug,pie,subtitles;
    private final Object graphics,ao,clouds,particles;
    private final List<String> packs;
    CalibrationGuard(MinecraftClient mc){
        GameOptions o=mc.options;fov=o.fov;ed=o.entityDistanceScaling;rd=o.viewDistance;fps=o.maxFps;width=mc.getWindow().getFramebufferWidth();height=mc.getWindow().getFramebufferHeight();
        vsync=o.enableVsync;fullscreen=mc.getWindow().isFullscreen();gui=o.guiScale;mipmap=o.mipmapLevels;blend=o.biomeBlendRadius;gamma=o.gamma;
        graphics=o.graphicsMode;ao=o.ao;clouds=o.cloudRenderMode;particles=o.particles;shadows=o.entityShadows;unicode=o.forceUnicodeFont;packs=new ArrayList<>(o.resourcePacks);
        bob=o.bobView;perspective=o.perspective;hud=o.hudHidden;debug=o.debugEnabled;pie=o.debugProfilerEnabled;subtitles=o.showSubtitles;
    }
    String changed(MinecraftClient mc){
        GameOptions o=mc.options;
        if(o.fov!=fov)return Lang.t("視野角");
        if(o.viewDistance!=rd)return Lang.t("描画距離");
        if(o.entityDistanceScaling!=ed)return Lang.t("エンティティ表示距離");
        if(o.maxFps!=fps)return Lang.t("最大フレームレート");
        if(o.enableVsync!=vsync)return Lang.t("垂直同期");
        if(mc.getWindow().getFramebufferWidth()!=width||mc.getWindow().getFramebufferHeight()!=height||mc.getWindow().isFullscreen()!=fullscreen)return Lang.t("ウィンドウの大きさ・全画面表示");
        if(o.guiScale!=gui||o.forceUnicodeFont!=unicode)return Lang.t("GUIの表示");
        if(o.graphicsMode!=graphics||o.ao!=ao||o.cloudRenderMode!=clouds||o.particles!=particles||o.entityShadows!=shadows||o.mipmapLevels!=mipmap||o.biomeBlendRadius!=blend||o.gamma!=gamma)return Lang.t("描画の品質・明るさ");
        if(!packs.equals(o.resourcePacks))return Lang.t("リソースパック");
        if(o.bobView!=bob||o.perspective!=perspective||o.hudHidden!=hud||o.debugEnabled!=debug||o.debugProfilerEnabled!=pie||o.showSubtitles!=subtitles)return Lang.t("画面の表示状態");
        return null;
    }
    void describe(JsonObject e){
        e.addProperty("gui_scale",gui);e.addProperty("graphics",String.valueOf(graphics));e.addProperty("ambient_occlusion",String.valueOf(ao));e.addProperty("clouds",String.valueOf(clouds));e.addProperty("particles",String.valueOf(particles));e.addProperty("entity_shadows",shadows);e.addProperty("mipmap_levels",mipmap);e.addProperty("biome_blend_radius",blend);e.addProperty("gamma",gamma);
    }
}
