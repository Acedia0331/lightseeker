package dev.acedia.mcsrpractice.seed.search;

import com.google.gson.*;

import dev.acedia.mcsrpractice.seed.*;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** JSONLの追記・除外・測定値更新を直列化する。途中の一行だけは回復可能。 */
public final class SeedPool {
    public final Path file;
    private final String fingerprint;
    private final LinkedHashMap<Long, JsonObject> rows = new LinkedHashMap<>();

    public SeedPool(Path file, String fingerprint) throws IOException {
        this.file = file;
        this.fingerprint = fingerprint;
        if (Files.exists(file)) {
            List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
            for (int i = 0; i < lines.size(); i++) {
                String line = lines.get(i).trim();
                if (line.isEmpty()) continue;
                try {
                    JsonObject row = new JsonParser().parse(line).getAsJsonObject();
                    if (fingerprint.equals(row.get("filter_hash").getAsString())) {
                        if (row.get("ready").getAsBoolean()
                                && !(row.has("verified") && row.get("verified").getAsBoolean()))
                            row.addProperty("ready", false);
                        rows.put(row.get("seed").getAsLong(), row);
                    }
                } catch (RuntimeException e) {
                    if (i < lines.size() - 1) throw new IOException("プールの途中の破損行: " + (i + 1), e);
                }
            }
            rewrite();
        }
    }

    public synchronized void add(long seed, JsonObject metrics, boolean ready, boolean verified)
            throws IOException {
        if (rows.containsKey(seed)) return;
        JsonObject row = new JsonObject();
        row.addProperty("schema", 1);
        row.addProperty("seed", Long.toString(seed));
        row.addProperty("filter_hash", fingerprint);
        row.addProperty("ready", ready);
        row.addProperty("verified", verified);
        row.add("measured", metrics);
        Files.createDirectories(file.getParent());
        try (BufferedWriter w =
                Files.newBufferedWriter(
                        file,
                        StandardCharsets.UTF_8,
                        StandardOpenOption.CREATE,
                        StandardOpenOption.APPEND)) {
            w.write(SeedFiles.JSON.toJson(row));
            w.newLine();
        }
        rows.put(seed, row);
    }

    public synchronized List<JsonObject> list() {
        List<JsonObject> result = new ArrayList<>();
        for (JsonObject row : rows.values()) result.add(SeedFiles.copy(row));
        return result;
    }

    public synchronized void confirm(long seed, JsonObject m) throws IOException {
        JsonObject row = rows.get(seed);
        if (row == null) return;
        row.addProperty("ready", true);
        row.addProperty("verified", true);
        row.add("measured", m);
        rewrite();
    }

    public synchronized void remove(long seed) throws IOException {
        if (rows.remove(seed) != null) rewrite();
    }

    private void rewrite() throws IOException {
        Files.createDirectories(file.getParent());
        Path temp = file.resolveSibling(file.getFileName() + ".rewrite");
        try (BufferedWriter w = Files.newBufferedWriter(temp, StandardCharsets.UTF_8)) {
            for (JsonObject row : rows.values()) {
                w.write(SeedFiles.JSON.toJson(row));
                w.newLine();
            }
        }
        try {
            Files.move(
                    temp,
                    file,
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    public synchronized int size() {
        return rows.size();
    }
}
