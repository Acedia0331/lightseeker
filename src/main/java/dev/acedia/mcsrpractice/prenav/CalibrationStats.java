package dev.acedia.mcsrpractice.prenav;

import com.google.gson.*;
import java.util.*;

/** Repeat-level summaries. Frames are never treated as independent repetitions. */
public final class CalibrationStats {
    public static JsonObject describe(List<Double> values) {
        if(values.isEmpty())throw new IllegalArgumentException("No measurements");
        double mean=0,min=Double.POSITIVE_INFINITY,max=Double.NEGATIVE_INFINITY;
        for(double v:values){if(!Double.isFinite(v))throw new IllegalArgumentException("Non-finite sample");mean+=v;min=Math.min(min,v);max=Math.max(max,v);}
        mean/=values.size();double ss=0;for(double v:values)ss+=(v-mean)*(v-mean);
        double sd=values.size()>1?Math.sqrt(ss/(values.size()-1)):0;
        JsonObject o=new JsonObject();o.addProperty("mean",mean);o.addProperty("min",min);o.addProperty("max",max);o.addProperty("sd",sd);o.addProperty("repetitions",values.size());return o;
    }
    public static JsonArray summarize(JsonArray rows) {
        Map<String,List<JsonObject>> groups=new LinkedHashMap<>();
        for(JsonElement e:rows){JsonObject r=e.getAsJsonObject();String key=r.get("id").getAsString()+":"+r.get("mode").getAsInt();groups.computeIfAbsent(key,k->new ArrayList<>()).add(r);}
        JsonArray result=new JsonArray();
        for(List<JsonObject> group:groups.values()){
            JsonObject first=group.get(0),s=new JsonObject();s.add("id",first.get("id"));s.add("label",first.get("label"));s.add("mode",first.get("mode"));s.add("mode_name",first.get("mode_name"));
            for(String metric:new String[]{"B","U","S","parent_us","B_us","fps"}){List<Double> vs=new ArrayList<>();for(JsonObject r:group)vs.add(r.get(metric).getAsDouble());s.add(metric,describe(vs));}
            result.add(s);
        }
        return result;
    }
    private CalibrationStats(){}
}
