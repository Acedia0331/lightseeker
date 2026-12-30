package dev.acedia.mcsrpractice.seed.verify;

import com.google.gson.*;
import com.mojang.authlib.*;
import com.mojang.authlib.yggdrasil.YggdrasilAuthenticationService;
import com.mojang.serialization.Lifecycle;

import dev.acedia.mcsrpractice.seed.*;
import dev.acedia.mcsrpractice.seed.world.*;

import net.minecraft.datafixer.Schemas;
import net.minecraft.resource.*;
import net.minecraft.server.*;
import net.minecraft.server.command.CommandManager;
import net.minecraft.util.*;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.registry.*;
import net.minecraft.world.*;
import net.minecraft.world.chunk.ChunkStatus;
import net.minecraft.world.gen.GeneratorOptions;
import net.minecraft.world.level.*;
import net.minecraft.world.level.storage.LevelStorage;

import java.io.*;
import java.net.Proxy;
import java.nio.file.*;
import java.util.*;

/**
 * ポート・コンソール・描画を起動せず、バニラの createWorlds を呼ぶ裏のワールド。
 * 探す段階で候補を本物の生成で確かめる(BackgroundVerifier)ために、データパックの読み込みを1回だけにして使い回す
 * (閉じるときに読み込んだデータを閉じない・ワールドを保存しない)。開いた・閉じたスレッドが、このサーバーのスレッドになる。
 */
public final class HeadlessWorld extends MinecraftServer {
    public final net.minecraft.resource.ResourceManager probeResources;
    private static final WorldGenerationProgressListener PROGRESS =
            new WorldGenerationProgressListener() {
                public void start(ChunkPos p) {}

                public void setChunkStatus(ChunkPos p, ChunkStatus s) {}

                public void stop() {}
            };

    private HeadlessWorld(
            RegistryTracker.Modifiable tracker,
            LevelStorage.Session session,
            SaveProperties properties,
            ResourcePackManager<ResourcePackProfile> packs,
            ServerResourceManager resources,
            YggdrasilAuthenticationService auth,
            Path dir) {
        super(
                Thread.currentThread(),
                tracker,
                session,
                properties,
                packs,
                Proxy.NO_PROXY,
                Schemas.getFixer(),
                resources,
                auth.createMinecraftSessionService(),
                auth.createProfileRepository(),
                new UserCache(
                        auth.createProfileRepository(), dir.resolve("usercache.json").toFile()),
                i -> PROGRESS);
        probeResources = resources.getResourceManager();
        // ワールド(createWorlds)を作る前に、生成に使うスレッドを専用のものにする
        java.util.concurrent.Executor own = VerificationEnvironment.own();
        if (own != null) ((dev.acedia.mcsrpractice.mixin.SeedServerExecutorAccessor) (MinecraftServer) this).seedpicker$setWorkerExecutor(own);
        setPlayerManager(new PlayerManager(this, tracker, session.method_27427(), 0) {});
        getPlayerManager().setViewDistance(2);
    }

    /** バニラのデータパック(ルートテーブル・構造物のテンプレート・タグ)。最初に開くときに1回だけ読む */
    private static ResourcePackManager<ResourcePackProfile> sharedPacks;
    private static ServerResourceManager sharedResources;

    private static synchronized void loadShared() throws Exception {
        if (sharedResources != null) return;
        ResourcePackManager<ResourcePackProfile> packs =
                new ResourcePackManager<>(ResourcePackProfile::new, new VanillaDataPackProvider());
        MinecraftServer.loadDataPacks(packs, DataPackSettings.SAFE_MODE, true);
        ServerResourceManager resources =
                ServerResourceManager.reload(
                                packs.createResourcePacks(),
                                CommandManager.RegistrationEnvironment.INTEGRATED,
                                2,
                                Util.getServerWorkerExecutor(),
                                Runnable::run)
                        .get();
        resources.loadRegistryTags();
        sharedPacks = packs;
        sharedResources = resources;
    }

    public static HeadlessWorld open(Path dir, String name, SeedValues seeds, boolean split)
            throws Exception {
        return open(dir, name, seeds, split, null);
    }

    public static HeadlessWorld open(Path dir, String name, SeedValues seeds, boolean split, JsonObject assist) throws Exception {
        return open(dir, name, seeds, split, assist, false);
    }

    /** Validation only: real Nether structure starts, without the unrelated OW spawn search. */
    public static HeadlessWorld openStructureAudit(Path dir, String name, SeedValues seeds, JsonObject assist) throws Exception {
        return open(dir, name, seeds, false, assist, true);
    }

    private static HeadlessWorld open(Path dir, String name, SeedValues seeds, boolean split, JsonObject assist, boolean structureAudit) throws Exception {
        SharedGeneration.prepare();
        VerificationEnvironment.resetProviders();
        GenerationEvidence.enable(seeds.overworld);
        Files.createDirectories(dir);
        LevelStorage storage = LevelStorage.create(dir);
        LevelStorage.Session session = storage.createSession(name);
        if (assist != null) {
            Path recordPath = session.getDirectory(WorldSavePath.ROOT).resolve(WorldSeeds.FILE);
            if (!Files.exists(recordPath)) {
                JsonObject record = new JsonObject(); record.addProperty("schema", 1);
                record.addProperty("practice_only", true); record.addProperty("verification", "fixture");
                record.add("seeds", seeds.json()); record.add("generation_assist", assist);
                SeedFiles.atomic(recordPath, record);
            }
        }
        RegistryTracker.Modifiable tracker = RegistryTracker.create();
        loadShared();
        ResourcePackManager<ResourcePackProfile> packs = sharedPacks;
        ServerResourceManager resources = sharedResources;
        GeneratorOptions options =
                new GeneratorOptions(
                        seeds.overworld,
                        true,
                        false,
                        GeneratorOptions.method_28608(
                                net.minecraft.world.dimension.DimensionType.method_28517(
                                        seeds.overworld),
                                GeneratorOptions.createOverworldGenerator(seeds.overworld)));
        if (split) options = SeedCreation.options(options, seeds);
        LevelInfo info =
                new LevelInfo(
                        "seed verification",
                        GameMode.SPECTATOR,
                        false,
                        Difficulty.PEACEFUL,
                        true,
                        new GameRules(),
                        DataPackSettings.SAFE_MODE);
        SaveProperties properties = new LevelProperties(info, options, Lifecycle.stable());
        if (split
                && !Files.exists(
                        session.getDirectory(WorldSavePath.ROOT).resolve(WorldSeeds.FILE))) {
            JsonObject record = new JsonObject();
            record.addProperty("schema", 1);
            record.addProperty("verification", "fixture");
            record.add("seeds", seeds.json());
            SeedFiles.atomic(
                    session.getDirectory(WorldSavePath.ROOT).resolve(WorldSeeds.FILE), record);
        }
        SaveProperties saved =
                session.readLevelProperties(
                        net.minecraft.util.dynamic.RegistryOps.of(
                                net.minecraft.datafixer.NbtOps.INSTANCE,
                                resources.getResourceManager(),
                                tracker),
                        DataPackSettings.SAFE_MODE);
        if (saved != null) properties = saved;
        if (structureAudit) properties.getMainWorldProperties().setInitialized(true);
        HeadlessWorld server =
                new HeadlessWorld(
                        tracker,
                        session,
                        properties,
                        packs,
                        resources,
                        new YggdrasilAuthenticationService(
                                Proxy.NO_PROXY, UUID.randomUUID().toString()),
                        dir);
        try {
            server.createWorlds(PROGRESS);
            return server;
        } catch (Throwable t) {
            server.close();
            throw t;
        }
    }

    /**
     * バニラの shutdown から、ワールドの保存と、読み込んだデータを閉じるところを外したもの
     * (確かめ終わったワールドは消すので保存しない。データは次のワールドで使い回す)
     */
    @Override
    protected void shutdown() {
        for (net.minecraft.server.world.ServerWorld w : getWorlds()) {
            if (w == null) continue;
            try {
                w.close();
            } catch (IOException ignored) {
                // 消すワールドなので、閉じられなくても続ける
            }
        }
        try {
            session.close();
        } catch (IOException ignored) {
        }
    }

    public boolean shouldBroadcastConsoleToOps() {
        return false;
    }

    protected boolean setupServer() {
        return true;
    }

    public int getOpPermissionLevel() {
        return 4;
    }

    public int getFunctionPermissionLevel() {
        return 2;
    }

    public boolean shouldBroadcastRconToOps() {
        return false;
    }

    public Optional<String> getModdedStatusMessage() {
        return Optional.of("seed verification");
    }

    public boolean isDedicated() {
        return false;
    }

    public boolean isUsingNativeTransport() {
        return false;
    }

    public boolean areCommandBlocksEnabled() {
        return false;
    }

    public boolean isRemote() {
        return false;
    }

    public boolean openToLan(GameMode m, boolean cheats, int port) {
        return false;
    }

    public boolean isHost(GameProfile p) {
        return true;
    }
}
