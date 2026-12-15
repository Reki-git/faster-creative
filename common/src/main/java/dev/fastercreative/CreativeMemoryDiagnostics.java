package dev.fastercreative;

import java.util.Map;
import java.util.WeakHashMap;
import java.util.stream.Collectors;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

/** Small, bounded samples for diagnosing dimension-switch memory and chunk unloading. */
public final class CreativeMemoryDiagnostics {
    private static final Map<MinecraftServer, Integer> SWITCH_TICKS = new WeakHashMap<>();

    private CreativeMemoryDiagnostics() {}

    public static void switched(MinecraftServer server) {
        SWITCH_TICKS.put(server, server.getTickCount());
        sample(server, 0);
    }

    public static void tick(MinecraftServer server) {
        var started = SWITCH_TICKS.get(server);
        if (started == null) return;
        int elapsed = server.getTickCount() - started;
        if (elapsed == 100 || elapsed == 400) sample(server, elapsed);
        if (elapsed >= 400) SWITCH_TICKS.remove(server);
    }

    public static void stopped(MinecraftServer server) {
        SWITCH_TICKS.remove(server);
    }

    private static void sample(MinecraftServer server, int elapsed) {
        var runtime = Runtime.getRuntime();
        var levels = new java.util.ArrayList<ServerLevel>();
        server.getAllLevels().forEach(levels::add);
        levels.addAll(CreativeDimensions.levels(server));
        var chunks = levels.stream().map(level -> level.dimension().location() + "="
                + level.getChunkSource().getLoadedChunksCount() + "(players=" + level.players().size() + ")")
                .collect(Collectors.joining(", "));
        FasterCreative.LOGGER.info("Creative switch memory after {} ticks: Java heap used={} MiB, committed={} MiB, max={} MiB; chunks: {}",
                elapsed, (runtime.totalMemory() - runtime.freeMemory()) / 1048576,
                runtime.totalMemory() / 1048576, runtime.maxMemory() / 1048576, chunks);
    }
}
