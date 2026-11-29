package dev.acedia.mcsrpractice;

import net.minecraft.client.MinecraftClient;
import net.minecraft.util.Language;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 画面に出す文の翻訳。
 *
 * <pre>
 * - 日本語の文そのものをキーにする(gettext と同じ形)。コードには今まで通り日本語で書く
 * - ゲームの言語が日本語のときは、そのまま出す
 * - それ以外の言語では lang/en_us.json などを引く({"日本語の文": "訳"})。無ければ日本語のまま出す
 * - 数を入れる文は %s で書き、t("残り%s秒", n) のように渡す(このときは % を %% と書く)。
 *   %d・%.1f は使わない(ゲームが訳の %d・%.1f を %s に書き換えるため。小数は f1 などで先に文字にする)
 * - 頭の空白・色コード(§x)と、後ろの空白は外して引き、付け直す
 * - 丸ごと無い文は、空行(\n\n)で区切った段落ごとに引く(説明文をつなげて作ったときのため)
 * - 日本語以外で訳が無かった文は、ゲームのフォルダの mcsrpractice-lang-missing.txt に書き出す(訳す文の一覧)
 * - 訳さないもの: 開発用の検証ツール・計測・ログ、結果の CSV、作るワールドの名前
 * </pre>
 */
public final class Lang {
    private Lang() {
    }

    private static final Pattern EDGE = Pattern.compile("^((?:\\s|§.)*)(.*?)(\\s*)$", Pattern.DOTALL);
    private static final Pattern JAPANESE = Pattern.compile("[\\u3040-\\u30ff\\u4e00-\\u9fff]");

    /** 訳した文(args があれば %s に入れる) */
    public static String t(String src, Object... args) {
        if (src == null) {
            return null;
        }
        String s = japanese() ? src : lookup(src);
        if (args.length == 0) {
            return s;
        }
        try {
            return String.format(Locale.ROOT, s, args);
        } catch (RuntimeException e) {
            return s;
        }
    }

    /** 並びをまとめて訳す */
    public static String[] t(String[] src) {
        if (src == null) {
            return null;
        }
        String[] out = new String[src.length];
        for (int i = 0; i < src.length; i++) {
            out[i] = t(src[i]);
        }
        return out;
    }

    /** 小数1桁の文字(パターンに %.1f を書かないため) */
    public static String f1(double v) {
        return String.format(Locale.ROOT, "%.1f", v);
    }

    /** ゲームの言語が日本語か(ゲームの外 = テストのときも日本語) */
    public static boolean japanese() {
        try {
            // 設定の「言語」で選んでいれば、ゲームの言語より優先
            String forced = dev.acedia.mcsrpractice.config.PracticeConfig.modLanguage;
            if ("ja_jp".equals(forced)) {
                return true;
            }
            if ("en_us".equals(forced)) {
                return false;
            }
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc == null || mc.getLanguageManager() == null || mc.getLanguageManager().getLanguage() == null) {
                return true;
            }
            return mc.getLanguageManager().getLanguage().getCode().startsWith("ja");
        } catch (Throwable e) {
            return true;
        }
    }

    private static String lookup(String src) {
        if (src.isEmpty() || !JAPANESE.matcher(src).find()) {
            return src;
        }
        Matcher m = EDGE.matcher(src);
        if (!m.matches()) {
            return src;
        }
        String core = m.group(2);
        String hit = find(core);
        if (hit == null && core.contains("\n\n")) {
            // 段落ごと
            StringBuilder b = new StringBuilder();
            String[] ps = core.split("\n\n", -1);
            for (int i = 0; i < ps.length; i++) {
                if (i > 0) {
                    b.append("\n\n");
                }
                b.append(lookup(ps[i]));
            }
            return m.group(1) + b + m.group(3);
        }
        if (hit == null) {
            missing(core);
            return src;
        }
        return m.group(1) + hit + m.group(3);
    }

    /** 読み込んだ訳の表。Fabric API なしではゲームが mod の lang を読まないので、ここで直接読む */
    private static String loadedCode;
    private static java.util.Map<String, String> table = java.util.Collections.emptyMap();

    private static String find(String key) {
        String code = code();
        java.util.Map<String, String> t;
        synchronized (Lang.class) {
            if (!code.equals(loadedCode)) {
                java.util.Map<String, String> next = load(code);
                if (next.isEmpty() && !"en_us".equals(code)) {
                    next = load("en_us"); // 訳のない言語は英語
                }
                table = next;
                loadedCode = code;
            }
            t = table;
        }
        String hit = t.get(key);
        if (hit != null) {
            return hit;
        }
        try {
            Language l = Language.getInstance();
            return l != null && l.hasTranslation(key) ? l.get(key) : null;
        } catch (Throwable e) {
            return null;
        }
    }

    /** このmodのキーの名前(key.mcsrpractice.*)。Fabric API なしではゲームが mod の lang を読まないので、ここで引く */
    private static final java.util.Map<String, java.util.Map<String, String>> keyTables = new java.util.HashMap<>();

    public static String keyName(String translationKey) {
        String code = japanese() ? "ja_jp" : "en_us";
        java.util.Map<String, String> t;
        synchronized (Lang.class) {
            t = keyTables.computeIfAbsent(code, Lang::load);
        }
        String hit = t.get(translationKey);
        return hit != null ? hit : new net.minecraft.text.TranslatableText(translationKey).getString();
    }

    private static String code() {
        if ("en_us".equals(dev.acedia.mcsrpractice.config.PracticeConfig.modLanguage)) {
            return "en_us";
        }
        try {
            return MinecraftClient.getInstance().getLanguageManager().getLanguage().getCode();
        } catch (Throwable e) {
            return "en_us";
        }
    }

    private static java.util.Map<String, String> load(String code) {
        java.util.Map<String, String> out = new java.util.HashMap<>();
        try (java.io.InputStream in = Lang.class.getResourceAsStream("/assets/mcsrpractice/lang/" + code + ".json")) {
            if (in == null) {
                return out;
            }
            com.google.gson.JsonObject j = new com.google.gson.JsonParser()
                    .parse(new java.io.InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            for (java.util.Map.Entry<String, com.google.gson.JsonElement> e : j.entrySet()) {
                out.put(e.getKey(), e.getValue().getAsString());
            }
        } catch (Throwable e) {
            System.err.println("[mcsrpractice] lang " + code + ": " + e);
        }
        return out;
    }

    // ---- 訳が無かった文の一覧

    private static final Set<String> MISSING = new LinkedHashSet<>();
    private static long lastWrite;

    private static boolean hooked;

    private static synchronized void missing(String core) {
        if (!dev.acedia.mcsrpractice.DevHooks.logs()) {
            return;
        }
        if (!JAPANESE.matcher(core).find() || !MISSING.add(core)) {
            return;
        }
        if (!hooked) {
            hooked = true;
            Runtime.getRuntime().addShutdownHook(new Thread(Lang::writeMissing, "mcsrpractice-lang"));
        }
        long now = System.currentTimeMillis();
        if (now - lastWrite < 2000) {
            return;
        }
        lastWrite = now;
        writeMissing();
    }

    private static synchronized void writeMissing() {
        try {
            Path p = MinecraftClient.getInstance().runDirectory.toPath().resolve("mcsrpractice-lang-missing.txt");
            StringBuilder b = new StringBuilder();
            for (String s : MISSING) {
                b.append(s.replace("\\", "\\\\").replace("\n", "\\n")).append('\n');
            }
            Files.write(p, b.toString().getBytes(StandardCharsets.UTF_8));
        } catch (Throwable ignored) {
            // 一覧が書けなくても表示は続ける
        }
    }
}
