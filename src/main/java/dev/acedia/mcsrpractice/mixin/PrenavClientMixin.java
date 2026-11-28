package dev.acedia.mcsrpractice.mixin;
import dev.acedia.mcsrpractice.prenav.*;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.TickDurationMonitor;
import net.minecraft.util.profiler.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MinecraftClient.class)
public abstract class PrenavClientMixin {
    @Shadow private TickTimeTracker tickTimeTracker;
    @Shadow private ProfileResult tickProfilerResult;
    @Shadow private Profiler profiler;
    @Shadow private String openProfilerSection;
    @Unique private boolean prenav$ownsProfiler;
    @Unique private String prenav$previousSection;
    @Inject(method="endMonitor",at=@At("TAIL"))
    private void prenav$frame(boolean active,TickDurationMonitor monitor,CallbackInfo ci){
        if(PrenavCalibration.isActive()){
            if(!prenav$ownsProfiler){prenav$ownsProfiler=true;prenav$previousSection=openProfilerSection;}
            openProfilerSection=PrenavCalibration.PATH;
            // endMonitor has already ended this profiler tick. Cleanup can render saving screens.
            Profiler completed=profiler;profiler=DummyProfiler.INSTANCE;
            if(PrenavCalibration.INSTANCE.frame((MinecraftClient)(Object)this,tickProfilerResult) && PrenavCalibration.isActive()){
                tickTimeTracker.enable();profiler=tickTimeTracker.getProfiler();tickProfilerResult=null;
            }else if(PrenavCalibration.isActive())profiler=completed;
        }
        if(!PrenavCalibration.isActive() && prenav$ownsProfiler){prenav$ownsProfiler=false;openProfilerSection=prenav$previousSection;tickTimeTracker.disable();profiler=DummyProfiler.INSTANCE;tickProfilerResult=null;}
    }
    @Inject(method="handleInputEvents",at=@At("HEAD"),cancellable=true)
    private void prenav$lockInputs(CallbackInfo ci){if(PrenavCalibration.isActive())ci.cancel();}
    /** 見本の書き出し(-Dmcsr.preview.dump=true のときだけ動く) */
    @Inject(method="tick",at=@At("TAIL"))
    private void prenav$previewDump(CallbackInfo ci){dev.acedia.mcsrpractice.DevHooks.clientTick((MinecraftClient)(Object)this);}
}
