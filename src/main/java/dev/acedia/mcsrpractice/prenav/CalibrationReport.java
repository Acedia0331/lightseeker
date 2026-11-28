package dev.acedia.mcsrpractice.prenav;

import dev.acedia.mcsrpractice.Lang;
import com.google.gson.*;
import net.minecraft.client.MinecraftClient;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.io.*;
import java.util.*;
import java.util.stream.Stream;
import java.util.zip.GZIPOutputStream;

final class CalibrationReport {
    static final Gson GSON=new GsonBuilder().setPrettyPrinting().create();
    static Path root(){return MinecraftClient.getInstance().runDirectory.toPath().resolve("config/mcsrpractice/prenav");}
    static JsonObject latest() {
        if(!Files.isDirectory(root()))return null;
        try(Stream<Path> dirs=Files.list(root())){
            List<Path> candidates=new ArrayList<>();dirs.filter(Files::isDirectory).forEach(p->candidates.add(p.resolve("results.json")));candidates.sort(Comparator.comparing(Path::toString).reversed());
            // 読めない results.json(手で直した・書き込みが途中で止まった)は飛ばして、その前の結果を使う
            for(Path p:candidates)if(Files.isRegularFile(p)){try{JsonObject r=new JsonParser().parse(new String(Files.readAllBytes(p),StandardCharsets.UTF_8)).getAsJsonObject();if(r.has("status") && r.get("status").getAsString().equals("completed"))return r;}catch(Exception e){dev.acedia.mcsrpractice.McsrPracticeClient.LOGGER.warn("Prenav previous result: "+p,e);}}
        }catch(Exception e){dev.acedia.mcsrpractice.McsrPracticeClient.LOGGER.warn("Prenav previous result",e);}return null;
    }
    static void save(Path directory,JsonObject report,JsonObject previous)throws IOException {
        Files.createDirectories(directory);
        String json=GSON.toJson(report);Path temporary=directory.resolve("results.json.tmp");Files.write(temporary,json.getBytes(StandardCharsets.UTF_8));Files.move(temporary,directory.resolve("results.json"),StandardCopyOption.REPLACE_EXISTING);
        StringBuilder csv=new StringBuilder("layout,mode,B_mean,B_min,B_max,U_mean,U_min,U_max,S_mean,repetitions\n");
        String title=escape(Lang.t("prenav基準値の測定結果"));
        StringBuilder html=new StringBuilder("<!doctype html><html lang="+(Lang.japanese()?"ja":"en")+"><meta charset=utf-8><meta name=viewport content='width=device-width,initial-scale=1'><title>"+title+"</title><style>body{font:15px system-ui;margin:24px;background:#111418;color:#e8eaed}table{border-collapse:collapse;width:100%;margin:20px 0}th,td{border:1px solid #39404a;padding:8px;text-align:left}th{background:#1d252d}input,select{padding:8px;background:#1d252d;color:#e8eaed}small{color:#a8b3bd}</style><h1>"+title+"</h1>");
        String inc=PrenavResults.incomplete(report);html.append("<p>").append(escape(PrenavResults.measuredAt(report)+(inc==null?"":"  "+inc))).append("</p><p>").append(escape(Lang.t("F3 の円グラフ(Shift+F3)の値。単位は %。3回測った平均と、3回のうち一番小さい〜一番大きい値。"))).append("</p><p>").append(escape(Lang.t("平らなワールドで測った値なので、実際の要塞では壁・チェスト・mob で変わる。測っている間は Practice の表示を止めている。"))).append("</p>");
        if(previous!=null){boolean same=report.get("environment").equals(previous.get("environment"));html.append("<p>").append(escape(Lang.t("前回との比較: %s", Lang.t(same?"前回と同じ設定で測った":"前回と設定かPCが違うので、差は出していない")))).append("</p>");}
        html.append("<input id=q placeholder='").append(escape(Lang.t("配置の名前で絞り込む"))).append("'> <select id=mode><option value=''>").append(escape(Lang.t("画面の状態: 全部"))).append("</option>");
        for(int i=0;i<4;i++)html.append("<option>").append(escape(Lang.t(CalibrationCase.modeLabel(i)))).append("</option>");
        html.append("</select><table><thead><tr><th>").append(escape(Lang.t("置いたもの"))).append("</th><th>").append(escape(Lang.t("画面の状態"))).append("</th><th>")
                .append(escape(Lang.t("blockentities 平均 [最小–最大]"))).append("</th><th>").append(escape(Lang.t("unspecified 平均 [最小–最大]"))).append("</th><th>")
                .append(escape(Lang.t("2つの合計"))).append("</th><th>").append(escape(Lang.t("回数"))).append("</th><th>").append(escape(Lang.t("前回との blockentities の差"))).append("</th></tr></thead><tbody>");
        for(JsonElement e:report.getAsJsonArray("summary")){
            JsonObject r=e.getAsJsonObject();String name=labelOf(r.get("id").getAsString(),r.get("label").getAsString()),mode=CalibrationCase.modeLabel(r.get("mode").getAsInt());
            csv.append(r.get("id").getAsString()).append(',').append(mode);
            for(String k:new String[]{"B","U"})for(String v:new String[]{"mean","min","max"})csv.append(',').append(r.getAsJsonObject(k).get(v).getAsDouble());
            csv.append(',').append(r.getAsJsonObject("S").get("mean")).append(',').append(r.getAsJsonObject("B").get("repetitions")).append('\n');
            String delta="—";
            if(previous!=null && report.get("environment").equals(previous.get("environment")))for(JsonElement old:previous.getAsJsonArray("summary")){JsonObject p=old.getAsJsonObject();if(p.get("id").equals(r.get("id")) && p.get("mode").equals(r.get("mode")))delta=String.format(Locale.ROOT,"%+.2f pp",r.getAsJsonObject("B").get("mean").getAsDouble()-p.getAsJsonObject("B").get("mean").getAsDouble());}
            String shownMode=Lang.t(mode);
            html.append("<tr data-mode='").append(escape(shownMode)).append("'><td>").append(escape(Lang.t(name))).append("</td><td>").append(escape(shownMode)).append("</td><td>").append(format(r,"B")).append("</td><td>").append(format(r,"U")).append("</td><td>").append(String.format(Locale.ROOT,"%.2f",r.getAsJsonObject("S").get("mean").getAsDouble())).append("</td><td>").append(r.getAsJsonObject("B").get("repetitions").getAsInt()).append("</td><td>").append(delta).append("</td></tr>");
        }
        html.append("</tbody></table><h2>").append(escape(Lang.t("測った環境"))).append("</h2><pre>").append(escape(GSON.toJson(report.get("environment")))).append("</pre><script>const q=document.getElementById('q'),m=document.getElementById('mode');function filter(){for(const r of document.querySelectorAll('tbody tr'))r.hidden=!(r.textContent.toLowerCase().includes(q.value.toLowerCase())&&(!m.value||r.dataset.mode===m.value));}q.oninput=filter;m.onchange=filter;</script></html>");
        Files.write(directory.resolve("report.csv"),csv.toString().getBytes(StandardCharsets.UTF_8));Files.write(directory.resolve("report.html"),html.toString().getBytes(StandardCharsets.UTF_8));
    }
    static void frames(Path directory,String name,JsonArray data)throws IOException {
        Path path=directory.resolve("frames");Files.createDirectories(path);
        try(Writer w=new OutputStreamWriter(new GZIPOutputStream(Files.newOutputStream(path.resolve(name+".json.gz"))),StandardCharsets.UTF_8)){GSON.toJson(data,w);}
    }
    static String format(JsonObject r,String metric){JsonObject v=r.getAsJsonObject(metric);return String.format(Locale.ROOT,"%.2f [%.2f–%.2f]",v.get("mean").getAsDouble(),v.get("min").getAsDouble(),v.get("max").getAsDouble());}
    /** 今の名前(古い結果も同じ名前で出す) */
    private static String labelOf(String id,String fallback){for(CalibrationCase c:CalibrationCase.all())if(c.id.equals(id))return c.label;return fallback;}
    private static String escape(String s){return s.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;").replace("\"","&quot;").replace("'","&#39;");}
}
