package dev.acedia.mcsrpractice.prenav;

import dev.acedia.mcsrpractice.Lang;
import com.google.gson.*;
import dev.acedia.mcsrpractice.mixin.*;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.block.*;
import net.minecraft.block.entity.MobSpawnerBlockEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.util.ScreenshotUtils;
import net.minecraft.entity.*;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resource.DataPackSettings;
import net.minecraft.server.integrated.IntegratedServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.profiler.*;
import net.minecraft.util.registry.RegistryTracker;
import net.minecraft.world.*;
import net.minecraft.world.gen.GeneratorOptions;
import net.minecraft.world.level.LevelInfo;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL11;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/** User-invoked, bounded calibration. Only the newly created world is ever modified. */
public final class PrenavCalibration {
    public static final String PATH="root\u001egameRenderer\u001elevel\u001eentities";
    public static double projectionFov;
    public static final PrenavCalibration INSTANCE=new PrenavCalibration();
    private volatile boolean active,setupDone;
    private volatile String setupError;
    private boolean configured,measuring,suspended,cancelRequested,finishing;
    private long started,stageStarted,sampleStarted,lastVisits=-1,shuffleSeed;
    private int index=-1,repeat,stageFrames,discarded;
    private List<CalibrationCase> cases;
    private final List<BlockPos> placed=new ArrayList<>();
    private final Map<String,Long> previousTimes=new HashMap<>();
    private JsonArray rows,frames;
    private JsonObject environment,report;
    private Path directory;
    private CalibrationSettings settings;
    private CalibrationRequest request;
    private CalibrationGuard guard;
    private IntegratedServer server;
    private String worldName;
    /** 測定用のワールドの表示名 */
    private String levelName;
    /** このとき測定用のワールドを作り始めたか(作っていなければ、後始末で何も消さない) */
    private boolean worldCreated;
    private double fov,ed;
    /** 測る値(設定画面のカードで決める)。ワールドに入った後に入れ直す(StandardSettings などで上書きされても、この値で測る) */
    private double wantFov,wantEd;private int wantRd,wantFps;
    private int rd,fps,width,height;
    private boolean vsync;
    private final boolean testShort=Boolean.getBoolean("mcsr.prenav.testShort");
    /** 測定する周数。測り始めたときの値のまま */
    private int repetitions(){return request==null?1:request.rounds;}
    public static boolean isActive(){return INSTANCE.active;}
    public void cancel(){cancelRequested=true;}
    public JsonObject result(){return report;}
    private long limitMs=45*60*1000L;
    /** mob の総数(F3 の E: の右の数)。0 = 合わせない */
    private int wantMobs;
    public void start(MinecraftClient mc,int kind,boolean pigSweep) {
        if(active || mc.world!=null || mc.getServer()!=null)throw new IllegalStateException(Lang.t("ワールドを出て、タイトル画面から開いたときだけ測れます"));
        finishing=false;
        worldName=null;levelName=null;worldCreated=false;
        // Start always creates an independent run; a partial report is never imported.
        rows=new JsonArray();frames=new JsonArray();cases=new ArrayList<>();report=null;environment=null;directory=null;settings=null;request=null;guard=null;
        configured=false;setupDone=false;setupError=null;cancelRequested=false;measuring=false;suspended=false;server=null;repeat=0;index=-1;discarded=0;lastVisits=-1;
        previousTimes.clear();placed.clear();started=System.currentTimeMillis();
        try {
            String token=LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"))+"-"+UUID.randomUUID().toString().substring(0,8);
            directory=CalibrationReport.root().resolve(token);Files.createDirectories(directory);
            rows=new JsonArray();frames=new JsonArray();environment=null;report=null;
            settings=new CalibrationSettings();settings.capture(mc);
            PrenavResults.ensureMeasureSettings();request=new CalibrationRequest(kind,pigSweep);
            wantFov=request.fov;wantRd=request.rd;wantEd=request.ed/100.0;wantFps=request.fps;wantMobs=request.mobs;
            cases=new ArrayList<>(CalibrationCase.suite(kind,pigSweep));if(wantMobs>0)cases.removeIf(cc->cc.hidden>0);limitMs=pigSweep?CalibrationCase.PIG_COUNTS.length*45*60*1000L:(long)(45*60*1000L*Math.max(1.0,cases.size()/88.0));limitMs=(long)(limitMs*Math.max(1.0,repetitions()/3.0)); // 88項目・3周まで45分。項目や周数が多ければその分のばす
            limitMs=Math.max(limitMs,frameLimitMs(cases.size()*repetitions(),wantFps)); // フレームレートが低いと、決まった枚数を測るのに時間がかかる
            shuffleSeed=System.nanoTime();Collections.shuffle(cases,new Random(shuffleSeed));
            // フォルダ名は lightseeker-prenav-日時、表示名は「prenav測定 日時」。測定が終わったらワールドは消す
            worldName=net.minecraft.util.FileNameUtil.getNextUniqueName(mc.getLevelStorage().getSavesDirectory(),"lightseeker-prenav-"+LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")),"");
            levelName=Lang.t("prenav測定 %s",dev.acedia.mcsrpractice.seed.world.SeedPlay.when());
            // Unique save name and an explicit title-only start avoid touching the current play world.
            Path saves=mc.getLevelStorage().getSavesDirectory().toAbsolutePath().normalize(),save=saves.resolve(worldName).normalize();
            if(!save.startsWith(saves) || Files.exists(save)){worldName=null;throw new IllegalStateException(Lang.t("同じ名前の測定用のワールドがもうあります。少し待ってからもう一度"));}
            active=true;configured=false;setupDone=false;setupError=null;cancelRequested=false;measuring=false;suspended=false;finishing=false;server=null;
            repeat=0;index=-1;discarded=0;lastVisits=-1;previousTimes.clear();placed.clear();started=System.currentTimeMillis();
            settings.apply(mc);mc.openScreen(null);
            Properties props=new Properties();props.setProperty("level-type","flat");props.setProperty("level-seed","1161");props.setProperty("generate-structures","false");
            GameRules rules=new GameRules();rules.get(GameRules.DO_MOB_SPAWNING).set(false,null);rules.get(GameRules.DO_DAYLIGHT_CYCLE).set(false,null);rules.get(GameRules.DO_WEATHER_CYCLE).set(false,null);rules.get(GameRules.RANDOM_TICK_SPEED).validate("0");
            worldCreated=true; // ここから先で失敗したら、作りかけのワールドを消す
            mc.method_29607(worldName,new LevelInfo(levelName,GameMode.CREATIVE,false,Difficulty.NORMAL,true,rules,DataPackSettings.SAFE_MODE),RegistryTracker.create(),GeneratorOptions.fromProperties(props));
            server=mc.getServer();
        }catch(Exception e){finish(mc,"failed",e.toString());}
    }
    /** Called after the native profiler has completed a frame; true requests a fresh profiler. */
    public boolean frame(MinecraftClient mc,ProfileResult result) {
        if(!active || finishing)return false;
        try {
            if(cancelRequested){finish(mc,"cancelled",null);return false;}
            if(setupError!=null)throw new IllegalStateException(setupError);
            if(System.currentTimeMillis()-started>limitMs)throw new IllegalStateException(Lang.t("%s分たっても終わらなかったので止めました", (limitMs/60000)));
            if(mc.world==null || mc.player==null || mc.getServer()==null){if(configured)throw new IllegalStateException(Lang.t("測定用のワールドから出たので止めました"));return false;}
            String requestChange=request.changed();
            if(requestChange!=null)throw settingsChanged(requestChange);
            if(!configured) {
                if(!mc.getServer().getSaveProperties().getLevelName().equals(levelName))throw new IllegalStateException(Lang.t("測定用のワールドではないので止めました"));
                configured=true;server=mc.getServer();
                // StandardSettings can apply at world entry. Capture the actual in-world settings.
                mc.options.debugEnabled=true;mc.options.debugProfilerEnabled=true;mc.options.hudHidden=false;mc.options.bobView=false;mc.options.perspective=0;mc.options.pauseOnLostFocus=false;
                ((PrenavDebugAccessor)mc.debugRenderer).prenav$setBorders(false);
                applyWanted(mc);
                fov=mc.options.fov;ed=mc.options.entityDistanceScaling;rd=mc.options.viewDistance;fps=mc.options.maxFps;vsync=mc.options.enableVsync;width=mc.getWindow().getFramebufferWidth();height=mc.getWindow().getFramebufferHeight();environment=captureEnvironment(mc);guard=new CalibrationGuard(mc);guard.describe(environment);environment.add("measurement_request",request.json());
                server.execute(()->{
                    try {
                        ServerWorld w=server.getOverworld();w.setTimeOfDay(18000);
                        for(int x=-2;x<=6;x++)for(int z=-2;z<=2;z++)w.setChunkForced(x,z,true);
                        for(int x=-32;x<=80;x++)for(int z=-12;z<=16;z++)w.setBlockState(new BlockPos(x,129,z),Blocks.STONE.getDefaultState(),3);
                        server.getPlayerManager().getPlayerList().forEach(p->{p.abilities.allowFlying=true;p.abilities.flying=false;p.setNoGravity(true);p.networkHandler.requestTeleport(.5,130,.5,-90,0);p.sendAbilitiesUpdate();});
                        setupDone=true;
                    }catch(Throwable e){setupError=e.toString();}
                });return true;
            }
            if(mc.getServer()!=server)throw new IllegalStateException(Lang.t("別のワールドに切り替わったので止めました"));
            String environmentChange=guard.changed(mc);
            if(environmentChange!=null)throw settingsChanged(environmentChange);
            if(index<0){if(setupDone)next(mc);return true;}
            if(!setupDone)return false;
            boolean focus=mc.isWindowFocused() && mc.currentScreen==null && mc.getOverlay()==null;
            if(!focus) {
                if(!suspended){suspended=true;discarded++;resetStage();title(mc,Lang.t("一時停止中。マイクラのウィンドウに戻すと続きから測ります"));return true;}
                return false;
            }
            if(suspended){suspended=false;resetStage();title(mc,Lang.t("続きから測ります"));return true;}
            CalibrationCase c=cases.get(index);
            mc.player.yaw=mc.player.prevYaw=-90;mc.player.pitch=mc.player.prevPitch=0;mc.player.abilities.flying=false;mc.player.setNoGravity(true);mc.player.setVelocity(Vec3d.ZERO);
            mc.getEntityRenderManager().setRenderHitboxes(c.hitbox());
            if(result==null)return false;
            ProfileLocationInfo info=((PrenavProfileAccessor)result).prenav$getInfos().get(PATH);
            if(info==null || info.getVisitCount()==lastVisits)return false;
            lastVisits=info.getVisitCount();stageFrames++;
            if(!measuring) {
                long warm=testShort?500:(rows.size()==0?10000:1000);
                if(stageFrames<(testShort?30:60) || System.currentTimeMillis()-stageStarted<warm || !mc.worldRenderer.isTerrainRenderComplete())return false;
                environment.addProperty("projection_fov",projectionFov);environment.addProperty("creative_flying",false);
                // 測っている1.5秒だけチャットを隠す(チャットの文字の描画を円グラフに混ぜないため)
                hideChat(mc,true);
                measuring=true;sampleStarted=System.currentTimeMillis();previousTimes.clear();frames=new JsonArray();lastVisits=-1;return true;
            }
            Map<String,? extends ProfileLocationInfo> infos=((PrenavProfileAccessor)result).prenav$getInfos();
            if(Math.abs(projectionFov-fov)>.01)throw new IllegalStateException(Lang.t("画面の実際のFOVが設定と違うので止めました: %s / %s", projectionFov, fov));
            JsonObject f=new JsonObject();f.addProperty("projection_fov",projectionFov);
            for(String suffix:Arrays.asList("","\u001eprepare","\u001eentities","\u001eblockentities","\u001edestroyProgress")){
                ProfileLocationInfo loc=infos.get(PATH+suffix);long now=loc==null?0:loc.getTotalTime(),delta=now-previousTimes.getOrDefault(suffix,0L);if(delta<0)throw new IllegalStateException(Lang.t("円グラフの計測がリセットされたので止めました"));previousTimes.put(suffix,now);f.addProperty(suffix.isEmpty()?"parent_ns":suffix.substring(1)+"_ns",delta);
            }
            f.addProperty("focused",focus);f.addProperty("E",mc.worldRenderer.getEntitiesDebugString());f.addProperty("crosshair",mc.crosshairTarget==null?"null":mc.crosshairTarget.getType().name());frames.add(f);
            if(frames.size()<(testShort?30:60) || System.currentTimeMillis()-sampleStarted<(testShort?500:1500))return false;
            record(result,c);next(mc);return true;
        }catch(Throwable e){dev.acedia.mcsrpractice.McsrPracticeClient.LOGGER.error("Prenav calibration",e);finish(mc,"failed",e.toString());return false;}
    }
    private void record(ProfileResult result,CalibrationCase c)throws Exception {
        JsonObject row=new JsonObject();row.addProperty("id",c.id);row.addProperty("label",c.label);row.addProperty("mode",c.mode);row.addProperty("mode_name",CalibrationCase.modeName(c.mode));row.addProperty("repeat",repeat);row.addProperty("hover",c.hover());row.addProperty("hitboxes",c.hitbox());row.addProperty("spawner",c.spawner);row.addProperty("chests",c.chests);row.addProperty("chest_behind",c.behind);row.addProperty("zombies",c.zombies);row.addProperty("skeletons",c.skeletons);row.addProperty("hidden_pigs",wantMobs>0?Math.max(0,wantMobs-1-c.zombies-c.skeletons):c.hidden);row.addProperty("mob_total",wantMobs);row.addProperty("distance",32);row.addProperty("frames",frames.size());
        JsonArray pie=new JsonArray();double b=0,u=0;
        for(ProfilerTiming t:result.getTimings(PATH)){JsonObject p=new JsonObject();String n=ProfileResult.getHumanReadableName(t.name);p.addProperty("name",n);p.addProperty("parent_percent",t.parentSectionUsagePercentage);p.addProperty("visits",t.visitCount);pie.add(p);if(n.equals("blockentities"))b=t.parentSectionUsagePercentage;if(n.equals("unspecified"))u=t.parentSectionUsagePercentage;}
        long parent=0,block=0;for(JsonElement e:frames){JsonObject f=e.getAsJsonObject();parent+=f.get("parent_ns").getAsLong();block+=f.get("blockentities_ns").getAsLong();String hit=f.get("crosshair").getAsString();if(c.hover() && !hit.equals("BLOCK"))throw new IllegalStateException(Lang.t("照準がガラスに合わなかったので止めました"));}
        row.add("native_pie",pie);row.addProperty("B",b);row.addProperty("U",u);row.addProperty("S",b+u);row.addProperty("parent_us",parent/(1000.0*frames.size()));row.addProperty("B_us",block/(1000.0*frames.size()));long elapsed=System.currentTimeMillis()-sampleStarted;row.addProperty("sample_ms",elapsed);row.addProperty("fps",1000.0*frames.size()/elapsed);row.addProperty("entity_debug",frames.get(frames.size()-1).getAsJsonObject().get("E").getAsString());
        String raw=String.format(Locale.ROOT,"r%d-%s-mode%d",repeat,c.id,c.mode);CalibrationReport.frames(directory,raw,frames);row.addProperty("raw_frames","frames/"+raw+".json.gz");rows.add(row);
        dev.acedia.mcsrpractice.McsrPracticeClient.LOGGER.info("PRENAV case {}/{} {} mode={} B={} U={}",rows.size(),cases.size()*repetitions(),c.id,c.mode,b,u);
        save("running",null);
    }
    private void next(MinecraftClient mc) {
        index++;
        if(index>=cases.size()){index=0;repeat++;if(repeat>=repetitions()){finish(mc,"completed",null);return;}Collections.shuffle(cases,new Random(shuffleSeed+repeat));}
        setupDone=false;resetStage();CalibrationCase c=cases.get(index);title(mc,Lang.t("%s(%s)",Lang.t(c.label),Lang.t(CalibrationCase.modeLabel(c.mode))));mc.worldRenderer.reload();
        server.execute(()->{
            try {
                if(mc.getServer()!=server)throw new IllegalStateException(Lang.t("測定用のワールドのサーバーが変わったので止めました"));
                ServerWorld w=server.getOverworld();List<Entity> remove=new ArrayList<>();for(Entity e:w.iterateEntities())if(!(e instanceof PlayerEntity))remove.add(e);for(Entity e:remove)e.remove();
                for(BlockPos p:placed)w.setBlockState(p,Blocks.AIR.getDefaultState(),3);placed.clear();
                if(!c.spawner.isEmpty()){
                    BlockPos p=new BlockPos(32,131,0);place(w,p,Blocks.SPAWNER.getDefaultState());MobSpawnerBlockEntity be=(MobSpawnerBlockEntity)w.getBlockEntity(p);CompoundTag n=be.getLogic().toTag(new CompoundTag()),spawn=new CompoundTag();spawn.putString("id","minecraft:"+c.spawner);n.put("SpawnData",spawn);n.remove("SpawnPotentials");n.putShort("RequiredPlayerRange",(short)0);n.putShort("Delay",(short)30000);be.getLogic().fromTag(n);be.markDirty();w.getChunkManager().markForUpdate(p);
                }
                for(int j=0;j<c.chests;j++)place(w,new BlockPos(c.behind?48:16,131,j*2),Blocks.CHEST.getDefaultState());
                if(c.hover())place(w,new BlockPos(3,131,0),Blocks.GLASS.getDefaultState());
                w.setTimeOfDay(18000); // 夜にして、ゾンビが日光で燃えないようにする(要塞の中と同じく火の見た目なし)
                for(int j=0;j<c.zombies;j++)spawn(w,"zombie",20+(j%3)*2,130,(j/3)*2+.5);
                for(int j=0;j<c.skeletons;j++)spawn(w,"skeleton",20+(j%3)*2,130,(j/3)*2+.5); // ゾンビと同じ所に
                // mob の総数を決めてあれば、自分(1)と見えている mob の分を引いた残りを見えない豚にする
                int pigs=wantMobs>0?Math.max(0,wantMobs-1-c.zombies-c.skeletons):c.hidden;
                for(int j=0;j<pigs;j++)spawn(w,"pig",-20-(j%10)*.4,130,-5+(j/10)*.4); // プレイヤー(x=0.5、+x 向き)の後ろ。画面の外
                server.getPlayerManager().getPlayerList().forEach(p->p.networkHandler.requestTeleport(.5,130,.5,-90,0));setupDone=true;
            }catch(Throwable e){setupError=e.toString();}
        });
    }
    /** 測る値を入れる(違うときだけ)。描画距離が変わったら地形を組み直す */
    private void applyWanted(MinecraftClient mc){
        boolean terrain=false;
        if(mc.options.fov!=wantFov)mc.options.fov=wantFov;
        if(mc.options.entityDistanceScaling!=(float)wantEd)mc.options.entityDistanceScaling=(float)wantEd; // 1.16.1 では float
        if(mc.options.viewDistance!=wantRd){mc.options.viewDistance=wantRd;terrain=true;}
        if(mc.options.maxFps!=wantFps){mc.options.maxFps=wantFps;mc.getWindow().setFramerateLimit(wantFps);}
        if(terrain && mc.worldRenderer!=null)mc.worldRenderer.scheduleTerrainUpdate();
    }
    private static IllegalStateException settingsChanged(String item){
        return new IllegalStateException(Lang.t("測定中に設定が変わったため中止しました(%s)。設定を確認して、最初から測り直してください。", item));
    }
    /** 1件は待つ60枚と測る60枚。地形の読み込みなどに5秒足し、全体に3割の余裕を見る */
    static long frameLimitMs(int measurements,int fps){return (long)(measurements*(120_000.0/Math.max(1,fps)+5_000.0)*1.3);}
    public String progressText(){return CalibrationProgress.active(rows==null?0:rows.size(),cases==null?0:cases.size()*repetitions());}
    private void resetStage(){hideChat(MinecraftClient.getInstance(),false);measuring=false;stageFrames=0;stageStarted=System.currentTimeMillis();lastVisits=-1;frames=new JsonArray();previousTimes.clear();}
    private void place(ServerWorld w,BlockPos p,net.minecraft.block.BlockState s){w.setBlockState(p,s,3);placed.add(p);}
    private static void spawn(ServerWorld w,String type,double x,double y,double z){CompoundTag n=new CompoundTag();n.putString("id","minecraft:"+type);for(String k:new String[]{"NoAI","NoGravity","Invulnerable","Silent","PersistenceRequired"})n.putBoolean(k,true);Entity e=EntityType.loadEntityWithPassengers(n,w,a->a);if(e==null)throw new IllegalArgumentException(type);if(type.equals("skeleton"))((MobEntity)e).equipStack(EquipmentSlot.MAINHAND,new ItemStack(Items.BOW));e.refreshPositionAndAngles(x,y,z,0,0);w.spawnEntity(e);}
    /** 進み具合をチャットに出す。同じ id で出すので1行が更新される */
    private static final int CHAT_ID=0x70726e76;
    private void title(MinecraftClient mc,String s){
        try{
            int total=cases.size()*repetitions();String position=CalibrationProgress.active(rows.size(),total);
            ((PrenavChatInvoker)mc.inGameHud.getChatHud()).prenav$addMessage(new net.minecraft.text.LiteralText(Lang.t("§b[prenav基準値] §f%s  §7%s  §8(Escで中止)",position,s)),CHAT_ID);
        }catch(RuntimeException ignored){}
    }
    /** 測っている間だけチャットを隠す。元の設定は最初に覚えておき、終わったら戻す */
    private net.minecraft.client.options.ChatVisibility chatBefore;
    private boolean chatHidden;
    private void hideChat(MinecraftClient mc,boolean hide){
        if(mc==null || mc.options==null)return;
        if(hide && !chatHidden){chatBefore=mc.options.chatVisibility;mc.options.chatVisibility=net.minecraft.client.options.ChatVisibility.HIDDEN;chatHidden=true;}
        else if(!hide && chatHidden){mc.options.chatVisibility=chatBefore;chatHidden=false;}
    }
    private JsonObject captureEnvironment(MinecraftClient mc){
        JsonObject e=new JsonObject();e.addProperty("minecraft","1.16.1");e.addProperty("java",System.getProperty("java.version"));e.addProperty("os",System.getProperty("os.name"));e.addProperty("cpu",com.mojang.blaze3d.platform.GlDebugInfo.getCpuInfo());e.addProperty("gpu",GL11.glGetString(GL11.GL_RENDERER));e.addProperty("driver",GL11.glGetString(GL11.GL_VERSION));e.addProperty("width",width);e.addProperty("height",height);e.addProperty("maximized",GLFW.glfwGetWindowAttrib(mc.getWindow().getHandle(),GLFW.GLFW_MAXIMIZED)==GLFW.GLFW_TRUE);e.addProperty("decorated",GLFW.glfwGetWindowAttrib(mc.getWindow().getHandle(),GLFW.GLFW_DECORATED)==GLFW.GLFW_TRUE);e.addProperty("fullscreen",mc.getWindow().isFullscreen());e.addProperty("fov",fov);e.addProperty("render_distance",rd);e.addProperty("entity_distance",ed);e.addProperty("fps_limit",fps);e.addProperty("vsync",vsync);e.addProperty("heap_max",Runtime.getRuntime().maxMemory());e.add("resource_packs",new Gson().toJsonTree(mc.options.resourcePacks));e.addProperty("practice_hooks","suppressed during calibration");
        e.addProperty("protocol",testShort?"development_short":repetitions()+"_repeats_1.5s_sample");List<String> mods=new ArrayList<>();FabricLoader.getInstance().getAllMods().forEach(m->mods.add(m.getMetadata().getId()+":"+m.getMetadata().getVersion().getFriendlyString()));Collections.sort(mods);e.add("mods",new Gson().toJsonTree(mods));return e;
    }
    private void save(String status,String error)throws Exception {
        JsonObject r=new JsonObject();r.addProperty("schema_version",1);r.addProperty("created_at",directory.getFileName().toString());r.addProperty("status",status);r.addProperty("protocol",testShort?"development_short":repetitions()+"_repeats_1.5s_sample");r.addProperty("world",worldName);r.addProperty("result_directory",directory.toAbsolutePath().toString());r.add("environment",environment==null?new JsonObject():environment);r.addProperty("shuffle_seed",shuffleSeed);r.addProperty("expected_cases",cases==null?0:cases.size()*repetitions());r.addProperty("completed_cases",rows==null?0:rows.size());r.addProperty("current_case",CalibrationProgress.number(rows==null?0:rows.size(),cases==null?0:cases.size()*repetitions(),!"completed".equals(status)));if(request!=null)r.add("requested_settings",request.json());r.addProperty("discarded_attempts",discarded);r.addProperty("elapsed_ms",System.currentTimeMillis()-started);r.addProperty("error",error);r.add("cases",rows==null?new JsonArray():rows);r.add("summary",CalibrationStats.summarize(rows==null?new JsonArray():rows));report=r;CalibrationReport.save(directory,r);
    }
    private void finish(MinecraftClient mc,String status,String error) {
        if(finishing)return;finishing=true;
        try {
            // Keep hooks suppressed until the calibration world has finished saving.
            if(server==null && mc.getServer()!=null && levelName!=null && mc.getServer().getSaveProperties().getLevelName().equals(levelName))server=mc.getServer();
            if(server!=null && mc.getServer()==server){server.stop(false);if(mc.world!=null)mc.world.disconnect();mc.disconnect();}
            deleteWorld(mc);
        }catch(Throwable e){error=(error==null?"":error+"; ")+e;status="failed";}
        hideChat(mc,false);
        try {if(settings!=null)settings.restore(mc);active=false;if(directory!=null){save(status,error);report.addProperty("runtime_settings_restored",settings==null || settings.restored(mc));CalibrationReport.save(directory,report);}}
        catch(Throwable e){active=false;dev.acedia.mcsrpractice.McsrPracticeClient.LOGGER.error("Prenav cleanup",e);}
        // 結果は設定画面の Spawner ESP の「prenav基準値の自動測定」に出す
        PrenavResults.finished(report);
        mc.openScreen(dev.acedia.mcsrpractice.gui.ui.PracticeUi.openCard(new TitleScreen(),"prenav"));
    }
    /**
     * 測定用のワールドを消す。このとき作ったフォルダだけを、ワールドの保存が終わるのを待って裏で消す
     * (1 秒ごとに 30 回まで試す)。消せなくても測定の結果には関係しない
     */
    private void deleteWorld(MinecraftClient mc){
        if(worldName==null || !worldCreated)return;
        final Path saves=mc.getLevelStorage().getSavesDirectory().toAbsolutePath().normalize(),save=saves.resolve(worldName).normalize();
        if(!save.startsWith(saves) || save.equals(saves) || !worldName.startsWith("lightseeker-prenav-"))return;
        Thread t=new Thread(()->{
            Throwable last=null;
            for(int i=0;i<30;i++){
                try{
                    Thread.sleep(1000L);
                    if(mc.getServer()!=null)continue; // まだ閉じていない
                    if(!Files.isDirectory(save))return;
                    try(java.util.stream.Stream<Path> walk=Files.walk(save)){
                        java.util.List<Path> all=new java.util.ArrayList<>();walk.forEach(all::add);
                        java.util.Collections.reverse(all);
                        for(Path q:all)Files.deleteIfExists(q);
                    }
                    return;
                }catch(Throwable e){last=e;}
            }
            dev.acedia.mcsrpractice.McsrPracticeClient.LOGGER.warn("prenav の測定用ワールドを消せませんでした: "+save,last);
        },"mcsr-prenav-cleanup");
        t.setDaemon(true);t.start();
    }
    private PrenavCalibration(){}
}
