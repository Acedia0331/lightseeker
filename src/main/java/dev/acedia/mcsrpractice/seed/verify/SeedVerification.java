package dev.acedia.mcsrpractice.seed.verify;

import com.google.gson.*;

import dev.acedia.mcsrpractice.seed.*;
import dev.acedia.mcsrpractice.seed.filter.*;
import dev.acedia.mcsrpractice.seed.world.*;

import net.minecraft.server.MinecraftServer;

import java.io.*;
import java.nio.file.*;

/** 本物のServerWorldで条件を照合する。合わない候補をプールから除外し、理由と測定値を残す。 */
public final class SeedVerification {
    public static Decision evaluate(
            MinecraftServer server,
            FilterSet f,
            SeedValues seeds,
            SeedDimension d,
            JsonObject measured) {
        EvaluationContext context = new EvaluationContext(seeds, server);
        if (d == SeedDimension.NETHER && f.mode.equals("split") && f.needsNetherArrival()) {
            // Independent Nether candidate B has virtual OW B, not final OW A.
            context.virtualOverworld = server.getOverworld().getSeed() == seeds.nether;
            if (f.usesPortalEntry()) {
                JsonObject sourceMeasured = new JsonObject();
                EvaluationContext.PortalState before = context.portalState();
                Decision source = f.evaluate(context, 3, SeedDimension.OVERWORLD, sourceMeasured);
                measured.add("virtual_overworld_source", sourceMeasured);
                if (source != Decision.PASS) {
                    context.portalState(before);
                    context.entry(null);
                    context.portalFallback = "virtual_overworld_portal_unresolved:" + source.name();
                }
            }
        }
        Decision result=f.evaluate(context, 3, d, measured);
        if(result==Decision.PASS&&!dev.acedia.mcsrpractice.seed.assist.GenerationAssist.verified(server,seeds,d,measured)) {
            measured.addProperty("generation_assist_decision", "FAIL: generation assistance evidence or density check failed");
            return Decision.FAIL;
        }
        return result;
    }

    public static void updatePool(
            SeedPicker picker,
            FilterSet filter,
            SeedValues seeds,
            SeedDimension d,
            Decision result,
            JsonObject measured)
            throws IOException {
        if (result == Decision.DEFER) return;
        if (result == Decision.PASS) {
            picker.pool(filter, d).confirm(d == null ? seeds.overworld : seeds.get(d), measured);
            return;
        }
        long seed = d == null ? seeds.overworld : seeds.get(d);
        picker.pool(filter, d).remove(seed);
        JsonObject row = new JsonObject();
        row.addProperty("filter", filter.id);
        row.addProperty("filter_hash", filter.fingerprint);
        row.addProperty("dimension", d == null ? "single" : d.id);
        row.add("seeds", seeds.json());
        row.addProperty("reason", "実ワールドの条件が一致しません");
        row.add("measured", measured);
        if (!dev.acedia.mcsrpractice.DevHooks.logs()) {
            return;
        }
        Files.write(
                picker.directory.resolve("mismatch.log"),
                (row.toString() + System.lineSeparator())
                        .getBytes(java.nio.charset.StandardCharsets.UTF_8),
                StandardOpenOption.CREATE,
                StandardOpenOption.APPEND);
    }

    /** 起動時の生成スレッドで確かめる。プレイ中の描画・tickで大きな生成をしない。 */
    public static void onCreated(MinecraftServer server) {
        JsonObject record = WorldSeeds.record(server);
        // 古い版・手で作った記録には verification が無いことがある。確かめる記録だけを扱う
        if (record == null || !record.has("verification")
                || !"pending".equals(record.get("verification").getAsString())) return;
        try {
            FilterSet f =
                    new FilterSet(
                            record.get("filter_id").getAsString(),
                            record.getAsJsonObject("filter"));
            SeedValues seeds = SeedValues.read(record.getAsJsonObject("seeds"));
            SeedPicker picker = SeedPicker.game();
            JsonObject measured = new JsonObject();
            Decision result = evaluate(server, f, seeds, null, measured);
            if (f.mode.equals("single")) updatePool(picker, f, seeds, null, result, measured);
            else
                for (SeedDimension d : SeedDimension.values()) {
                    JsonObject local = new JsonObject();
                    Decision dr = evaluate(server, f, seeds, d, local);
                    if (d == SeedDimension.NETHER && f.needsNetherArrival()) {
                        local.addProperty("pool_update_skipped", "actual_world_entry_is_not_independent_nether_candidate");
                        measured.add("nether_world_recheck", local);
                    } else updatePool(picker, f, seeds, d, dr, local);
                }
            record.addProperty("verification", result.name());
            record.add("actual", measured);
            WorldSeeds.update(server, record);
        } catch (Exception e) {
            record.addProperty("verification", "ERROR");
            record.addProperty("verification_error", e.toString());
            try {
                WorldSeeds.update(server, record);
            } catch (IOException ignored) {
            }
            org.apache.logging.log4j.LogManager.getLogger("MCSR SeedPicker")
                    .error("シードの実ワールド検証に失敗", e);
        }
    }

    private SeedVerification() {}
}
