package dev.fastercreative.api;

import dev.fastercreative.WorldSessions;
import dev.fastercreative.CreativeDimensions;
import dev.fastercreative.DimensionSessions;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

/** Server-side integration API, shared by the NeoForge and Fabric releases. */
public final class FasterCreativeApi {
    private FasterCreativeApi() {}

    /** Legacy process check. Use the player or level overload for dimension-based worlds. */
    @Deprecated
    public static boolean isCreativeWorld(MinecraftServer server) {
        return WorldSessions.isChild(server);
    }

    public static boolean isCreativeWorld(ServerPlayer player) {
        return player != null && (WorldSessions.isChild(player.getServer()) || DimensionSessions.creative(player));
    }

    public static boolean isCreativeWorld(ServerLevel level) {
        return level != null && (WorldSessions.isChild(level.getServer()) || CreativeDimensions.isCreative(level.dimension()));
    }

    /** Checks the realm boundary before a server-side remote lookup or transfer. */
    public static boolean canAccess(ServerLevel source, ServerLevel target) {
        return source != null && target != null && source.getServer() == target.getServer()
                && CreativeDimensions.compatible(source, target);
    }

    /** Lists the loaded dimensions visible to a device or player in the given source level. */
    public static List<ServerLevel> accessibleLevels(ServerLevel source) {
        return CreativeDimensions.accessibleLevels(source);
    }

    /** Resolves a loaded dimension in the source level's group, or returns null. */
    public static ServerLevel getAccessibleLevel(ServerLevel source, ResourceKey<Level> dimension) {
        return CreativeDimensions.accessibleLevel(source, dimension);
    }

    /**
     * Requests entry for a real, connected player through an integration's own action.
     * The integration can supply its own item or permission rule instead of the built-in item.
     */
    public static CompletableFuture<Result> requestEnter(ServerPlayer player) {
        return submit(player, WorldSessions::requestEnter);
    }

    /** Requests return for the connected player currently in the creative sub-save. */
    public static CompletableFuture<Result> requestReturn(ServerPlayer player) {
        return submit(player, WorldSessions::requestReturn);
    }

    private static CompletableFuture<Result> submit(ServerPlayer player, Function<ServerPlayer, Result> request) {
        MinecraftServer server = player == null ? null : player.getServer();
        if (server == null || !server.isRunning() || server.isStopped()) {
            return CompletableFuture.completedFuture(Result.NOT_CONNECTED_PLAYER);
        }
        return server.submit(() -> request.apply(player));
    }

    public enum Result {
        /** The switch was requested. The client must still join and load the destination. */
        REQUESTED,
        NOT_CONNECTED_PLAYER,
        CLIENT_MOD_REQUIRED,
        NOT_IN_CREATIVE,
        ALREADY_IN_CREATIVE,
        DISABLED,
        STARTING,
        UNAVAILABLE,
        SWITCH_IN_PROGRESS,
        PLAYER_NOT_ALIVE,
        DISMOUNT_REQUIRED
    }
}
