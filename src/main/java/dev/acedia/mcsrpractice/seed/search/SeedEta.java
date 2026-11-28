package dev.acedia.mcsrpractice.seed.search;

import dev.acedia.mcsrpractice.Lang;
/** 推定だけの純粋関数。遊べる候補を1つ得るまでの探索・確認の遅い方を使う。 */
public final class SeedEta {
    public final double seconds;public final boolean known,lowerBound;
    private SeedEta(double seconds,boolean known,boolean lower){this.seconds=seconds;this.known=known;this.lowerBound=lower;}
    public static SeedEta unknown(){return new SeedEta(0,false,false);}
    public static SeedEta calculate(long n,long candidates,long checked,long passed,long verifyNanos,double rate,long queued,boolean ready){
        if(ready)return new SeedEta(0,true,false);
        if(n<200||!(rate>0)||!Double.isFinite(rate))return unknown();
        double pc=candidates==0?Math.min(1,3.0/n):(candidates+0.5)/(n+1.0);
        double pv=checked==0?1:(passed+0.5)/(checked+1.0);
        double sv=checked==0?0:verifyNanos/1e9/checked;
        double seconds=Math.max(1/(rate*pc),sv)/pv;
        if(queued*pv>=1)seconds=Math.min(seconds,sv/pv);
        return new SeedEta(seconds,true,candidates==0||checked==0);
    }
    public static SeedEta slower(SeedEta a,SeedEta b){
        if(!a.known||!b.known)return unknown();
        return new SeedEta(Math.max(a.seconds,b.seconds),true,a.lowerBound||b.lowerBound);
    }
    public static SeedEta plus(SeedEta a,SeedEta b){
        if(!a.known||!b.known)return unknown();
        return new SeedEta(a.seconds+b.seconds,true,a.lowerBound||b.lowerBound);
    }
    public String text(){
        if(!known)return "-";if(seconds<=0&&!lowerBound)return Lang.t("探索済み");
        if(lowerBound&&seconds<60)return "-";
        if(seconds>=86400)return Lang.t("1日以上");
        if(lowerBound){long minutes=(long)(seconds/60);return minutes<60?Lang.t("%s分以上",minutes):Lang.t("%s時間%s分以上",minutes/60,minutes%60);}
        if(seconds<60)return Lang.t("1分未満");
        long minutes=Math.max(1,Math.round(seconds/60));
        return minutes<60?Lang.t("約%s分",minutes):Lang.t("約%s時間%s分",minutes/60,minutes%60);
    }
}
