package dev.fastercreative;

import dev.fastercreative.api.FasterCreativeApi.Result;
import dev.fastercreative.mixin.ServerListenerAccess;
import java.io.IOException;
import java.net.SocketAddress;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import net.minecraft.Util;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.LevelResource;

public final class WorldSessions {
    private static final Map<MinecraftServer, Room> ROOMS = new ConcurrentHashMap<>();
    private static final Map<ServerPlayer, Parked> PARKED = new ConcurrentHashMap<>();

    private WorldSessions() {}

    public static boolean isChild(MinecraftServer server) {
        return server != null && ChildProcess.enabled();
    }

    public static boolean parked(ServerPlayer player) {
        return PARKED.containsKey(player);
    }

    public static void prepare(MinecraftServer server) {
        try {
            Path root = server.getWorldPath(LevelResource.ROOT);
            if (CreativeSettings.isChild(root)) return;
            CreativeSettings settings = CreativeSettings.read(root);
            if (settings.enabled()) {
                Room room = new Room(server);
                if (ROOMS.putIfAbsent(server, room) == null) {
                    CompletableFuture.runAsync(() -> startChild(room, root, settings), Util.ioPool());
                }
            }
        } catch (IOException failure) {
            FasterCreative.LOGGER.error("Could not read the creative sub-save settings", failure);
        }
    }

    public static void initialized(MinecraftServer server) {
        Path root = server.getWorldPath(LevelResource.ROOT);
        if (CreativeSettings.isChild(root)) return;
        if (server.isDedicatedServer()) DedicatedSettingsCommand.register(server, root);
        Room room = ROOMS.get(server);
        if (room != null) room.registries = RegistryCompatibility.fingerprint();
    }

    private static void startChild(Room room, Path root, CreativeSettings settings) {
        ChildLaunch child = null;
        try {
            child = ClientPreload.take();
            if (room.closed) return;
            if (child == null) {
                child = ChildLaunch.start(root, settings, room.parent.getPlayerList().getMaxPlayers());
            } else {
                child.assignWorld(root, settings);
            }
            synchronized (room) {
                if (!room.closed) {
                    room.progress = StartupProgress.STARTING;
                    room.child = child;
                    FasterCreative.LOGGER.info("Assigned the creative world after {} ms of preparation. See {}",
                            TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - room.started), child.log);
                }
            }
        } catch (IOException | RuntimeException failure) {
            room.failure = failure;
            FasterCreative.LOGGER.error("Could not start the creative sub-save", failure);
        } finally {
            if (child != null && room.child != child) {
                if (ROOMS.isEmpty()) ClientPreload.rearmAfter(child);
                child.stop();
            }
        }
    }

    public static void stopping(MinecraftServer server) {
        Room room = ROOMS.remove(server);
        if (room == null) return;
        ChildLaunch child;
        synchronized (room) {
            room.closed = true;
            child = room.child;
        }
        room.waiting.clear();
        room.progressBar.removeAllPlayers();
        if (child != null) {
            if (ROOMS.isEmpty()) ClientPreload.rearmAfter(child);
            CompletableFuture.runAsync(child::stop, Util.ioPool());
        }
        PARKED.keySet().removeIf(player -> player.getServer() == server);
    }

    public static void handle(ServerPlayer player, ControlPacket.ToServer packet) {
        if (!isConnectedPlayer(player)) {
            return;
        }
        switch (packet.request()) {
            case USE_MAIN_HAND -> use(player, InteractionHand.MAIN_HAND);
            case USE_OFF_HAND -> use(player, InteractionHand.OFF_HAND);
            case RETURN -> {
                Parked previous = PARKED.get(player);
                if (previous != null) {
                    release(previous);
                } else if (DimensionSessions.creative(player)) {
                    dev.fastercreative.api.FasterCreativeApi.requestReturn(player).thenAccept(result ->
                            player.getServer().execute(() -> showEntryResult(player, result)));
                }
            }
        }
    }

    private static void use(ServerPlayer player, InteractionHand hand) {
        if (!player.getItemInHand(hand).is(FasterCreative.saveItem.get())) {
            return;
        }
        Result result = requestEnter(player);
        Room room = ROOMS.get(player.getServer());
        if (result == Result.STARTING && room != null) {
            room.waiting.put(player, hand);
            room.updateProgressBar();
            room.progressBar.addPlayer(player);
            return;
        }
        if (room != null) room.removeWaiting(player);
        showEntryResult(player, result);
    }

    static void showEntryResult(ServerPlayer player, Result result) {
        Component banner = switch (result) {
            case ALREADY_IN_CREATIVE -> Component.translatable("faster_creative.already");
            case DISABLED -> Component.translatable("faster_creative.disabled");
            case STARTING -> Component.translatable("faster_creative.preparing");
            case CLIENT_MOD_REQUIRED -> Component.translatable("faster_creative.client_mod_required");
            case DISMOUNT_REQUIRED -> Component.translatable("faster_creative.leave_vehicle");
            case UNAVAILABLE -> Component.translatable("faster_creative.runtime_missing");
            default -> null;
        };
        if (banner != null) {
            player.displayClientMessage(banner, true);
        }
    }

    static boolean isConnectedPlayer(ServerPlayer player) {
        MinecraftServer server = player.getServer();
        if (server == null || !server.isRunning() || server.isStopped() || server.getPlayerList() == null
                || server.getPlayerList().getPlayer(player.getUUID()) != player
                || player.connection == null || !player.connection.isAcceptingMessages()) {
            return false;
        }
        var network = ((ServerListenerAccess) player.connection).fasterCreative$connection();
        return network.isConnected() && network.getPacketListener() == player.connection;
    }

    public static Result requestEnter(ServerPlayer player) {
        if (player == null) return Result.NOT_CONNECTED_PLAYER;
        if (!isChild(player.getServer())) return DimensionSessions.enter(player);
        if (!isConnectedPlayer(player)) {
            return Result.NOT_CONNECTED_PLAYER;
        }
        if (!FasterCreative.clientSupportsSwitch.test(player)) {
            return Result.CLIENT_MOD_REQUIRED;
        }
        MinecraftServer server = player.getServer();
        if (isChild(server) || CreativeSettings.isChild(server.getWorldPath(LevelResource.ROOT))) {
            return Result.ALREADY_IN_CREATIVE;
        }
        if (parked(player)) {
            return Result.SWITCH_IN_PROGRESS;
        }
        if (!player.isAlive()) {
            return Result.PLAYER_NOT_ALIVE;
        }
        if (player.isPassenger()) {
            return Result.DISMOUNT_REQUIRED;
        }
        Room room = ROOMS.get(server);
        if (room == null) {
            return Result.DISABLED;
        }
        ChildLaunch child = room.child;
        if (room.closed || room.failure != null || (child != null && !child.process.isAlive())) {
            return Result.UNAVAILABLE;
        }
        if (room.port == 0 || child == null) return Result.STARTING;
        String ticket;
        try {
            SocketAddress origin = ((ServerListenerAccess) player.connection).fasterCreative$connection().getRemoteAddress();
            ticket = Admission.issue(child.control, player.getGameProfile(), origin);
        } catch (IOException failure) {
            FasterCreative.LOGGER.warn("Could not issue an admission for the creative sub-save", failure);
            return Result.UNAVAILABLE;
        }
        player.closeContainer();
        player.stopUsingItem();
        ((PlayerGameModeAccess) player.gameMode).fasterCreative$stopMining();
        player.setShiftKeyDown(false);
        player.setSprinting(false);
        Parked parked = new Parked(room, child, player, ticket);
        room.parked.put(username(player), parked);
        PARKED.put(player, parked);
        try {
            FasterCreative.serverSender.send(player, new ControlPacket.ToClient(ControlPacket.Signal.ENTER, room.port, ticket));
            return Result.REQUESTED;
        } catch (RuntimeException failure) {
            disconnected(player);
            FasterCreative.LOGGER.warn("Could not send the creative server admission", failure);
            return Result.UNAVAILABLE;
        }
    }

    public static Result requestReturn(ServerPlayer player) {
        if (player == null) return Result.NOT_CONNECTED_PLAYER;
        if (!isChild(player.getServer())) return DimensionSessions.leave(player);
        if (!isConnectedPlayer(player)) {
            return Result.NOT_CONNECTED_PLAYER;
        }
        if (!FasterCreative.clientSupportsSwitch.test(player)) {
            return Result.CLIENT_MOD_REQUIRED;
        }
        if (!isChild(player.getServer())) return Result.NOT_IN_CREATIVE;
        FasterCreative.serverSender.send(player, new ControlPacket.ToClient(ControlPacket.Signal.RETURN, 0, ""));
        return Result.REQUESTED;
    }

    public static void joined(Connection connection, ServerPlayer player) {
        if (isChild(player.getServer())) {
            player.setGameMode(GameType.CREATIVE);
            ChildProcess.joined(connection);
            if (FasterCreative.clientSupportsSwitch.test(player)) {
                FasterCreative.serverSender.send(player, new ControlPacket.ToClient(ControlPacket.Signal.AT_CREATIVE, 0, ""));
            }
        } else {
            Room room = ROOMS.get(player.getServer());
            if (room != null) room.returningOwners.remove(username(player));
        }
    }

    private static void release(Parked parked) {
        if (parked.released) {
            return;
        }
        parked.released = true;
        revoke(parked);
        if (!isConnectedPlayer(parked.player)) {
            disconnected(parked.player);
            return;
        }
        Room room = parked.room;
        if (room.parent.isSingleplayerOwner(parked.player.getGameProfile())) {
            room.returningOwners.put(username(parked.player), parked.player.saveWithoutId(new CompoundTag()));
        }
        try {
            FasterCreative.serverSender.send(parked.player, new ControlPacket.ToClient(ControlPacket.Signal.RETURN, 0,
                    parked.death == null ? "" : parked.death.getString(1024)));
        } catch (RuntimeException failure) {
            FasterCreative.LOGGER.debug("Could not send the creative server return notification", failure);
        } finally {
            parked.player.connection.disconnect(Component.translatable("faster_creative.returning"));
        }
    }

    public static void disconnected(ServerPlayer player) {
        Room room = ROOMS.get(player.getServer());
        if (room != null) room.removeWaiting(player);
        Parked parked = PARKED.remove(player);
        if (parked != null) {
            parked.room.parked.remove(username(player), parked);
            revoke(parked);
        }
    }

    public static void refresh(MinecraftServer server) {
        if (server.getTickCount() % 20 != 0) return;
        Room room = ROOMS.get(server);
        if (room == null) return;
        ChildLaunch child = room.child;
        if (child != null && room.registries != null && room.failure == null && room.port == 0) {
            try {
                if (!child.process.isAlive()) throw new IOException("Creative server exited with code " + child.process.exitValue());
                room.port = child.readyPort(room.registries);
                if (room.port > 0) {
                    room.progress = StartupProgress.READY;
                    FasterCreative.LOGGER.info("Creative sub-save became ready after {} ms",
                            TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - room.started));
                } else if (System.nanoTime() - room.started > TimeUnit.MINUTES.toNanos(5)) {
                    throw new IOException("The creative server did not finish starting in five minutes");
                } else if (!room.waiting.isEmpty()) {
                    room.progress = StartupProgress.latest(child.control, room.progress);
                }
            } catch (Exception failure) {
                room.failure = failure;
                FasterCreative.LOGGER.error("Creative server unavailable. See {}", child.log, failure);
                CompletableFuture.runAsync(child::stop, Util.ioPool());
            }
        } else if (child != null && room.failure == null && !child.process.isAlive()) {
            room.port = 0;
            room.failure = new IOException("Creative server exited with code " + child.process.exitValue());
            FasterCreative.LOGGER.error("Creative server exited. See {}", child.log, room.failure);
        }
        updateWaiting(room);
        if (child == null) return;
        for (Parked parked : room.parked.values()) {
            if (!parked.joined) parked.joined = Admission.joined(child.control, parked.ticket);
            if (room.failure != null || (!parked.joined && server.getTickCount() - parked.since >= 20 * 120)) {
                release(parked);
            }
        }
    }

    private static void updateWaiting(Room room) {
        if (room.waiting.isEmpty()) return;
        room.updateProgressBar();
        for (var request : room.waiting.entrySet()) {
            ServerPlayer player = request.getKey();
            if (!isConnectedPlayer(player) || !player.isAlive()
                    || !player.getItemInHand(request.getValue()).is(FasterCreative.saveItem.get())) {
                room.removeWaiting(player);
            } else if (room.failure != null || room.port != 0) {
                room.removeWaiting(player);
                showEntryResult(player, room.failure == null ? requestEnter(player) : Result.UNAVAILABLE);
            }
        }
    }

    private static void revoke(Parked parked) {
        try {
            Admission.revoke(parked.child.control, parked.ticket);
        } catch (IOException failure) {
            FasterCreative.LOGGER.debug("Could not clean up a creative server admission", failure);
        }
    }

    public static CompoundTag returningOwnerData(ServerPlayer player) {
        Room room = ROOMS.get(player.getServer());
        return room == null ? null : room.returningOwners.get(username(player));
    }

    public static void died(ServerPlayer player, Component message) {
        Parked parked = PARKED.get(player);
        if (parked == null) {
            return;
        }
        parked.death = message.copy();
        // Keep the notification on the already authenticated background connection.
        FasterCreative.serverSender.send(player, new ControlPacket.ToClient(ControlPacket.Signal.DEATH, 0, message.getString(1024)));
    }

    public static void hold(ServerPlayer player) {
        Parked parked = PARKED.get(player);
        if (parked != null && !player.isDeadOrDying() && player.level() == parked.level) {
            if (player.position().distanceToSqr(parked.position) > 0.000001) {
                player.setPos(parked.position);
            }
            player.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
            if (parked.room.parent.getTickCount() % 20 == 0) {
                player.resetLastActionTime();
            }
        }
    }

    private static String username(ServerPlayer player) {
        return player.getGameProfile().getName().toLowerCase(Locale.ROOT);
    }

    private static final class Room {
        final MinecraftServer parent;
        volatile String registries;
        final long started = System.nanoTime();
        final Map<String, Parked> parked = new ConcurrentHashMap<>();
        final Map<String, CompoundTag> returningOwners = new ConcurrentHashMap<>();
        final Map<ServerPlayer, InteractionHand> waiting = new ConcurrentHashMap<>();
        final ServerBossEvent progressBar = new ServerBossEvent(Component.empty(), BossEvent.BossBarColor.BLUE,
                BossEvent.BossBarOverlay.PROGRESS);
        volatile int progress = StartupProgress.PREPARING;
        volatile ChildLaunch child;
        volatile int port;
        volatile Throwable failure;
        volatile boolean closed;

        Room(MinecraftServer parent) {
            this.parent = parent;
        }

        void updateProgressBar() {
            int current = progress;
            progressBar.setProgress(current / 100F);
            progressBar.setName(Component.translatable("faster_creative.progress.title",
                    Component.translatable(StartupProgress.label(current))));
        }

        void removeWaiting(ServerPlayer player) {
            if (waiting.remove(player) != null) progressBar.removePlayer(player);
        }
    }

    private static final class Parked {
        final Room room;
        final ChildLaunch child;
        final ServerPlayer player;
        final String ticket;
        final net.minecraft.world.phys.Vec3 position;
        final net.minecraft.world.level.Level level;
        final int since;
        volatile boolean released;
        volatile boolean joined;
        volatile Component death;

        Parked(Room room, ChildLaunch child, ServerPlayer player, String ticket) {
            this.room = room;
            this.child = child;
            this.ticket = ticket;
            this.player = player;
            this.position = player.position();
            this.level = player.level();
            this.since = room.parent.getTickCount();
        }
    }

}
