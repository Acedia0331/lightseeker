package dev.acedia.mcsrpractice.seed.search;

import com.google.gson.*;
import dev.acedia.mcsrpractice.seed.*;
import java.nio.file.*;
import java.util.*;

/** プール/チェックポイントとは独立した追加の統計ファイル。指紋・次元・実測スレッド数を混ぜない。 */
public final class SeedStatistics {
    public static final class Sample {
        public long examined,candidates,checked,passed,verifyNanos;
        public final Map<Integer,long[]> rates=new HashMap<>();
        public double rate(int threads){long[] r=rates.get(threads);return r==null||r[1]<=0?0:r[0]/(r[1]/1e9);}
    }
    private final Path file;private final Map<String,Sample> rows=new HashMap<>();private volatile String error;private boolean invalidLoad;
    public SeedStatistics(Path directory){
        file=directory.resolve("timing-v1.json");
        if(Files.exists(file))try{
            JsonObject j=SeedFiles.read(file);if(j.get("schema").getAsInt()!=1)throw new IllegalArgumentException("未対応の統計形式");
            for(Map.Entry<String,JsonElement> entry:j.getAsJsonObject("records").entrySet()){
                JsonObject x=entry.getValue().getAsJsonObject();Sample s=new Sample();s.examined=x.get("examined").getAsLong();s.candidates=x.get("candidates").getAsLong();
                s.checked=x.get("checked").getAsLong();s.passed=x.get("passed").getAsLong();s.verifyNanos=x.get("verify_ns").getAsLong();
                if(s.examined<0||s.candidates<0||s.candidates>s.examined||s.checked<0||s.passed<0||s.passed>s.checked||s.verifyNanos<0)throw new IllegalArgumentException("不正な統計");
                for(Map.Entry<String,JsonElement> e:x.getAsJsonObject("rates").entrySet()){
                    JsonArray a=e.getValue().getAsJsonArray();int threads=Integer.parseInt(e.getKey());long count=a.get(0).getAsLong(),ns=a.get(1).getAsLong();
                    if(threads<1||threads>64||count<0||ns<0)throw new IllegalArgumentException("不正な速度");s.rates.put(threads,new long[]{count,ns});}
                rows.put(entry.getKey(),s);
            }
        }catch(Exception e){rows.clear();error=e.toString();invalidLoad=true;}
    }
    private static String key(FilterSet f,SeedDimension d){return f.fingerprint+":"+(d==null?"single":d.id);}
    private Sample row(FilterSet f,SeedDimension d){return rows.computeIfAbsent(key(f,d),k->new Sample());}
    public synchronized Sample sample(FilterSet f,SeedDimension d){
        Sample s=row(f,d),out=new Sample();out.examined=s.examined;out.candidates=s.candidates;out.checked=s.checked;out.passed=s.passed;out.verifyNanos=s.verifyNanos;
        for(Map.Entry<Integer,long[]> e:s.rates.entrySet())out.rates.put(e.getKey(),e.getValue().clone());return out;
    }
    public synchronized void searched(FilterSet f,SeedDimension d,long n,long candidates,long elapsedNanos,int threads){
        if(n<0||candidates<0||candidates>n||elapsedNanos<0||threads<1||threads>64)throw new IllegalArgumentException("計測値の範囲外");
        Sample s=row(f,d);s.examined+=n;s.candidates+=candidates;long[] rate=s.rates.computeIfAbsent(threads,k->new long[2]);rate[0]+=n;rate[1]+=elapsedNanos;
    }
    public synchronized void verified(FilterSet f,SeedDimension d,boolean passed,long ns){
        if(ns<0)throw new IllegalArgumentException("負の時間");Sample s=row(f,d);s.checked++;if(passed)s.passed++;s.verifyNanos+=ns;flush();
    }
    public synchronized void flush(){
        try{
            if(invalidLoad&&Files.exists(file)){
                Path backup=file.resolveSibling("timing-invalid-"+System.currentTimeMillis()+".json");Files.copy(file,backup);invalidLoad=false;
            }
            JsonObject all=new JsonObject();
            for(Map.Entry<String,Sample> e:rows.entrySet()){
                Sample s=e.getValue();JsonObject x=new JsonObject();x.addProperty("examined",s.examined);x.addProperty("candidates",s.candidates);x.addProperty("checked",s.checked);x.addProperty("passed",s.passed);x.addProperty("verify_ns",s.verifyNanos);
                JsonObject rates=new JsonObject();for(Map.Entry<Integer,long[]> r:s.rates.entrySet())rates.add(Integer.toString(r.getKey()),SeedFiles.JSON.toJsonTree(r.getValue()));x.add("rates",rates);all.add(e.getKey(),x);
            }
            JsonObject j=new JsonObject();j.addProperty("schema",1);j.add("records",all);SeedFiles.atomic(file,j);error=null;
        }catch(Exception e){error=e.toString();}
    }
    public String error(){return error;}
}
