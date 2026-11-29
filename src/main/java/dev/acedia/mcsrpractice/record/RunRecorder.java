package dev.acedia.mcsrpractice.record;

import dev.acedia.mcsrpractice.McsrPracticeClient;
import dev.acedia.mcsrpractice.config.PracticeConfig;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.server.integrated.IntegratedServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.structure.StructureStart;
import net.minecraft.util.math.BlockBox;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkSectionPos;
import net.minecraft.util.registry.RegistryKey;
import net.minecraft.world.World;
import net.minecraft.world.gen.feature.StructureFeature;

import java.io.BufferedWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * 記録基盤。シングルプレイでワールドに入ってから出るまでを1試行として、
 * 毎tickの位置・向きと、イベント(被ダメージ・統計の増加・進捗・ディメンション移動・攻撃・交易・スプリット)を保存する。
 * 練習の記録(PracticeLog)はこの記録を読む。
 */
public final class RunRecorder {
    public static final RunRecorder INSTANCE = new RunRecorder();

    /** サーバースレッドなどから来たイベント(次のクライアント tick で時刻を付けて書く) */
    private final ConcurrentLinkedQueue<String[]> queue = new ConcurrentLinkedQueue<>();

    private Run current;
    private IntegratedServer server;
    private BufferedWriter trackOut;
    private BufferedWriter eventOut;
    private int tick;
    private int lastDim = -1;
    /** 入り直したので記録しないワールド */
    private IntegratedServer skipped;
    /** 最後の tick のワールドの時間(入り直したときに、同じワールドの続きか見分けるため) */
    private long lastWorldTime = -1;
    private boolean everNether;

    private RunRecorder() {
    }

    public Run current() {
        return current;
    }

    public int tick() {
        return tick;
    }

    // ------------------------------------------------------------ イベントの入口

    /** サーバースレッドから(スレッドセーフ) */
    public void serverEvent(String type, String key, String value, String extra) {
        // ミッションは記録の ON/OFF に関係なく同じイベントを使う
        dev.acedia.mcsrpractice.mission.MissionManager.INSTANCE.event(type, key, value, extra);
        if (PracticeConfig.recordRuns) {
            queue.add(new String[]{type, key, value, extra});
            if ("split".equals(type)) {
                RunSections.split(key);
            } else if ("advancement".equals(type)) {
                Splits.Def d = Splits.byAdvancement(key);
                if (d != null) {
                    RunSections.split(d.key);
                }
            }
        }
    }

    /** クライアントスレッドから */
    public void clientEvent(String type, String key, String value, String extra) {
        serverEvent(type, key, value, extra);
    }

    // ------------------------------------------------------------ 毎tick(クライアント)

    public void tick(MinecraftClient mc) {
        IntegratedServer srv = mc.getServer();
        ClientPlayerEntity p = mc.player;
        if (!PracticeConfig.recordRuns || srv == null) {
            if (current != null) {
                finish();
            }
            return;
        }
        if (p == null || mc.world == null) {
            return; // 読み込み中など。試行は続いている
        }
        if (srv == skipped) {
            queue.clear(); // 入り直したワールド(記録しない)。届いたイベントはためない
            return;
        }
        if (current == null || srv != server) {
            if (current != null) {
                finish();
            }
            start(mc, srv);
            if (current == null) {
                // 入り直したワールドで記録しないと決めた最初の tick。ここで止める
                // (止めずに進むと current.track で落ちる)
                return;
            }
        }
        if (mc.isPaused()) {
            return;
        }
        tick++;
        lastWorldTime = worldTime(srv);
        int dim = dimOf(mc.world.getRegistryKey());
        int flags = (p.isOnGround() ? Run.F_GROUND : 0) | (p.isSprinting() ? Run.F_SPRINT : 0)
                | (p.isSneaking() ? Run.F_SNEAK : 0) | (p.hasVehicle() ? Run.F_RIDING : 0);
        Run.Sample s = new Run.Sample(tick, dim, p.getX(), p.getY(), p.getZ(), p.yaw, p.pitch, flags);
        current.track.add(s);
        current.ticks = tick;
        write(trackOut, String.format(Locale.ROOT, "%d,%d,%.3f,%.3f,%.3f,%.2f,%.2f,%d",
                s.tick, dim, s.x, s.y, s.z, s.yaw, s.pitch, flags));

        if (lastDim >= 0 && dim != lastDim) {
            addEvent("dimension", String.valueOf(lastDim), String.valueOf(dim), "");
        }
        lastDim = dim;

        String[] e;
        while ((e = queue.poll()) != null) {
            if ("advancement".equals(e[0])) {
                addEvent(e[0], e[1], e[2], e[3]);
                Splits.Def d = Splits.byAdvancement(e[1]);
                if (d != null && !"nether".equals(d.key) && !"end".equals(d.key)) {
                    split(d.key);
                }
            } else if ("split".equals(e[0])) {
                int ago = 0;
                try {
                    ago = e[2].isEmpty() ? 0 : Integer.parseInt(e[2]);
                } catch (NumberFormatException ignored) {
                    ago = 0;
                }
                split(e[1], Math.max(0, tick - ago));
            } else {
                addEvent(e[0], e[1], e[2], e[3]);
            }
        }
        if (tick % 100 == 0) {
            flush();
            RunStore.writeSummary(current);
        }
    }

    private void start(MinecraftClient mc, IntegratedServer srv) {
        server = srv;
        tick = 0;
        lastDim = -1;
        lastWorldTime = -1;
        everNether = false;
        queue.clear();
        bastionBox = null;
        villageTicks = 0;
        villageLogged = false;
        owLeft = false;
        // 同じワールドに入り直したときは記録しない(練習マップや遊びかけのワールドを出入りするたびに記録が増えないように)
        String worldKey = worldKey(srv);
        long worldTime = worldTime(srv);
        if (recordedBefore(srv, worldKey, worldTime)) {
            skipped = srv;
            server = null;
            return;
        }
        Run r = new Run();
        r.world = worldKey;
        r.worldTime = worldTime;
        r.startMs = System.currentTimeMillis();
        try {
            r.runner = mc.getSession().getUsername();
        } catch (RuntimeException ex) {
            r.runner = "";
        }
        try {
            r.seed = srv.getSaveProperties().getGeneratorOptions().getSeed();
            r.level = srv.getSaveProperties().getLevelName();
            // ワールドができてすぐ入ったか(10秒以内)。練習マップや、途中のワールドに入り直したランと分ける
            r.fresh = srv.getOverworld().getTime() < 200;
        } catch (RuntimeException ex) {
            r.level = "";
        }
        String safe = r.level.replaceAll("[^A-Za-z0-9#_-]", "_");
        r.id = new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(new Date(r.startMs))
                + (safe.isEmpty() ? "" : "_" + safe);
        current = r;
        RunSections.begin(Boolean.TRUE.equals(r.fresh) ? r.id : null);
        try {
            Path d = RunStore.dir(r.id);
            Files.createDirectories(d);
            trackOut = Files.newBufferedWriter(d.resolve("track.csv"), StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            eventOut = Files.newBufferedWriter(d.resolve("events.csv"), StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            trackOut.write("tick,dim,x,y,z,yaw,pitch,flags\n");
            eventOut.write("tick,ms,type,key,value,extra\n");
            // このワールドのシード(SeedPicker の次元ごとのシード・交易の並びなどの記録)を残す。「もう一度プレイする」で使う
            com.google.gson.JsonObject seeds = dev.acedia.mcsrpractice.seed.world.WorldSeeds.record(srv);
            if (seeds != null) {
                dev.acedia.mcsrpractice.seed.SeedFiles.atomic(d.resolve(RunStore.SEEDS_FILE), seeds);
            }
        } catch (Exception ex) {
            McsrPracticeClient.LOGGER.warn("Failed to open run files", ex);
        }
        RunStore.writeSummary(r);
    }

    private static String worldKey(IntegratedServer srv) {
        try {
            return srv.getSavePath(net.minecraft.util.WorldSavePath.ROOT).toAbsolutePath().normalize().toString();
        } catch (RuntimeException e) {
            return "";
        }
    }

    private static long worldTime(IntegratedServer srv) {
        try {
            return srv.getOverworld().getTime();
        } catch (RuntimeException e) {
            return -1;
        }
    }

    /**
     * このワールドを前に記録したか: 同じフォルダ・同じシードの記録がある。
     * ワールドの時間が前に記録したときより戻っていたら(同じ名前で作り直した・練習マップを元に戻した)別のワールドとみなす
     */
    private static boolean recordedBefore(IntegratedServer srv, String worldKey, long worldTime) {
        if (worldKey.isEmpty()) {
            return false;
        }
        long seed;
        try {
            seed = srv.getSaveProperties().getGeneratorOptions().getSeed();
        } catch (RuntimeException e) {
            return false;
        }
        Run last = null;
        for (Run r : RunStore.list()) {
            if (r.imported || !worldKey.equals(r.world)) {
                continue;
            }
            if (last == null || r.id.compareTo(last.id) > 0) {
                last = r;
            }
        }
        return last != null && last.seed == seed && last.worldTime >= 0 && worldTime >= last.worldTime;
    }

    /** 今記録しているランの id(なければ null)。練習の記録で「プレイ中」と出すため */
    public static String playingId() {
        Run r = INSTANCE.current;
        return r == null ? null : r.id;
    }

    private void finish() {
        if (current != null) {
            current.endMs = System.currentTimeMillis();
            if (lastWorldTime >= 0) {
                current.worldTime = lastWorldTime;
            }
            flush();
            RunStore.writeSummary(current);
        }
        close(trackOut);
        close(eventOut);
        trackOut = null;
        eventOut = null;
        // すぐリセットした(1秒未満の)試行と、新しいワールドではない(練習マップ・作ってから時間がたったワールドの)ランで区切りを1つも通らなかったものは残さない
        if (current != null && (current.ticks < 20 || !Boolean.TRUE.equals(current.fresh) && current.splits.isEmpty())) {
            try (java.util.stream.Stream<Path> s = Files.walk(RunStore.dir(current.id))) {
                s.sorted(java.util.Comparator.reverseOrder()).forEach(f -> {
                    try {
                        Files.deleteIfExists(f);
                    } catch (Exception ignored) {
                        // 消せなくても問題ない
                    }
                });
            } catch (Exception ignored) {
                // 消せなくても問題ない
            }
        }
        current = null;
        RunSections.begin(null);
        server = null;
        bastionBox = null;
    }

    private void split(String key) {
        split(key, tick);
    }

    private void split(String key, int at) {
        if (current == null || current.splits.containsKey(key)) {
            return;
        }
        current.splits.put(key, at);
        addEvent("split", key, String.valueOf(at), "");
        RunStore.writeSummary(current);
    }

    private void addEvent(String type, String key, String value, String extra) {
        if (current == null) {
            return;
        }
        Run.Event ev = new Run.Event(tick, System.currentTimeMillis() - current.startMs, type, clean(key), clean(value), clean(extra));
        current.events.add(ev);
        write(eventOut, ev.tick + "," + ev.ms + "," + ev.type + "," + ev.key + "," + ev.value + "," + ev.extra);
    }

    private static String clean(String s) {
        return s == null ? "" : s.replace(',', ';').replace('\n', ' ');
    }

    private static void write(BufferedWriter w, String line) {
        if (w == null) {
            return;
        }
        try {
            w.write(line);
            w.write('\n');
        } catch (Exception ignored) {
            // ディスクに書けなくても遊びは止めない
        }
    }

    private void flush() {
        try {
            if (trackOut != null) {
                trackOut.flush();
            }
            if (eventOut != null) {
                eventOut.flush();
            }
        } catch (Exception ignored) {
            // 同上
        }
    }

    private static void close(BufferedWriter w) {
        if (w != null) {
            try {
                w.close();
            } catch (Exception ignored) {
                // 同上
            }
        }
    }

    public static int dimOf(RegistryKey<World> key) {
        if (key == World.OVERWORLD) {
            return 0;
        }
        if (key == World.NETHER) {
            return 1;
        }
        if (key == World.END) {
            return 2;
        }
        return 3;
    }

    // ------------------------------------------------------------ サーバー側: 廃要塞から出たか

    /** 廃要塞の範囲(進捗を取った瞬間に、その場所の構造物全体の箱を覚える) */
    private volatile BlockBox bastionBox;
    private volatile World bastionWorld;
    private int outsideTicks;

    /** PlayerAdvancementTrackerMixin から(サーバースレッド) */
    public void onAdvancement(ServerPlayerEntity player, String id) {
        serverEvent("advancement", id, "", "");
        if ("minecraft:nether/find_bastion".equals(id)) {
            bastionBox = findBox(player, StructureFeature.BASTION_REMNANT);
            bastionWorld = player.world;
            outsideTicks = 0;
            // 廃要塞の種類(練習の記録のアイコン)
            String kind = bastionKind(player);
            if (kind != null) {
                serverEvent("structure", "bastion:" + kind, "", "");
            }
        }
    }

    /** 今いる廃要塞の種類(housing / stable / treasure / bridge)。分からなければ null */
    private static String bastionKind(ServerPlayerEntity player) {
        try {
            ServerWorld w = (ServerWorld) player.world;
            BlockPos pos = player.getBlockPos();
            for (StructureStart<?> s : collect(w, player, StructureFeature.BASTION_REMNANT)) {
                BlockBox b = s.getBoundingBox();
                if (pos.getX() < b.minX - 1 || pos.getX() > b.maxX + 1 || pos.getZ() < b.minZ - 1 || pos.getZ() > b.maxZ + 1
                        || s.getChildren().isEmpty() || !(s.getChildren().get(0) instanceof net.minecraft.structure.PoolStructurePiece)) {
                    continue;
                }
                String e = String.valueOf(((net.minecraft.structure.PoolStructurePiece) s.getChildren().get(0)).getPoolElement());
                return e.contains("bastion/units") ? "housing" : e.contains("hoglin_stable") ? "stable"
                        : e.contains("treasure") ? "treasure" : e.contains("bridge") ? "bridge" : null;
            }
        } catch (RuntimeException e) {
            McsrPracticeClient.LOGGER.warn("Failed to read bastion kind", e);
        }
        return null;
    }

    // 村にいた時間(ネザーに入るまで。15秒いたら「使った」構造物にする)
    private int villageTicks;
    private boolean villageLogged;
    private boolean owLeft;

    private void watchVillage(ServerPlayerEntity player) {
        if (villageLogged || owLeft || player.age % 20 != 0) {
            return;
        }
        if (player.world.getRegistryKey() != World.OVERWORLD) {
            owLeft = true;
            return;
        }
        try {
            StructureStart<?> s = ((ServerWorld) player.world).getStructureAccessor().method_28388(player.getBlockPos(), true, StructureFeature.VILLAGE);
            if (s != null && s.hasChildren()) {
                villageTicks += 20;
                if (villageTicks >= 300) {
                    villageLogged = true;
                    serverEvent("structure", "village", "", "");
                }
            }
        } catch (RuntimeException ignored) {
            // 調べられなくても記録は続ける
        }
    }

    private static BlockBox findBox(ServerPlayerEntity player, StructureFeature<?> feature) {
        try {
            ServerWorld w = (ServerWorld) player.world;
            BlockPos pos = player.getBlockPos();
            List<? extends StructureStart<?>> starts = collect(w, player, feature);
            BlockBox best = null;
            for (StructureStart<?> s : starts) {
                BlockBox b = s.getBoundingBox();
                boolean inside = pos.getX() >= b.minX - 1 && pos.getX() <= b.maxX + 1 && pos.getY() >= b.minY - 1
                        && pos.getY() <= b.maxY + 1 && pos.getZ() >= b.minZ - 1 && pos.getZ() <= b.maxZ + 1;
                if (inside) {
                    best = b;
                }
            }
            return best;
        } catch (RuntimeException e) {
            McsrPracticeClient.LOGGER.warn("Failed to read bastion bounds", e);
            return null;
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static List<? extends StructureStart<?>> collect(ServerWorld w, ServerPlayerEntity player, StructureFeature<?> feature) {
        return (List) w.getStructureAccessor().getStructuresWithChildren(ChunkSectionPos.from(player), (StructureFeature) feature)
                .collect(java.util.stream.Collectors.toList());
    }

    /** ServerWorldMixin から毎tick(サーバースレッド、オーバーワールドの tick のときに1回)。範囲の外に20tick続けていたら脱出 */
    public void onServerTick(ServerWorld world, ServerPlayerEntity player) {
        if (player != null && current != null) {
            watchVillage(player);
            RunSections.tick(world.getServer(), player);
        }
        BlockBox b = bastionBox;
        if (b == null || player == null) {
            return;
        }
        if (player.world != bastionWorld) {
            serverEvent("split", "bastion_leave", "", "");
            bastionBox = null;
            return;
        }
        BlockPos p = player.getBlockPos();
        boolean inside = p.getX() >= b.minX && p.getX() <= b.maxX && p.getY() >= b.minY && p.getY() <= b.maxY
                && p.getZ() >= b.minZ && p.getZ() <= b.maxZ;
        outsideTicks = inside ? 0 : outsideTicks + 1;
        if (outsideTicks >= 20) {
            // 出た瞬間(20tick前)を脱出の時刻にする
            serverEvent("split", "bastion_leave", "20", "");
            bastionBox = null;
        }
    }

}
