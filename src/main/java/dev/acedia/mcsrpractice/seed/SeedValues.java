package dev.acedia.mcsrpractice.seed;

import com.google.gson.JsonObject;

/** シードは文字列で保存する。JavaScript の整数精度に依存しない。 */
public final class SeedValues {
    public final long overworld, nether, end;

    public SeedValues(long o, long n, long e) {
        overworld = o;
        nether = n;
        end = e;
    }

    public static SeedValues single(long s) {
        return new SeedValues(s, s, s);
    }

    public long get(SeedDimension d) {
        return d == SeedDimension.OVERWORLD ? overworld : d == SeedDimension.NETHER ? nether : end;
    }

    public JsonObject json() {
        JsonObject j = new JsonObject();
        for (SeedDimension d : SeedDimension.values()) j.addProperty(d.id, Long.toString(get(d)));
        return j;
    }

    public static SeedValues read(JsonObject j) {
        return new SeedValues(
                j.get("overworld").getAsLong(),
                j.get("nether").getAsLong(),
                j.get("end").getAsLong());
    }
}
