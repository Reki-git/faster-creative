package dev.fastercreative;

import java.io.File;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.regex.Pattern;

public record InstalledGame(Path directory, Path assets, String assetIndex, String version, String versionType) {
    private static final List<String> PACK_DIRECTORIES = List.of("mods", "config", "defaultconfigs", "configureddefaults",
            "kubejs", "scripts", "global_packs", "openloader", "resourcepacks", "patchouli_books", "resources", "ldlib2");
    private static final Set<String> LAUNCH_PROPERTIES = Set.of("legacyClassPath", "ignoreList", "libraryDirectory", "mergeModules",
            "java.library.path", "jna.tmpdir", "org.lwjgl.system.SharedLibraryExtractPath", "io.netty.native.workdir",
            "jdk.module.path", "java.net.preferIPv6Addresses", "java.net.preferIPv4Stack");
    private static final Set<String> PATH_PROPERTIES = Set.of("legacyClassPath", "libraryDirectory", "java.library.path", "jna.tmpdir",
            "org.lwjgl.system.SharedLibraryExtractPath", "io.netty.native.workdir", "jdk.module.path");

    static void stagePack(Path original, Path runtime, boolean backgroundClient) throws IOException {
        for (String name : PACK_DIRECTORIES) {
            Path source = original.resolve(name);
            copyTree(source, runtime.resolve(name), entry -> name.equals("mods") && entry.getParent().equals(source)
                    && entry.getFileName().toString().endsWith(".jar"));
        }
        if (backgroundClient) {
            Path fml = runtime.resolve("config/fml.toml");
            Files.createDirectories(fml.getParent());
            String config = Files.exists(fml) ? Files.readString(fml) : "";
            String disabled = config.replaceFirst("(?m)^\\s*earlyWindowControl\\s*=.*$", "earlyWindowControl = false");
            if (disabled.equals(config) && !config.contains("earlyWindowControl = false")) {
                disabled = "earlyWindowControl = false\n" + config;
            }
            Files.writeString(fml, disabled);
            Files.writeString(runtime.resolve("options.txt"), "fullscreen:false\nsoundCategory_master:0.0\n"
                    + "enableVsync:false\npauseOnLostFocus:false\nrenderDistance:6\nsimulationDistance:6\n");
        }
    }

    static void stageDedicated(Path original, Path runtime) throws IOException {
        for (String name : List.of("eula.txt", "server.properties", "server.jar", "fabric-server-launch.jar",
                "fabric-server-launcher.properties", "libraries", ".fabric")) {
            copyTree(original.resolve(name), runtime.resolve(name), name.equals("libraries"));
        }
        Path resources = original.resolve("versions");
        copyTree(resources, runtime.resolve("versions"), true);
    }

    static void copyTree(Path source, Path target, boolean shareLibraries) throws IOException {
        copyTree(source, target, entry -> shareLibraries);
    }

    private static void copyTree(Path source, Path target, Predicate<Path> shareFile) throws IOException {
        if (!Files.exists(source)) return;
        try (var walk = Files.walk(source)) {
            var paths = walk.iterator();
            while (paths.hasNext()) {
                Path entry = paths.next();
                Path destination = target.resolve(source.relativize(entry));
                if (Files.isDirectory(entry, LinkOption.NOFOLLOW_LINKS)) {
                    Files.createDirectories(destination);
                } else if (Files.isRegularFile(entry)) {
                    if (shareFile.test(entry) && Files.isRegularFile(entry, LinkOption.NOFOLLOW_LINKS)) {
                        try {
                            Files.createLink(destination, entry);
                            continue;
                        } catch (IOException | UnsupportedOperationException ignored) {
                            // Some installations and filesystems cannot hard-link launcher libraries.
                        }
                    }
                    Files.copy(entry, destination);
                }
            }
        }
    }

    List<String> command(Path runtime) {
        var args = new ArrayList<String>();
        Path originalWorkingDirectory = Path.of("").toAbsolutePath().normalize();
        var supplied = new HashSet<String>();
        boolean modulePathProvided = false;
        for (String vmArg : ManagementFactory.getRuntimeMXBean().getInputArguments()) {
            if (vmArg.startsWith("--module-path=")) {
                args.add("--module-path=" + absolutePaths(originalWorkingDirectory, vmArg.substring(14)));
                modulePathProvided = true;
            } else if (vmArg.startsWith("--add-") || vmArg.startsWith("--enable-native-access=")
                    || vmArg.equals("-XstartOnFirstThread")) {
                args.add(vmArg);
            } else if (vmArg.startsWith("-D")) {
                int separator = vmArg.indexOf('=');
                if (separator < 0) continue;
                String property = vmArg.substring(2, separator);
                if (!LAUNCH_PROPERTIES.contains(property)) continue;
                supplied.add(property);
                String value = vmArg.substring(separator + 1);
                args.add(vmArg.substring(0, separator + 1)
                        + (PATH_PROPERTIES.contains(property) ? absolutePaths(originalWorkingDirectory, value) : value));
            }
        }
        String modulePath = System.getProperty("jdk.module.path", "");
        if (!modulePathProvided && !modulePath.isBlank()) {
            Collections.addAll(args, "--module-path", absolutePaths(originalWorkingDirectory, modulePath));
        }
        for (String property : List.of("legacyClassPath", "libraryDirectory")) {
            String value = System.getProperty(property, "");
            if (!value.isBlank() && !supplied.contains(property)) {
                args.add("-D" + property + "=" + absolutePaths(originalWorkingDirectory, value));
            }
        }
        Collections.addAll(args, "-cp", absolutePaths(originalWorkingDirectory, System.getProperty("java.class.path", "")));
        args.addAll(FasterCreative.clientEntrypoint.get());
        UUID worker = UUID.randomUUID();
        Collections.addAll(args, "--gameDir", runtime.toString(), "--assetsDir", assets.toString(),
                "--version", version, "--versionType", versionType, "--width", "320", "--height", "240",
                "--username", "FC" + worker.toString().substring(0, 8), "--uuid", worker.toString().replace("-", ""),
                "--accessToken", "0");
        if (assetIndex != null) Collections.addAll(args, "--assetIndex", assetIndex);
        return args;
    }

    private static String absolutePaths(Path base, String paths) {
        return java.util.Arrays.stream(paths.split(Pattern.quote(File.pathSeparator), -1))
                .map(path -> base.resolve(path).normalize().toString()).collect(java.util.stream.Collectors.joining(File.pathSeparator));
    }

    static Path writeArguments(Path control, List<String> arguments) throws IOException {
        Path file = control.resolve("launch.args");
        Charset charset = Charset.forName(System.getProperty("native.encoding", "UTF-8"));
        var quoted = new ArrayList<String>(arguments.size());
        for (String value : arguments) {
            if (value.indexOf('\r') >= 0 || value.indexOf('\n') >= 0) throw new IOException("Invalid launch argument");
            quoted.add("\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\"");
        }
        return Files.write(file, quoted, charset);
    }

    static void removeStaged(Path workspace, Path staged) throws IOException {
        Path target = staged.toAbsolutePath().normalize();
        if (!workspace.toAbsolutePath().normalize().equals(target.getParent())
                || !target.getFileName().toString().startsWith("session-")) {
            throw new IOException("Unexpected temporary session directory: " + target);
        }
        try (var files = Files.walk(target)) {
            for (Path path : files.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(path);
        }
    }
}
