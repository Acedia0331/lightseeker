package dev.acedia.mcsrpractice.record;

import dev.acedia.mcsrpractice.McsrPracticeClient;
import net.fabricmc.loader.api.FabricLoader;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Properties;

/** 記録の読み書き(.minecraft/mcsrpractice/runs/) */
public final class RunStore {
    private RunStore() {
    }

    /** 記録を始めたときのワールドのシードの記録(WorldSeeds。バニラのワールドには無い) */
    public static final String SEEDS_FILE = "seeds.json";

    public static Path root() {
        return FabricLoader.getInstance().getGameDir().resolve("mcsrpractice").resolve("runs");
    }

    public static Path dir(String id) {
        return root().resolve(id);
    }

    public static void writeSummary(Run r) {
        Properties p = new Properties();
        p.setProperty("id", r.id);
        p.setProperty("seed", String.valueOf(r.seed));
        p.setProperty("level", r.level);
        p.setProperty("runner", r.runner);
        if (r.imported) {
            p.setProperty("imported", "true");
        }
        if (r.fresh != null) {
            p.setProperty("fresh", String.valueOf(r.fresh));
        }
        if (r.world != null && !r.world.isEmpty()) {
            p.setProperty("world", r.world);
            p.setProperty("worldTime", String.valueOf(r.worldTime));
        }
        p.setProperty("startMs", String.valueOf(r.startMs));
        p.setProperty("endMs", String.valueOf(r.endMs));
        p.setProperty("ticks", String.valueOf(r.ticks));
        for (Map.Entry<String, Integer> e : r.splits.entrySet()) {
            p.setProperty("split." + e.getKey(), String.valueOf(e.getValue()));
        }
        try {
            Files.createDirectories(dir(r.id));
            try (OutputStream out = Files.newOutputStream(dir(r.id).resolve("run.properties"))) {
                p.store(out, "lightseeker run");
            }
        } catch (Exception e) {
            McsrPracticeClient.LOGGER.warn("Failed to write run summary", e);
        }
    }

    /** 概要だけ読む(track / events は空) */
    public static Run readSummary(Path d) {
        Path f = d.resolve("run.properties");
        if (!Files.exists(f)) {
            return null;
        }
        Properties p = new Properties();
        try (InputStream in = Files.newInputStream(f)) {
            p.load(in);
        } catch (Exception e) {
            return null;
        }
        Run r = new Run();
        r.id = p.getProperty("id", d.getFileName().toString());
        r.seed = parseLong(p.getProperty("seed"));
        r.level = p.getProperty("level", "");
        r.runner = p.getProperty("runner", "");
        r.imported = Boolean.parseBoolean(p.getProperty("imported", "false"));
        String fresh = p.getProperty("fresh");
        r.fresh = fresh == null ? null : Boolean.valueOf(fresh);
        r.world = p.getProperty("world", "");
        r.worldTime = p.containsKey("worldTime") ? parseLong(p.getProperty("worldTime")) : -1;
        r.startMs = parseLong(p.getProperty("startMs"));
        r.endMs = parseLong(p.getProperty("endMs"));
        r.ticks = (int) parseLong(p.getProperty("ticks"));
        List<Map.Entry<String, Integer>> sp = new ArrayList<>();
        for (String k : p.stringPropertyNames()) {
            if (k.startsWith("split.")) {
                sp.add(new java.util.AbstractMap.SimpleEntry<>(k.substring(6), (int) parseLong(p.getProperty(k))));
            }
        }
        sp.sort((a, b) -> Integer.compare(a.getValue(), b.getValue()));
        for (Map.Entry<String, Integer> e : sp) {
            r.splits.put(e.getKey(), e.getValue());
        }
        return r;
    }

    /** 全試行の概要(新しい順) */
    public static List<Run> list() {
        List<Run> out = new ArrayList<>();
        Path root = root();
        if (!Files.isDirectory(root)) {
            return out;
        }
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(root)) {
            for (Path d : ds) {
                if (Files.isDirectory(d)) {
                    Run r = readSummary(d);
                    if (r != null) {
                        out.add(r);
                    }
                }
            }
        } catch (Exception e) {
            McsrPracticeClient.LOGGER.warn("Failed to list runs", e);
        }
        out.sort((a, b) -> Long.compare(b.startMs, a.startMs));
        return out;
    }

    public static void loadTrack(Run r) {
        List<Run.Sample> t = new ArrayList<>();
        Path f = dir(r.id).resolve("track.csv");
        if (Files.exists(f)) {
            try (BufferedReader br = Files.newBufferedReader(f, StandardCharsets.UTF_8)) {
                String line;
                while ((line = br.readLine()) != null) {
                    if (line.isEmpty() || line.charAt(0) == 't') {
                        continue; // 見出し
                    }
                    String[] s = line.split(",");
                    if (s.length < 8) {
                        continue;
                    }
                    try {
                        t.add(new Run.Sample(Integer.parseInt(s[0]), Integer.parseInt(s[1]),
                                Double.parseDouble(s[2]), Double.parseDouble(s[3]), Double.parseDouble(s[4]),
                                Float.parseFloat(s[5]), Float.parseFloat(s[6]), Integer.parseInt(s[7])));
                    } catch (NumberFormatException ignored) {
                        // 壊れた行(書き込み途中で終了した場合など)
                    }
                }
            } catch (Exception e) {
                McsrPracticeClient.LOGGER.warn("Failed to read track", e);
            }
        }
        r.track = t;
    }

    public static void loadEvents(Run r) {
        List<Run.Event> ev = new ArrayList<>();
        Path f = dir(r.id).resolve("events.csv");
        if (Files.exists(f)) {
            try (BufferedReader br = Files.newBufferedReader(f, StandardCharsets.UTF_8)) {
                String line;
                while ((line = br.readLine()) != null) {
                    if (line.isEmpty() || line.charAt(0) == 't') {
                        continue;
                    }
                    String[] s = line.split(",", -1);
                    if (s.length < 6) {
                        continue;
                    }
                    try {
                        ev.add(new Run.Event(Integer.parseInt(s[0]), Long.parseLong(s[1]), s[2], s[3], s[4], s[5]));
                    } catch (NumberFormatException ignored) {
                        // 壊れた行
                    }
                }
            } catch (Exception e) {
                McsrPracticeClient.LOGGER.warn("Failed to read events", e);
            }
        }
        r.events = ev;
    }

    private static long parseLong(String s) {
        try {
            return s == null ? 0L : Long.parseLong(s.trim());
        } catch (NumberFormatException e) {
            return 0L;
        }
    }
}
