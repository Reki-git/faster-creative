package dev.fastercreative;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.jar.JarFile;

final class ChildLaunch {
    private final FileChannel runtimeLock;
    private final Path workspace;
    private final Path staged;
    final Path control;
    final Path log;
    final Process process;
    final boolean backgroundClient;
    final CompletableFuture<Void> stopped;
    private final Properties configuration;

    private ChildLaunch(FileChannel runtimeLock, Path workspace, Path staged, Path control, Path log, Process process,
                        boolean backgroundClient, Properties configuration) {
        this.runtimeLock = runtimeLock;
        this.workspace = workspace;
        this.staged = staged;
        this.control = control;
        this.log = log;
        this.process = process;
        this.backgroundClient = backgroundClient;
        this.configuration = configuration;
        this.stopped = process.onExit().thenRun(this::clean);
    }

    static ChildLaunch start(Path parentWorld, CreativeSettings settings, int maxPlayers) throws IOException {
        return launch(FasterCreative.installedGame, parentWorld, settings, maxPlayers);
    }

    static ChildLaunch prewarm(InstalledGame installed) throws IOException {
        return launch(installed, null, null, 0);
    }

    private static ChildLaunch launch(InstalledGame installed, Path parentWorld, CreativeSettings settings, int maxPlayers)
            throws IOException {
        Path game = (installed == null ? Path.of("") : installed.directory()).toRealPath();
        Properties config = read(game.resolve("config/faster_creative_child.properties"));
        String override = config.getProperty("directory");
        boolean automatic = override == null || override.isBlank();
        boolean backgroundClient = automatic && installed != null;
        if (parentWorld == null && !backgroundClient) return null;
        Path workspace = game.resolve("faster_creative_runtime");
        Files.createDirectories(workspace);
        if (Files.isSymbolicLink(workspace)) throw new IOException("The creative runtime workspace must be a local directory");
        FileChannel channel = FileChannel.open(workspace.resolve("instance.lock"), StandardOpenOption.CREATE,
                StandardOpenOption.WRITE);
        Path staged = null;
        Path control = null;
        try {
            waitForRuntimeLock(channel);
            Path runtime;
            if (automatic) {
                runtime = staged = Files.createTempDirectory(workspace, "session-");
                InstalledGame.stagePack(game, runtime, backgroundClient);
                if (!backgroundClient) InstalledGame.stageDedicated(game, runtime);
            } else {
                runtime = game.resolve(override).toRealPath();
                if (runtime.equals(game) || runtime.startsWith(parentWorld.toRealPath())) {
                    throw new IOException("The creative server override needs an independent directory outside the saves");
                }
            }
            requireWorkerMod(runtime.resolve("mods"));
            if (!backgroundClient && !Boolean.parseBoolean(read(runtime.resolve("eula.txt")).getProperty("eula"))) {
                throw new IOException("The dedicated runtime has no existing Minecraft EULA acknowledgement");
            }
            Path java = javaExecutable(game, config);
            String memory = config.getProperty("maxHeap", backgroundClient ? "6G" : "4G");
            if (!memory.matches("[1-9][0-9]{0,4}[mMgG]")) {
                throw new IOException("Invalid maxHeap in config/faster_creative_child.properties");
            }
            control = Files.createTempDirectory("faster-creative-");
            Path world = null;
            int port = 0;
            if (parentWorld != null) {
                port = networkPort(config, settings);
                world = prepareWorld(control, parentWorld, settings, port, automatic);
            }
            List<String> arguments = new ArrayList<>(List.of("-Xmx" + memory, "-Dfastercreative.child.control=" + control,
                    "-Dfastercreative.child.parent=" + ProcessHandle.current().pid()));
            List<String> command = new ArrayList<>();
            command.add(java.toString());
            if (backgroundClient) {
                arguments.add("-Dfastercreative.child.client=true");
                int availableProcessors = Runtime.getRuntime().availableProcessors();
                int workerProcessors = Math.clamp(availableProcessors / 2, 1, 8);
                arguments.add("-XX:ActiveProcessorCount=" + workerProcessors);
                arguments.addAll(installed.command(runtime));
                long length = arguments.stream().mapToLong(argument -> argument.length() + 4L).sum();
                if (length + java.toString().length() < 28_000) {
                    command.addAll(arguments);
                } else {
                    command.add("@" + InstalledGame.writeArguments(control, arguments));
                }
            } else {
                writeServerProperties(runtime, control, settings, maxPlayers);
                command.addAll(arguments);
                command.addAll(FasterCreative.childLauncher.arguments(runtime));
                Collections.addAll(command, "--nogui", "--universe", world.getParent().toAbsolutePath().toString(),
                        "--world", CreativeSettings.CHILD, "--port", Integer.toString(port));
                if (settings.bonusChest()) command.add("--bonusChest");
            }
            Path log = world == null ? workspace.resolve("preload.log") : world.getParent().resolve("child-server.log");
            ProcessBuilder worker = new ProcessBuilder(command).directory(runtime.toFile()).redirectErrorStream(true)
                    .redirectOutput(ProcessBuilder.Redirect.appendTo(log.toFile()));
            for (String javaOptions : List.of("JAVA_TOOL_OPTIONS", "JDK_JAVA_OPTIONS", "_JAVA_OPTIONS")) {
                worker.environment().remove(javaOptions);
            }
            Process process = worker.start();
            return new ChildLaunch(channel, workspace, staged, control, log, process, backgroundClient, config);
        } catch (IOException | RuntimeException failure) {
            channel.close();
            if (control != null) cleanDirectory(control);
            cleanStaged(workspace, staged);
            throw failure;
        }
    }

    void assignWorld(Path parentWorld, CreativeSettings settings) throws IOException {
        if (!backgroundClient || !process.isAlive()) throw new IOException("The preloaded process is unavailable");
        prepareWorld(control, parentWorld, settings, networkPort(configuration, settings), true);
    }

    private static Path prepareWorld(Path control, Path parentWorld, CreativeSettings settings, int port, boolean copyServerConfig)
            throws IOException {
        if (ChildWorldRequest.exists(control)) throw new IOException("The background process already has a world");
        Path world = CreativeSettings.childPath(parentWorld);
        CreativeSettings.markChild(world);
        Path serverConfig = world.resolve("serverconfig");
        if (copyServerConfig && !Files.exists(serverConfig)) {
            InstalledGame.copyTree(parentWorld.resolve("serverconfig"), serverConfig, false);
        }
        ChildWorldRequest.publish(control, world, port, settings);
        return world;
    }

    private static void waitForRuntimeLock(FileChannel channel) throws IOException {
        long start = System.nanoTime();
        do {
            try {
                FileLock lock = channel.tryLock();
                if (lock != null) return;
            } catch (OverlappingFileLockException busy) {
                // A previous room may still be saving while the player opens a different world.
            }
            try {
                Thread.sleep(100);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new IOException("Interrupted while waiting for the previous sub-save", interrupted);
            }
        } while (System.nanoTime() - start < TimeUnit.SECONDS.toNanos(45));
        throw new IOException("This game instance already has a creative sub-save running");
    }

    private static int networkPort(Properties config, CreativeSettings settings) throws IOException {
        if (!config.containsKey("port")) return settings.networkPort();
        try {
            int port = Integer.parseInt(config.getProperty("port"));
            if (port >= 0 && port <= 65535) return port;
        } catch (NumberFormatException ignored) {
            // The diagnostic below applies to a non-numeric value as well.
        }
        throw new IOException("Invalid port in config/faster_creative_child.properties");
    }

    private static Path javaExecutable(Path game, Properties config) throws IOException {
        boolean windows = System.getProperty("os.name", "").startsWith("Windows");
        Path bin = Path.of(System.getProperty("java.home"), "bin");
        Path executable = bin.resolve(windows ? "javaw.exe" : "java");
        if (!Files.isRegularFile(executable) && windows) executable = bin.resolve("java.exe");
        Path java = game.resolve(config.getProperty("java", executable.toString())).normalize();
        if (!Files.isRegularFile(java)) throw new IOException("Invalid Java executable: " + java);
        return java;
    }

    private static void writeServerProperties(Path runtime, Path control, CreativeSettings settings, int maxPlayers) throws IOException {
        Properties properties = read(runtime.resolve("server.properties"));
        properties.setProperty("level-name", CreativeSettings.CHILD);
        properties.setProperty("level-seed", settings.seed());
        properties.setProperty("level-type", settings.preset());
        properties.setProperty("generate-structures", Boolean.toString(settings.structures()));
        properties.setProperty("initial-enabled-packs", String.join(",", settings.packs().getEnabled()));
        properties.setProperty("initial-disabled-packs", String.join(",", settings.packs().getDisabled()));
        properties.setProperty("difficulty", settings.difficulty().getKey());
        properties.setProperty("gamemode", "creative");
        properties.setProperty("force-gamemode", "true");
        properties.setProperty("hardcore", "false");
        properties.setProperty("max-players", Integer.toString(maxPlayers));
        // Authorization is delegated to the already authenticated parent game connection.
        properties.setProperty("online-mode", "true");
        properties.setProperty("enforce-secure-profile", "false");
        properties.setProperty("enable-query", "false");
        properties.setProperty("enable-rcon", "false");
        properties.setProperty("enable-status", "false");
        try (var file = Files.newOutputStream(control.resolve("server.properties"))) {
            properties.store(file, "Faster Creative child server properties");
        }
    }

    static Properties read(Path file) throws IOException {
        Properties properties = new Properties();
        if (Files.isRegularFile(file)) {
            try (var input = Files.newBufferedReader(file)) {
                properties.load(input);
            }
        }
        return properties;
    }

    private static void requireWorkerMod(Path mods) throws IOException {
        int compatible = 0;
        try (var files = Files.newDirectoryStream(mods, "*.jar")) {
            for (Path file : files) {
                try (var jar = new JarFile(file.toFile())) {
                    if (jar.getJarEntry("faster_creative.mixins.json") != null) {
                        if (jar.getJarEntry("faster_creative.process-v2") == null
                                || jar.getJarEntry(FasterCreative.childManifest) == null) {
                            throw new IOException("Replace the old or wrong-loader Faster Creative in " + mods);
                        }
                        compatible++;
                    }
                }
            }
        }
        if (compatible != 1) throw new IOException("Install exactly one matching Faster Creative JAR in " + mods);
    }

    int readyPort(String registries) throws IOException {
        Path ready = control.resolve("ready");
        if (!process.isAlive() || !Files.isRegularFile(ready)) return 0;
        var state = Files.readAllLines(ready);
        if (state.size() != 2) throw new IOException("Invalid creative server readiness report");
        if (!registries.equals(state.get(1))) {
            throw new IOException("Creative and main servers have different static registry IDs. Check the child mod set and its server configuration");
        }
        int port = Integer.parseInt(state.getFirst());
        if (port < 1 || port > 65535) throw new IOException("Invalid creative server port");
        return port;
    }

    void stop() {
        if (!process.isAlive()) return;
        if (backgroundClient && !ChildWorldRequest.exists(control)) {
            discardPreload();
            return;
        }
        try {
            try {
                Files.createFile(control.resolve("stop"));
            } catch (FileAlreadyExistsException alreadyStopping) {
                // The request was already sent by another shutdown path.
            }
            if (!process.waitFor(45, TimeUnit.SECONDS)) {
                FasterCreative.LOGGER.warn("Creative server has not stopped after the normal shutdown request. See {}", log);
            }
        } catch (IOException failure) {
            if (process.isAlive()) FasterCreative.LOGGER.warn("Could not request creative server shutdown", failure);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    void discardPreload() {
        // An unassigned child has no world or player data to save.
        if (!ChildWorldRequest.exists(control)) process.destroy();
    }

    private void clean() {
        try {
            runtimeLock.close();
        } catch (IOException failure) {
            FasterCreative.LOGGER.warn("Could not release the creative server runtime lock", failure);
        }
        cleanDirectory(control);
        cleanStaged(workspace, staged);
    }

    private static void cleanStaged(Path workspace, Path staged) {
        if (staged == null) return;
        try {
            InstalledGame.removeStaged(workspace, staged);
        } catch (IOException failure) {
            FasterCreative.LOGGER.debug("Could not clean staged runtime files {}", staged, failure);
        }
    }

    private static void cleanDirectory(Path directory) {
        try (var files = Files.newDirectoryStream(directory)) {
            for (Path file : files) Files.deleteIfExists(file);
        } catch (IOException failure) {
            FasterCreative.LOGGER.debug("Could not clean creative server control directory {}", directory, failure);
            return;
        }
        try {
            Files.deleteIfExists(directory);
        } catch (IOException failure) {
            FasterCreative.LOGGER.debug("Could not remove creative server control directory {}", directory, failure);
        }
    }
}
