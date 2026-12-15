package dev.fastercreative;

import com.mojang.authlib.GameProfile;
import com.mojang.serialization.Dynamic;
import dev.fastercreative.mixin.ServerConnectionAccess;
import dev.fastercreative.mixin.WorldSpawnAccess;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.nio.file.Files;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.Connection;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.WorldLoader;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.LevelResource;

public final class ChildProcess {
    private static final Path CONTROL = controlDirectory();
    private static final long PARENT = Long.getLong("fastercreative.child.parent", -1);
    private static final boolean BACKGROUND_CLIENT = Boolean.getBoolean("fastercreative.child.client");
    private static CreativeSettings settings;
    private static volatile boolean ready;
    private static volatile int publishedPort;
    private static int startupProgress;
    private static boolean hadPlayers;

    private ChildProcess() {}

    public static boolean enabled() {
        return CONTROL != null;
    }

    public static boolean backgroundClient() {
        return enabled() && BACKGROUND_CLIENT;
    }

    public static boolean stopRequested() {
        return !parentAlive() || Files.exists(CONTROL.resolve("stop"));
    }

    public static Path worldDirectory() throws IOException {
        return ChildWorldRequest.read(CONTROL).directory();
    }

    public static boolean worldRequested() {
        return ChildWorldRequest.exists(CONTROL);
    }

    public static int publishedPort() {
        return publishedPort;
    }

    public static synchronized void reportProgress(int progress) {
        if (!enabled() || progress <= startupProgress) return;
        startupProgress = progress;
        try {
            StartupProgress.mark(CONTROL, progress);
        } catch (FileAlreadyExistsException ignored) {
            // This milestone was already published.
        } catch (IOException failure) {
            FasterCreative.LOGGER.debug("Could not publish creative sub-save startup progress", failure);
        }
    }

    public static void reportResourceProgress(float loaded) {
        reportProgress(StartupProgress.resourceProgress(loaded));
    }

    private static Path controlDirectory() {
        String directory = System.getProperty("fastercreative.child.control");
        return directory == null ? null : Path.of(directory);
    }

    public static Path serverProperties(Path defaultFile) {
        return enabled() ? CONTROL.resolve("server.properties") : defaultFile;
    }

    public static CreativeSettings settings() throws IOException {
        if (settings == null) {
            settings = CreativeSettings.readApplied(CONTROL);
            if (!settings.enabled()) throw new IOException("Invalid creative server control configuration");
        }
        return settings;
    }

    public static WorldLoader.PackConfig configuredPacks(PackRepository packs, boolean safeMode) {
        try {
            var config = settings();
            return new WorldLoader.PackConfig(packs, config.dataConfiguration(), safeMode, true);
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    public static void configureWorld(MinecraftServer server) {
        try {
            Path directory = server.getWorldPath(LevelResource.ROOT);
            if (!CreativeSettings.isChild(directory) || !Files.isSameFile(directory, worldDirectory())) {
                throw new IOException("Creative server received a different or unmarked child save: " + directory);
            }
            reportProgress(StartupProgress.SERVER);
            var config = settings();
            var prior = CreativeSettings.readApplied(directory);
            var data = server.getWorldData();
            if (!config.rules().equals(prior.rules())) {
                data.getGameRules().assignFrom(new GameRules(new Dynamic<>(NbtOps.INSTANCE, config.rules())), null);
            }
            data.setDifficulty(config.difficulty());
            data.setGameType(GameType.CREATIVE);
            data.getGameRules().getRule(GameRules.RULE_SPAWN_CHUNK_RADIUS).set(0, null);
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    public static void firstSpawn(MinecraftServer server) {
        var world = server.getWorldData();
        var data = world.overworldData();
        if (!data.isInitialized()) {
            WorldSpawnAccess.fasterCreative$setInitialSpawn(server.overworld(), data,
                    world.worldGenOptions().generateBonusChest(), world.isDebugWorld());
            data.setInitialized(true);
        }
    }

    public static void tick(MinecraftServer server) {
        if ((!ready || server.getTickCount() % 20 == 0) && stopRequested()) {
            server.halt(false);
            return;
        }
        boolean occupied = server.getPlayerList().getPlayerCount() != 0;
        if (!occupied && hadPlayers) {
            for (var level : server.getAllLevels()) {
                level.getChunkSource().removeTicketsOnClosing();
            }
            server.saveEverything(false, false, false);
        }
        hadPlayers = occupied;
        if (!ready) {
            try {
                if (backgroundClient()) {
                    server.getConnection().startTcpServerListener(null, ChildWorldRequest.read(CONTROL).port());
                }
                var channels = ((ServerConnectionAccess) server.getConnection()).fasterCreative$channels();
                synchronized (channels) {
                    for (var channel : channels) {
                        if (channel.channel().localAddress() instanceof InetSocketAddress address && address.getPort() > 0) {
                            server.setPort(address.getPort());
                            settings().writeApplied(server.getWorldPath(LevelResource.ROOT));
                            publishedPort = address.getPort();
                            ready = true;
                            Admission.write(CONTROL, "ready", List.of(Integer.toString(address.getPort()),
                                    RegistryCompatibility.fingerprint()));
                            return;
                        }
                    }
                }
                throw new IOException("The creative server has no TCP listener");
            } catch (IOException failure) {
                ready = false;
                throw new UncheckedIOException(failure);
            }
        }
    }

    public static void stopping() {
        ready = false;
        try {
            Files.deleteIfExists(CONTROL.resolve("ready"));
        } catch (IOException failure) {
            FasterCreative.LOGGER.warn("Could not clear creative server readiness", failure);
        }
    }

    public static GameProfile admit(Connection connection, String name, SocketAddress address) {
        String token = ((ChildConnectionAccess) connection).fasterCreative$getTicket();
        if (!ready || !parentAlive()) return null;
        try {
            return Admission.claim(CONTROL, token, name, address);
        } catch (IOException failure) {
            FasterCreative.LOGGER.warn("Could not verify a creative server admission", failure);
            return null;
        }
    }

    public static void joined(Connection connection) {
        try {
            Admission.acknowledge(CONTROL, ((ChildConnectionAccess) connection).fasterCreative$getTicket());
        } catch (IOException failure) {
            FasterCreative.LOGGER.warn("Could not acknowledge a creative server admission", failure);
        }
    }

    private static boolean parentAlive() {
        return PARENT > 0 && ProcessHandle.of(PARENT).filter(ProcessHandle::isAlive).isPresent();
    }
}
