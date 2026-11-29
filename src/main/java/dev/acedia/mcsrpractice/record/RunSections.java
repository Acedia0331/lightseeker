package dev.acedia.mcsrpractice.record;

import dev.acedia.mcsrpractice.McsrPracticeClient;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.registry.RegistryKey;
import net.minecraft.world.ChunkSerializer;
import net.minecraft.world.World;
import net.minecraft.world.chunk.WorldChunk;
import net.minecraft.world.level.LevelProperties;
import net.minecraft.world.level.storage.LevelStorage;
import net.minecraft.world.storage.RegionFile;

import java.io.DataOutputStream;
import java.io.File;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Stream;

/**
 * 区間の練習(練習の記録)。
 *
 * <pre>
 * 通しのラン(新しいワールドで始めたラン)で、区切り(ネザーイン・廃要塞・ネザー要塞・ブラインド・エンド要塞・エンドイン)に着いたら、
 * その時点のワールドの差分を runs/&lt;id&gt;/sections/&lt;番号&gt;_&lt;区切り&gt;.dat に残す。
 *   - プレイヤー(位置・ディメンション・手持ち・体力など丸ごと)、ワールドの時刻・天気
 *   - チャンク: そのランで触った(ブロックを変えた・チェストを開けた)チャンクと、プレイヤーの周り(半径2)のチャンク。
 *     前に残した中身と同じチャンクは残さない(区切りの順に重ねていくと、その時点の状態になる)
 * 触っていないチャンクはシードから作り直せば同じになるので残さない(SeedPicker の次元ごとのシードも seeds.json で同じに作る)。
 * 練習するときは、同じシードの新しいワールドを作り、ワールドを読み込む前に、残したチャンクをリージョンファイルに書き、
 * プレイヤーと時刻を level.dat の代わりに渡す(MinecraftServer.createWorlds の前)。
 * 残すのは直近 20 回の通しのランだけ(古いものは消す)。
 * 戻らないもの: 乱数(交易など)、半径の外で動いたモブ、進捗・統計。
 * </pre>
 */
public final class RunSections {
    private RunSections() {
    }

    public static final String DIR = "sections";
    /** 区間の始まりになる区切り(ネザーインの区間はワールド開始から = もう一度プレイする) */
    public static final List<String> KEYS = Arrays.asList("nether", "bastion", "fortress", "blind", "stronghold", "end");
    private static final int RADIUS = 2;
    private static final int KEEP = 20;

    private static final ExecutorService IO = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "lightseeker-sections");
        t.setDaemon(true);
        return t;
    });

    // ---------------------------------------------------------------- 残す(サーバースレッド)

    private static volatile String runId;
    private static final Map<RegistryKey<World>, LongSet> touched = new HashMap<>();
    /** 前に残したチャンクの中身(同じなら残さない) */
    private static final Map<String, Integer> lastHash = new HashMap<>();
    private static final List<String> pending = new ArrayList<>();
    /** このランで残した(残す予定の)区切り。2回目のネザーイン・ブラインドなどは残さない */
    private static final java.util.Set<String> taken = new java.util.HashSet<>();
    private static int count;

    /** 通しのランが始まった(それ以外のランでは null) */
    public static synchronized void begin(String id) {
        runId = id;
        touched.clear();
        lastHash.clear();
        pending.clear();
        taken.clear();
        if (id != null) {
            taken.addAll(available(id));
        }
        count = id == null ? 0 : files(id).size();
        if (id != null) {
            IO.execute(RunSections::prune);
        }
    }

    public static boolean recording() {
        return runId != null;
    }

    /** プレイヤーが触ったとみなす範囲(水平。草の広がり・溶岩の流れなど、離れた所の変化まで残さない) */
    private static final double NEAR = 16.0D;

    /** ブロックの変更(World.setBlockState)・チェストを開けた。プレイヤーの近くの変化だけ */
    public static void touch(World world, BlockPos pos) {
        if (runId == null || world.isClient || !(world instanceof ServerWorld)) {
            return;
        }
        boolean near = false;
        for (ServerPlayerEntity p : ((ServerWorld) world).getPlayers()) {
            double dx = p.getX() - (pos.getX() + 0.5D);
            double dz = p.getZ() - (pos.getZ() + 0.5D);
            if (dx * dx + dz * dz <= NEAR * NEAR) {
                near = true;
                break;
            }
        }
        if (!near) {
            return;
        }
        synchronized (RunSections.class) {
            touched.computeIfAbsent(world.getRegistryKey(), k -> new LongOpenHashSet()).add(ChunkPos.toLong(pos.getX() >> 4, pos.getZ() >> 4));
        }
    }

    /** 区切りに着いた(サーバースレッド。次の tick で残す) */
    public static synchronized void split(String key) {
        if (runId != null && KEYS.contains(key) && taken.add(key)) {
            pending.add(key);
        }
    }

    /** サーバーの tick の終わり(オーバーワールドの tick から) */
    public static void tick(MinecraftServer server, ServerPlayerEntity player) {
        String key;
        String id;
        synchronized (RunSections.class) {
            if (pending.isEmpty() || runId == null || player == null) {
                return;
            }
            // エンドポータルに入った tick は、移った後にプレイヤーの位置が前のディメンションの位置へ戻され、
            // テレポートの返事が来るまでそのまま(ServerPlayNetworkHandler.onPlayerMove)。返事が来てから残す
            if (player.networkHandler != null
                    && ((dev.acedia.mcsrpractice.mixin.TeleportPendingAccessor) player.networkHandler).mcsrpractice$getRequestedTeleportPos() != null) {
                return;
            }
            key = pending.remove(0);
            id = runId;
        }
        try {
            CompoundTag out = capture(server, player);
            int no;
            synchronized (RunSections.class) {
                no = ++count;
            }
            Path file = RunStore.dir(id).resolve(DIR).resolve(no + "_" + key + ".dat");
            IO.execute(() -> {
                try {
                    Files.createDirectories(file.getParent());
                    try (java.io.OutputStream os = Files.newOutputStream(file)) {
                        NbtIo.writeCompressed(out, os);
                    }
                } catch (Exception e) {
                    McsrPracticeClient.LOGGER.warn("Failed to write section", e);
                }
            });
        } catch (Exception e) {
            McsrPracticeClient.LOGGER.warn("Failed to capture section", e);
        }
    }

    private static CompoundTag capture(MinecraftServer server, ServerPlayerEntity player) throws Exception {
        CompoundTag out = new CompoundTag();
        out.put("Player", player.toTag(new CompoundTag()));
        LevelProperties lp = (LevelProperties) server.getSaveProperties();
        out.putLong("Time", lp.getTime());
        out.putLong("DayTime", lp.getTimeOfDay());
        out.putBoolean("Raining", lp.isRaining());
        out.putInt("RainTime", lp.getRainTime());
        out.putBoolean("Thundering", lp.isThundering());
        out.putInt("ThunderTime", lp.getThunderTime());
        out.putInt("ClearWeatherTime", lp.getClearWeatherTime());

        Map<RegistryKey<World>, LongSet> want = new LinkedHashMap<>();
        synchronized (RunSections.class) {
            for (Map.Entry<RegistryKey<World>, LongSet> e : touched.entrySet()) {
                want.put(e.getKey(), new LongOpenHashSet(e.getValue()));
            }
        }
        ChunkPos c = new ChunkPos(player.getBlockPos());
        LongSet around = want.computeIfAbsent(player.world.getRegistryKey(), k -> new LongOpenHashSet());
        for (int dx = -RADIUS; dx <= RADIUS; dx++) {
            for (int dz = -RADIUS; dz <= RADIUS; dz++) {
                around.add(ChunkPos.toLong(c.x + dx, c.z + dz));
            }
        }
        ListTag chunks = new ListTag();
        for (Map.Entry<RegistryKey<World>, LongSet> e : want.entrySet()) {
            ServerWorld w = server.getWorld(e.getKey());
            if (w == null) {
                continue;
            }
            String dim = e.getKey().getValue().toString();
            for (long l : e.getValue()) {
                ChunkPos p = new ChunkPos(l);
                CompoundTag tag;
                WorldChunk wc = w.getChunkManager().getWorldChunk(p.x, p.z, false);
                if (wc != null) {
                    tag = ChunkSerializer.serialize(w, wc);
                } else {
                    tag = w.getChunkManager().threadedAnvilChunkStorage.getNbt(p);
                }
                if (tag == null) {
                    continue;
                }
                String id = dim + " " + p.x + " " + p.z;
                int h = contentHash(tag);
                Integer before = lastHash.get(id);
                if (before != null && before == h) {
                    continue;
                }
                lastHash.put(id, h);
                CompoundTag one = new CompoundTag();
                one.putString("Dim", dim);
                one.putInt("X", p.x);
                one.putInt("Z", p.z);
                one.put("Data", tag);
                chunks.add(one);
            }
        }
        out.put("Chunks", chunks);
        return out;
    }

    /** 毎 tick 変わる値(最後に更新した時刻・滞在時間)を除いた中身 */
    private static int contentHash(CompoundTag tag) {
        CompoundTag c = tag.copy();
        CompoundTag level = c.getCompound("Level");
        level.remove("LastUpdate");
        level.remove("InhabitedTime");
        return c.hashCode();
    }

    /** 直近 KEEP 回の通しのランだけ残す */
    private static void prune() {
        try {
            Path root = RunStore.root();
            if (!Files.isDirectory(root)) {
                return;
            }
            List<Path> with = new ArrayList<>();
            try (DirectoryStream<Path> ds = Files.newDirectoryStream(root)) {
                for (Path d : ds) {
                    if (Files.isDirectory(d.resolve(DIR))) {
                        with.add(d);
                    }
                }
            }
            with.sort(Comparator.comparing(p -> p.getFileName().toString()));
            for (int i = 0; i < with.size() - KEEP; i++) {
                deleteTree(with.get(i).resolve(DIR));
            }
        } catch (Exception e) {
            McsrPracticeClient.LOGGER.warn("Failed to prune sections", e);
        }
    }

    private static void deleteTree(Path p) throws java.io.IOException {
        try (Stream<Path> s = Files.walk(p)) {
            s.sorted(Comparator.reverseOrder()).forEach(f -> {
                try {
                    Files.delete(f);
                } catch (java.io.IOException ignored) {
                    // 次に消す
                }
            });
        }
    }

    // ---------------------------------------------------------------- 練習する(新しいワールドに戻す)

    /** そのランで練習できる区切り(着いた順) */
    public static List<String> available(String id) {
        List<String> out = new ArrayList<>();
        for (Path f : files(id)) {
            String k = keyOf(f);
            if (!out.contains(k)) { // 前に2回残した記録は、最初の分だけ
                out.add(k);
            }
        }
        return out;
    }

    private static String keyOf(Path f) {
        String n = f.getFileName().toString();
        return n.substring(n.indexOf('_') + 1, n.length() - 4);
    }

    private static List<Path> files(String id) {
        List<Path> out = new ArrayList<>();
        Path d = RunStore.dir(id).resolve(DIR);
        if (!Files.isDirectory(d)) {
            return out;
        }
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(d, "*.dat")) {
            for (Path f : ds) {
                if (f.getFileName().toString().indexOf('_') > 0) {
                    out.add(f);
                }
            }
        } catch (Exception e) {
            return out;
        }
        out.sort(Comparator.comparingInt(f -> {
            String n = f.getFileName().toString();
            try {
                return Integer.parseInt(n.substring(0, n.indexOf('_')));
            } catch (NumberFormatException e) {
                return 0;
            }
        }));
        return out;
    }

    /** 次に作るワールドに戻す中身(区切りまでの差分を重ねたもの) */
    private static volatile Restore restore;

    private static final class Restore {
        String key;
        /** 戻す先のワールドのフォルダ名。これと違うワールドには書かない */
        String target;
        CompoundTag player;
        CompoundTag props;
        final Map<String, CompoundTag> chunks = new LinkedHashMap<>();
    }

    /** 準備した中身を戻す先のワールド(これから作るフォルダの名前)を決める */
    public static void target(String dir) {
        Restore r = restore;
        if (r != null) {
            r.target = dir;
        }
    }

    /** id のランの key の時点を、次に作るワールドに戻すよう準備する。できなければ false */
    public static boolean prepare(String id, String key) {
        Restore r = new Restore();
        boolean found = false;
        try {
            for (Path f : files(id)) {
                CompoundTag t;
                try (java.io.InputStream is = Files.newInputStream(f)) {
                    t = NbtIo.readCompressed(is);
                }
                ListTag list = t.getList("Chunks", 10);
                for (int i = 0; i < list.size(); i++) {
                    CompoundTag one = list.getCompound(i);
                    r.chunks.put(one.getString("Dim") + " " + one.getInt("X") + " " + one.getInt("Z"), one);
                }
                if (keyOf(f).equals(key)) {
                    r.key = key;
                    r.player = t.getCompound("Player");
                    r.props = t;
                    if ("end".equals(key)) {
                        atEndSpawn(r.player);
                    }
                    found = true;
                    break;
                }
            }
        } catch (Exception e) {
            McsrPracticeClient.LOGGER.warn("Failed to read sections", e);
            return false;
        }
        restore = found ? r : null;
        return found;
    }

    /**
     * エンドインの時点は、エンドの出口(黒曜石の足場の上)に置く。
     * までは、エンドに移った後の位置が前のディメンションの位置のまま残っていることがある
     */
    private static void atEndSpawn(CompoundTag player) {
        player.putString("Dimension", World.END.getValue().toString());
        BlockPos s = ServerWorld.END_SPAWN_POS;
        ListTag pos = new ListTag();
        pos.add(net.minecraft.nbt.DoubleTag.of(s.getX()));
        pos.add(net.minecraft.nbt.DoubleTag.of(s.getY() - 1));
        pos.add(net.minecraft.nbt.DoubleTag.of(s.getZ()));
        player.put("Pos", pos);
        ListTag motion = new ListTag();
        for (int i = 0; i < 3; i++) {
            motion.add(net.minecraft.nbt.DoubleTag.of(0.0D));
        }
        player.put("Motion", motion);
        player.putFloat("FallDistance", 0.0F);
    }

    /** エンドインの時点を戻したワールドでは、ワールドを読み込んだ後に足場を作る(ServerPlayerEntity.changeDimension と同じ) */
    private static volatile boolean endPlatform;
    /** 区間の時点を戻したワールド(次の afterWorlds まで) */
    private static volatile boolean restored;

    /** MinecraftServer.createWorlds の後(スポーンの周りを読み込む前) */
    public static void afterWorlds(MinecraftServer server) {
        if (restored) {
            restored = false;
            strongholdsFirst(server);
        }
        if (!endPlatform) {
            return;
        }
        endPlatform = false;
        ServerWorld end = server.getWorld(World.END);
        if (end != null) {
            ServerWorld.createEndSpawnPlatform(end);
        }
    }

    /**
     * エンド要塞の位置を、チャンクを読み込み始める前にこのスレッドで出しておく。
     * LazyStronghold は、要塞の輪の中のチャンクを作るときに位置が出るまで待たせるが、終わったときに 1 つのスレッドしか起こさない。
     * 区間の時点ではいきなり輪の中(ブラインド・エンド要塞など)から始まり、いくつものスレッドが同時に待って、残りが起きずに止まる。
     * 先に 1 つだけで待って出し終えておけば、後のチャンクは待たない(LazyStronghold が無いときは、ふつうに位置を出すだけ)
     */
    private static void strongholdsFirst(MinecraftServer server) {
        try {
            ServerWorld overworld = server.getWorld(World.OVERWORLD);
            if (overworld != null) {
                overworld.getChunkManager().getChunkGenerator().method_28507(new ChunkPos(3000, 3000)); // 輪の外側(x*x + z*z が int に収まる所)
            }
        } catch (Throwable e) {
            McsrPracticeClient.LOGGER.warn("Failed to place strongholds", e);
        }
    }

    public static void cancel() {
        restore = null;
    }

    /** MinecraftServer.createWorlds の前(ワールドを読み込む前)。残したチャンクを書き、プレイヤーと時刻を渡す */
    public static void apply(LevelStorage.Session session, LevelProperties props) {
        Restore r = restore;
        restore = null;
        endPlatform = false;
        restored = false;
        if (r == null) {
            return;
        }
        // 準備したときに決めたワールドだけに書く(作れなかったあとに開いた、別のワールドを書き換えない)
        if (r.target == null || !r.target.equals(session.getDirectoryName())) {
            McsrPracticeClient.LOGGER.warn("Discarded section restore for another world: " + session.getDirectoryName());
            return;
        }
        restored = true;
        endPlatform = "end".equals(r.key);
        Map<File, RegionFile> open = new HashMap<>();
        try {
            for (CompoundTag one : r.chunks.values()) {
                // バニラの3つのディメンションだけ(ファイルを書き換えられても、ワールドのフォルダの外に書かない)
                String dim = one.getString("Dim");
                RegistryKey<World> key = World.OVERWORLD.getValue().toString().equals(dim) ? World.OVERWORLD
                        : World.NETHER.getValue().toString().equals(dim) ? World.NETHER
                        : World.END.getValue().toString().equals(dim) ? World.END : null;
                if (key == null) {
                    continue;
                }
                File region = new File(session.getWorldDirectory(key), "region");
                if (!region.isDirectory() && !region.mkdirs()) {
                    continue;
                }
                int x = one.getInt("X");
                int z = one.getInt("Z");
                File f = new File(region, "r." + (x >> 5) + "." + (z >> 5) + ".mca");
                RegionFile rf = open.get(f);
                if (rf == null) {
                    rf = new RegionFile(f, region, false);
                    open.put(f, rf);
                }
                try (DataOutputStream out = rf.getChunkOutputStream(new ChunkPos(x, z))) {
                    NbtIo.write(one.getCompound("Data"), out);
                }
            }
        } catch (Exception e) {
            McsrPracticeClient.LOGGER.warn("Failed to write section chunks", e);
        } finally {
            for (RegionFile rf : open.values()) {
                try {
                    rf.close();
                } catch (Exception ignored) {
                    // 閉じられなくても続ける
                }
            }
        }
        CompoundTag p = r.props;
        props.setTime(p.getLong("Time"));
        props.setTimeOfDay(p.getLong("DayTime"));
        props.setRaining(p.getBoolean("Raining"));
        props.setRainTime(p.getInt("RainTime"));
        props.setThundering(p.getBoolean("Thundering"));
        props.setThunderTime(p.getInt("ThunderTime"));
        props.setClearWeatherTime(p.getInt("ClearWeatherTime"));
        ((dev.acedia.mcsrpractice.mixin.LevelPropertiesAccessor) props).mcsrpractice$setPlayerData(r.player);
        ((dev.acedia.mcsrpractice.mixin.LevelPropertiesAccessor) props).mcsrpractice$setPlayerDataLoaded(true);
    }
}
