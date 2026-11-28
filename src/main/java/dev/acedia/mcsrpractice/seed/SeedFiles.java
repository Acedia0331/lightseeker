package dev.acedia.mcsrpractice.seed;

import dev.acedia.mcsrpractice.Lang;
import com.google.gson.*;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;

/** 途中書き込みで設定・探索カーソルを壊さないため、一時ファイルを置換する。 */
public final class SeedFiles {
    public static final Gson JSON = new GsonBuilder().disableHtmlEscaping().create();

    public static JsonObject copy(JsonObject j) {
        return new JsonParser().parse(j.toString()).getAsJsonObject();
    }

    public static JsonObject read(Path p) throws IOException {
        try (Reader r = Files.newBufferedReader(p, StandardCharsets.UTF_8)) {
            return new JsonParser().parse(r).getAsJsonObject();
        }
    }

    public static void atomic(Path p, JsonObject j) throws IOException {
        Files.createDirectories(p.toAbsolutePath().getParent());
        Path tmp = p.resolveSibling(p.getFileName() + ".tmp");
        Files.write(tmp, JSON.toJson(j).getBytes(StandardCharsets.UTF_8));
        try {
            Files.move(tmp, p, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(tmp, p, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    public static String id(String s) {
        if (!s.matches("[A-Za-z0-9_-]{1,80}"))
            throw new IllegalArgumentException(Lang.t("条件セットIDは英数字・_・- (1〜80文字): %s", s));
        return s;
    }

    public static String hash(JsonObject j) {
        try {
            byte[] b =
                    MessageDigest.getInstance("SHA-256")
                            .digest(JSON.toJson(j).getBytes(StandardCharsets.UTF_8));
            StringBuilder s = new StringBuilder();
            for (byte v : b) s.append(String.format("%02x", v & 255));
            return s.toString();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private SeedFiles() {}
}
