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
    /** 1件でも測れた、一番新しい結果(途中で止めたものも。測定した直後の表示と同じ) */
    static JsonObject latest() {
        if(!Files.isDirectory(root()))return null;
        try(Stream<Path> dirs=Files.list(root())){
            List<Path> candidates=new ArrayList<>();dirs.filter(Files::isDirectory).forEach(p->candidates.add(p.resolve("results.json")));candidates.sort(Comparator.comparing(Path::toString).reversed());
            // 読めない results.json(手で直した・書き込みが途中で止まった)は飛ばして、その前の結果を使う
            for(Path p:candidates)if(Files.isRegularFile(p)){try{JsonObject r=new JsonParser().parse(new String(Files.readAllBytes(p),StandardCharsets.UTF_8)).getAsJsonObject();if(PrenavResults.measuredCases(r)>0)return r;}catch(Exception e){dev.acedia.mcsrpractice.McsrPracticeClient.LOGGER.warn("Prenav previous result: "+p,e);}}
        }catch(Exception e){dev.acedia.mcsrpractice.McsrPracticeClient.LOGGER.warn("Prenav previous result",e);}return null;
    }
    static void save(Path directory,JsonObject report)throws IOException {
        Files.createDirectories(directory);
        String json=GSON.toJson(report);Path temporary=directory.resolve("results.json.tmp");Files.write(temporary,json.getBytes(StandardCharsets.UTF_8));Files.move(temporary,directory.resolve("results.json"),StandardCopyOption.REPLACE_EXISTING);
        Files.write(directory.resolve("report.csv"),csv(report).getBytes(StandardCharsets.UTF_8));
        writeHtml(directory,report);
    }

    static void writeHtml(Path directory, JsonObject report) throws IOException {
        Files.write(directory.resolve("report.html"), html(report).getBytes(StandardCharsets.UTF_8));
    }

    /** 表のデータ。行はゲーム内と同じ順(画面の状態 → 配置) */
    static String csv(JsonObject report) {
        StringBuilder out = new StringBuilder("layout,mode,B_mean,B_min,B_max,U_mean,U_min,U_max,S_mean,repetitions\n");
        for (int m = 0; m < 4; m++) {
            for (PrenavResults.Line line : PrenavResults.lines(report, m)) {
                out.append(line.id).append(',').append(CalibrationCase.modeLabel(m));
                for (double[] v : new double[][]{line.b, line.u}) {
                    out.append(',').append(v[0]).append(',').append(v[1]).append(',').append(v[2]);
                }
                out.append(',').append(line.b[0] + line.u[0]).append(',').append(line.rounds).append('\n');
            }
        }
        return out.toString();
    }

    private static final String STYLE = "body{font:15px system-ui,sans-serif;margin:32px auto;max-width:960px;padding:0 24px;background:#111418;color:#e8eaed}"
            + "h1{margin:0 0 8px}p{margin:4px 0;color:#9aa3ae}.note{margin:16px 0;color:#e8eaed}"
            + "nav{display:flex;flex-wrap:wrap;align-items:center;gap:8px;margin:24px 0 16px}nav span{color:#9aa3ae}"
            + "button{font:inherit;padding:6px 14px;border:1px solid #2a3038;border-radius:6px;background:#171b21;color:#9aa3ae;cursor:pointer}"
            + "button[aria-pressed=true]{border-color:#3fc8d8;color:#e8eaed}"
            + "table{border-collapse:collapse;width:100%}th,td{padding:6px 12px;text-align:left;border-bottom:1px solid #2a3038;font-variant-numeric:tabular-nums}"
            + "thead th{color:#9aa3ae;font-weight:normal}tbody th{padding-top:20px;color:#3fc8d8;font-weight:normal}"
            + "td:first-child{padding-left:28px}small{margin-left:10px;color:#6b7480;font-size:inherit}";

    /** 結果の表。並びはゲーム内と同じ: 画面の状態を選ぶ → スポナーごとの見出し → 配置 */
    static String html(JsonObject report) {
        String title = text("prenav基準値");
        boolean ranges = PrenavResults.rounds(PrenavResults.allLines(report)) > 1;
        StringBuilder out = new StringBuilder("<!doctype html><html lang=").append(Lang.japanese() ? "ja" : "en")
                .append("><meta charset=utf-8><meta name=viewport content='width=device-width,initial-scale=1'><title>").append(title)
                .append("</title><style>").append(STYLE).append("</style><h1>").append(title).append("</h1>")
                .append("<p>").append(escape(PrenavResults.environment(report))).append("</p>")
                .append("<p>").append(escape(PrenavResults.measured(report))).append("</p>")
                .append("<p class=note>").append(text(ranges ? "円グラフの割合(%)の平均です。薄い数字は最小〜最大です。" : "円グラフの割合(%)です。"))
                .append("<br>").append(text("計測用のワールドでの測定値のため、実際の要塞では値が変わります。")).append("</p>")
                .append("<nav><span>").append(text("画面の状態")).append("</span>");
        for (int m = 0; m < 4; m++) {
            out.append("<button aria-pressed=").append(m == 0).append('>').append(text(CalibrationCase.modeLabel(m))).append("</button>");
        }
        out.append("</nav>");
        for (int m = 0; m < 4; m++) {
            out.append("<table").append(m == 0 ? "" : " hidden").append("><thead><tr><th></th><th>blockentities</th><th>unspecified</th><th>")
                    .append(text("合計")).append("</th></tr></thead><tbody>");
            String group = null;
            for (PrenavResults.Line line : PrenavResults.lines(report, m)) {
                if (!line.group.equals(group)) {
                    group = line.group;
                    out.append("<tr><th colspan=4>").append(text(group)).append("</th></tr>");
                }
                out.append("<tr><td>").append(text(line.item)).append("</td>").append(cell(line.b, line.rounds)).append(cell(line.u, line.rounds))
                        .append("<td>").append(Lang.f1(line.b[0] + line.u[0])).append("</td></tr>");
            }
            out.append("</tbody></table>");
        }
        return out.append("<script>const b=[...document.querySelectorAll('button')],t=document.querySelectorAll('table');"
                + "b.forEach((e,i)=>e.onclick=()=>{b.forEach((x,j)=>x.setAttribute('aria-pressed',i===j));t.forEach((x,j)=>x.hidden=i!==j);});</script></html>").toString();
    }

    private static String cell(double[] v, int rounds) {
        return "<td>" + Lang.f1(v[0]) + (rounds < 2 ? "" : "<small>" + PrenavResults.range(v[1], v[2]) + "</small>") + "</td>";
    }

    private static String text(String s) {
        return escape(Lang.t(s));
    }

    static void frames(Path directory,String name,JsonArray data)throws IOException {
        Path path=directory.resolve("frames");Files.createDirectories(path);
        try(Writer w=new OutputStreamWriter(new GZIPOutputStream(Files.newOutputStream(path.resolve(name+".json.gz"))),StandardCharsets.UTF_8)){GSON.toJson(data,w);}
    }
    private static String escape(String s){return s.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;").replace("\"","&quot;").replace("'","&#39;");}
}
