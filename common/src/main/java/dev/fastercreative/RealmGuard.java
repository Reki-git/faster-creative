package dev.fastercreative;

import com.mojang.authlib.GameProfile;
import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Server-owned role registration. UUID prefixes and skin properties are never permission checks. */
public final class RealmGuard {
    private record SafePosition(ResourceKey<Level> dimension, Vec3 position, float yaw, float pitch) {}
    private static final class Mark {
        final UUID account;
        final ResourceKey<Level> dimension;
        WeakReference<ServerPlayer> player;
        SafePosition safe;
        boolean quarantined;
        Mark(ServerPlayer player) {
            account = player.getGameProfile().getId();
            dimension = player.serverLevel().dimension();
            this.player = new WeakReference<>(player);
            safe = position(player);
        }
    }
    private record Recovery(ServerPlayer player, ServerLevel target) {}
    private static final Map<MinecraftServer, Map<UUID, Mark>> MARKS = new WeakHashMap<>();
    private static final WeakPlayerMap<SafePosition> NORMAL_POSITIONS = new WeakPlayerMap<>();
    private static final WeakPlayerMap<Boolean> PENDING = new WeakPlayerMap<>();
    private static final ThreadLocal<Recovery> RECOVERY = new ThreadLocal<>();

    private RealmGuard() {}

    static void checkIdentityAvailable(MinecraftServer server, GameProfile profile) {
        UUID role = PlayerRoles.storageIdentity(profile.getId(), true);
        var occupied = server.getPlayerList().getPlayer(role);
        if (role.equals(profile.getId()) || occupied != null && !occupied.getGameProfile().getId().equals(profile.getId())
                || server.getProfileCache() != null && server.getProfileCache().get(role).isPresent()) {
            throw new IllegalStateException("The creative role UUID conflicts with a known account; entry was blocked");
        }
    }

    static void register(ServerPlayer player) {
        if (!CreativeDimensions.managed(player.serverLevel())
                || !player.getUUID().equals(PlayerRoles.storageIdentity(player.getGameProfile().getId(), true))) {
            throw new IllegalStateException("Only the creative interface can register a creative role");
        }
        MARKS.computeIfAbsent(player.getServer(), ignored -> new HashMap<>()).put(player.getUUID(), new Mark(player));
    }

    private static Mark mark(ServerPlayer player) {
        var marks = MARKS.get(player.getServer());
        var mark = marks == null ? null : marks.get(player.getUUID());
        if (mark == null || !mark.account.equals(player.getGameProfile().getId())) return null;
        var original = mark.player.get();
        if (original == player) return mark;
        // Some teleport mods replace the player object. Only an already registered, authenticated connection may inherit its mark.
        if (original != null && player.connection != null && player.connection == original.connection) {
            mark.player = new WeakReference<>(player);
            var role = (CreativeRoleAccess) player;
            role.fasterCreative$setCreativeRole(true);
            role.fasterCreative$setCreativeStorageId(PlayerRoles.storageIdentity(original));
            return mark;
        }
        return null;
    }

    public static boolean marked(ServerPlayer player) { return mark(player) != null; }

    public static boolean quarantined(ServerPlayer player) {
        var mark = mark(player);
        return mark != null && (mark.quarantined || !mark.dimension.equals(player.level().dimension())
                || !CreativeDimensions.managed(player.serverLevel()));
    }

    private static void quarantine(ServerPlayer player) {
        var mark = mark(player);
        if (mark == null || mark.dimension.equals(player.level().dimension()) && CreativeDimensions.managed(player.serverLevel())) return;
        mark.quarantined = true;
        if (player.gameMode.getPreviousGameModeForPlayer() != net.minecraft.world.level.GameType.SPECTATOR
                || !player.isSpectator()) player.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
    }

    public static boolean accountCollision(MinecraftServer server, UUID account) {
        var marks = MARKS.get(server);
        var mark = marks == null ? null : marks.get(account);
        return mark != null && !mark.account.equals(account);
    }

    public static boolean recoveryAllowed(Entity entity, ServerLevel target) {
        var recovery = RECOVERY.get();
        return recovery != null && recovery.player() == entity && recovery.target() == target;
    }

    public static boolean invalidLocation(ServerPlayer player) {
        var mark = mark(player);
        return mark != null ? mark.quarantined || !mark.dimension.equals(player.level().dimension()) || !CreativeDimensions.managed(player.serverLevel())
                : CreativeDimensions.isCreative(player.level().dimension());
    }

    public static boolean mayAdd(ServerPlayer player, ServerLevel target) {
        if (!DimensionSessions.permitsTravel(player, target)) return false;
        var mark = mark(player);
        return CreativeDimensions.isCreative(target.dimension())
                ? mark != null && mark.dimension.equals(target.dimension()) : mark == null;
    }

    public static void rejected(Entity entity) {
        if (entity instanceof ServerPlayer player && RECOVERY.get() == null) PENDING.put(player, true);
    }

    public static void changed(Entity entity) {
        if (entity instanceof ServerPlayer player && RECOVERY.get() == null && invalidLocation(player)) {
            quarantine(player);
            rejected(player);
        }
    }

    static void accepted(ServerPlayer player) {
        PENDING.remove(player);
        var mark = mark(player);
        if (mark != null && mark.dimension.equals(player.level().dimension())) mark.safe = position(player);
        else if (mark == null && !CreativeDimensions.isCreative(player.level().dimension())) NORMAL_POSITIONS.put(player, position(player));
    }

    public static void beforeTick(ServerPlayer player) {
        quarantine(player);
        if (invalidLocation(player)) rejected(player);
        if (PENDING.containsKey(player)) repair(player);
    }

    public static void afterTick(ServerPlayer player) {
        if (invalidLocation(player)) rejected(player);
        else if (!PENDING.containsKey(player)) accepted(player);
    }

    public static void tick(MinecraftServer server) {
        for (var player : server.getPlayerList().getPlayers()) {
            quarantine(player);
            if (invalidLocation(player)) rejected(player);
        }
        for (var player : PENDING.keys()) if (player.getServer() == server) repair(player);
    }

    private static SafePosition position(ServerPlayer player) {
        return new SafePosition(player.level().dimension(), player.position(), player.getYRot(), player.getXRot());
    }

    private static void repair(ServerPlayer player) {
        if (!WorldSessions.isConnectedPlayer(player)) { PENDING.remove(player); return; }
        var mark = mark(player);
        var safe = mark == null ? NORMAL_POSITIONS.get(player) : mark.safe;
        ServerLevel target = safe == null ? null : mark == null ? player.getServer().getLevel(safe.dimension())
                : CreativeDimensions.findCreativeLevel(player.getServer(), safe.dimension());
        if (safe == null || target == null) {
            PENDING.remove(player);
            player.connection.disconnect(net.minecraft.network.chat.Component.translatable("faster_creative.recovery_unavailable"));
            return;
        }
        try {
            RECOVERY.set(new Recovery(player, target));
            player.stopRiding();
            if (mark != null && !mark.dimension.equals(player.level().dimension())) {
                // Never drop creative cursor items into an illegally reached survival world.
                player.containerMenu.setCarried(net.minecraft.world.item.ItemStack.EMPTY);
            }
            boolean moved = player.teleportTo(target, safe.position().x, safe.position().y, safe.position().z,
                    Set.of(), safe.yaw(), safe.pitch());
            if (!moved) throw new IllegalStateException("The guarded recovery teleport failed");
            if (!target.players().contains(player)) { ((EntityRecoveryAccess) player).fasterCreative$clearRemoval(); target.addDuringTeleport(player); }
            if (mark != null) {
                mark.quarantined = false;
                player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
            }
            PENDING.remove(player);
            accepted(player);
            player.sendSystemMessage(net.minecraft.network.chat.Component.translatable("faster_creative.illegal_travel_blocked"));
            FasterCreative.LOGGER.warn("Rejected a non-interface realm transfer for role {} and restored {}", player.getUUID(), safe.dimension().location());
        } catch (RuntimeException failure) {
            FasterCreative.LOGGER.error("Could not recover the registered creative role", failure);
            player.connection.disconnect(net.minecraft.network.chat.Component.translatable("faster_creative.recovery_unavailable"));
        } finally { RECOVERY.remove(); }
    }

    public static void removed(ServerPlayer player) {
        var marks = MARKS.get(player.getServer());
        if (marks != null) {
            var mark = marks.get(player.getUUID());
            if (mark != null && mark.player.get() == player) marks.remove(player.getUUID());
        }
        PENDING.remove(player);
        NORMAL_POSITIONS.remove(player);
    }

    public static void stopped(MinecraftServer server) {
        MARKS.remove(server);
        for (var player : PENDING.keys()) if (player.getServer() == server) PENDING.remove(player);
        for (var player : NORMAL_POSITIONS.keys()) if (player.getServer() == server) NORMAL_POSITIONS.remove(player);
    }
}
