package dev.acedia.mcsrpractice.seed.search;

import com.google.gson.JsonObject;
import dev.acedia.mcsrpractice.seed.*;
import dev.acedia.mcsrpractice.seed.filter.*;
import dev.acedia.mcsrpractice.seed.verify.BackgroundVerifier;
import java.util.*;
import java.util.concurrent.*;

/** 新しい条件の軽い試行。プール・カーソル・遊んだシードには触れない。 */
public final class SeedEstimateService {
    private static final Set<SeedEstimateService> SERVICES=Collections.newSetFromMap(new ConcurrentHashMap<SeedEstimateService,Boolean>());
    private final SeedPicker picker;private final ExecutorService executor;
    private volatile long generation;private String selected;private Future<?> future;
    private long cachedAt;private String cachedKey,cachedText="-";private final String[] cachedDimensions={"-","-","-"};
    public SeedEstimateService(SeedPicker picker){
        this.picker=picker;SERVICES.add(this);executor=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"seed-eta-probe");t.setDaemon(true);t.setPriority(Thread.MIN_PRIORITY);return t;});
    }
    public synchronized void cancel(){generation++;if(future!=null)future.cancel(true);future=null;selected=null;}
    public static void worldTick(boolean outside){if(!outside)for(SeedEstimateService s:SERVICES)s.cancel();}
    public synchronized Future<?> request(FilterSet filter){
        if(filter==null||!BackgroundVerifier.gate.getAsBoolean()||picker.searching())return null;
        if(filter.fingerprint.equals(selected))return future;cancel();selected=filter.fingerprint;long token=generation;
        future=executor.submit(()->{
            SeedDimension[] dims=filter.mode.equals("split")?SeedDimension.values():new SeedDimension[]{null};
            long started=System.nanoTime(),root=ThreadLocalRandom.current().nextLong();
            int[] n=new int[dims.length],found=new int[dims.length];long[] elapsed=new long[dims.length];
            boolean[] needed=new boolean[dims.length];
            for(int i=0;i<dims.length;i++)needed[i]=picker.statistics.sample(filter,dims[i]).examined<200;
            int total=0;
            try{
                while(total<2000&&System.nanoTime()-started<3_000_000_000L&&allowed(token)){
                    boolean any=false;
                    for(int i=0;i<dims.length&&total<2000&&System.nanoTime()-started<3_000_000_000L&&allowed(token);i++){
                        if(!needed[i])continue;any=true;long t=System.nanoTime();
                        long seed=SearchEngine.seedAt(root,total);EvaluationContext c=new EvaluationContext(SeedValues.single(seed));JsonObject m=new JsonObject();
                        Decision decision=filter.evaluate(c,1,dims[i],m);if(decision!=Decision.FAIL)decision=filter.evaluate(c,2,dims[i],m);
                        if(decision!=Decision.FAIL)found[i]++;n[i]++;total++;elapsed[i]+=System.nanoTime()-t;
                    }
                    if(!any)break;
                }
            }finally{
                for(int i=0;i<dims.length;i++)if(n[i]>0)picker.statistics.searched(filter,dims[i],n[i],found[i],elapsed[i],1);
                picker.statistics.flush();
            }
        });
        return future;
    }
    private boolean allowed(long token){return token==generation&&!Thread.currentThread().isInterrupted()&&BackgroundVerifier.gate.getAsBoolean()&&!picker.searching();}
    public SeedEta estimate(FilterSet f,SeedDimension d,int threads,int[] available){
        SeedStatistics.Sample s=picker.statistics.sample(f,d);
        return SeedEta.calculate(s.examined,s.candidates,s.checked,s.passed,s.verifyNanos,s.rate(threads),available[1],available[0]>0);
    }
    public String text(FilterSet f,int threads){return text(f,threads,true);}
    public String text(FilterSet f,int threads,boolean idle){
        if(f==null)return "-";if(idle)request(f);String k=f.fingerprint+":"+threads;long now=System.nanoTime();
        if(k.equals(cachedKey)&&now-cachedAt<500_000_000L)return cachedText;
        cachedAt=now;cachedKey=k;
        try{
            if(!f.mode.equals("split"))return cachedText=estimate(f,null,threads,picker.provider.available(f,null)).text();
            // Each estimate is the remaining wait from current statistics/queue state.
            // Ready dimensions yield zero; the missing dimensions run sequentially.
            SeedEta total=null;
            for(SeedDimension d:SeedDimension.values()){
                SeedEta e=estimate(f,d,threads,picker.provider.available(f,d));total=total==null?e:SeedEta.plus(total,e);
                cachedDimensions[d.ordinal()]=e.text();
            }
            return cachedText=total.text();
        }catch(Exception e){Arrays.fill(cachedDimensions,"-");return cachedText="-";}
    }
}
