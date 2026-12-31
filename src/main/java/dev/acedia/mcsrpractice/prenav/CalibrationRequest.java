package dev.acedia.mcsrpractice.prenav;

import dev.acedia.mcsrpractice.Lang;
import com.google.gson.JsonObject;
import dev.acedia.mcsrpractice.config.PracticeConfig;

/** Immutable measurement choices. A later UI/config change must never alter an existing run. */
final class CalibrationRequest {
    final int kind,selectedSuite,fov,rd,ed,fps,mobs,rounds;
    final boolean sweep,selectedSweep;
    CalibrationRequest(int kind,boolean sweep){
        this.kind=kind;this.sweep=sweep;
        selectedSuite=PrenavResults.suite;selectedSweep=PrenavResults.pigSweep;
        fov=PracticeConfig.prenavFov;rd=PracticeConfig.prenavRd;ed=PracticeConfig.prenavEd;fps=PracticeConfig.prenavFps;mobs=PracticeConfig.prenavMobTotal;rounds=PracticeConfig.prenavRounds;
    }
    String changed(){
        if(PracticeConfig.prenavFov!=fov)return Lang.t("測定の視野角");
        if(PracticeConfig.prenavRd!=rd)return Lang.t("測定の描画距離");
        if(PracticeConfig.prenavEd!=ed)return Lang.t("測定のエンティティ表示距離");
        if(PracticeConfig.prenavFps!=fps)return Lang.t("測定の最大フレームレート");
        if(PracticeConfig.prenavMobTotal!=mobs)return Lang.t("測定のmobの総数");
        if(PrenavResults.suite!=selectedSuite||PrenavResults.pigSweep!=selectedSweep)return Lang.t("スポナーの種類");
        return null;
    }
    JsonObject json(){
        JsonObject j=new JsonObject();j.addProperty("suite",kind);j.addProperty("pig_sweep",sweep);j.addProperty("fov",fov);j.addProperty("render_distance",rd);j.addProperty("entity_distance_percent",ed);j.addProperty("fps_limit",fps);j.addProperty("mob_total",mobs);j.addProperty("rounds",rounds);return j;
    }
}
