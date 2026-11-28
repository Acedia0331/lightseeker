package dev.acedia.mcsrpractice.prenav;

import dev.acedia.mcsrpractice.config.PracticeConfig;
import dev.acedia.mcsrpractice.mixin.PrenavDebugAccessor;
import net.minecraft.client.MinecraftClient;
import org.lwjgl.glfw.GLFW;
import java.lang.reflect.*;
import java.util.*;

/** Runtime-only override; never saves PracticeConfig. Renderer settings remain the user's. */
final class CalibrationSettings {
    private final Map<Field,Object> config=new LinkedHashMap<>();
    private boolean debug,pie,hud,bob,pause,hitbox,borders,fullscreen,maximized;
    private int perspective,width,height,x,y,rd,fps;
    private double fov,ed;
    void capture(MinecraftClient mc)throws Exception {
        for(Field f:PracticeConfig.class.getFields())if(Modifier.isStatic(f.getModifiers()) && !Modifier.isFinal(f.getModifiers()) && (f.getType()==boolean.class || f.getType().isEnum()))config.put(f,f.get(null));
        debug=mc.options.debugEnabled;pie=mc.options.debugProfilerEnabled;hud=mc.options.hudHidden;bob=mc.options.bobView;pause=mc.options.pauseOnLostFocus;perspective=mc.options.perspective;
        fov=mc.options.fov;ed=mc.options.entityDistanceScaling;rd=mc.options.viewDistance;fps=mc.options.maxFps;
        hitbox=mc.getEntityRenderManager().shouldRenderHitboxes();borders=((PrenavDebugAccessor)mc.debugRenderer).prenav$getBorders();fullscreen=mc.getWindow().isFullscreen();
        long h=mc.getWindow().getHandle();maximized=GLFW.glfwGetWindowAttrib(h,GLFW.GLFW_MAXIMIZED)==GLFW.GLFW_TRUE;width=mc.getWindow().getWidth();height=mc.getWindow().getHeight();x=mc.getWindow().getX();y=mc.getWindow().getY();
    }
    void apply(MinecraftClient mc)throws Exception {
        for(Field f:config.keySet())if(f.getType()==boolean.class)f.setBoolean(null,false);else for(Object e:f.getType().getEnumConstants())if(((Enum<?>)e).name().equals("OFF"))f.set(null,e);
        mc.options.debugEnabled=true;mc.options.debugProfilerEnabled=true;mc.options.hudHidden=false;mc.options.bobView=false;mc.options.pauseOnLostFocus=false;mc.options.perspective=0;
        ((PrenavDebugAccessor)mc.debugRenderer).prenav$setBorders(false);
        if(mc.getWindow().isFullscreen())mc.getWindow().toggleFullscreen();
        mc.options.fullscreen=false;
        GLFW.glfwShowWindow(mc.getWindow().getHandle());GLFW.glfwMaximizeWindow(mc.getWindow().getHandle());GLFW.glfwFocusWindow(mc.getWindow().getHandle());
    }
    void restore(MinecraftClient mc)throws Exception {
        for(Map.Entry<Field,Object> e:config.entrySet())e.getKey().set(null,e.getValue());
        mc.options.debugEnabled=debug;mc.options.debugProfilerEnabled=pie;mc.options.hudHidden=hud;mc.options.bobView=bob;mc.options.pauseOnLostFocus=pause;mc.options.perspective=perspective;
        // 測る値(カードで決めたもの)から、元のビデオ設定に戻す
        mc.options.fov=fov;mc.options.entityDistanceScaling=(float)ed;mc.options.viewDistance=rd;mc.options.maxFps=fps;mc.getWindow().setFramerateLimit(fps);
        mc.getEntityRenderManager().setRenderHitboxes(hitbox);((PrenavDebugAccessor)mc.debugRenderer).prenav$setBorders(borders);
        if(mc.getWindow().isFullscreen()!=fullscreen)mc.getWindow().toggleFullscreen();mc.options.fullscreen=fullscreen;
        if(!fullscreen){if(maximized)GLFW.glfwMaximizeWindow(mc.getWindow().getHandle());else{GLFW.glfwRestoreWindow(mc.getWindow().getHandle());GLFW.glfwSetWindowSize(mc.getWindow().getHandle(),width,height);GLFW.glfwSetWindowPos(mc.getWindow().getHandle(),x,y);}}
    }
    boolean restored(MinecraftClient mc)throws Exception {
        for(Map.Entry<Field,Object> e:config.entrySet())if(!Objects.equals(e.getKey().get(null),e.getValue()))return false;
        return mc.options.debugEnabled==debug && mc.options.debugProfilerEnabled==pie && mc.options.hudHidden==hud && mc.options.bobView==bob && mc.options.pauseOnLostFocus==pause && mc.options.perspective==perspective && mc.getEntityRenderManager().shouldRenderHitboxes()==hitbox && ((PrenavDebugAccessor)mc.debugRenderer).prenav$getBorders()==borders && mc.getWindow().isFullscreen()==fullscreen;
    }
}
