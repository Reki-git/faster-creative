package dev.fastercreative;

import com.mojang.authlib.GameProfile;
import dev.fastercreative.api.FasterCreativeApi.Result;
import dev.fastercreative.mixin.DimensionPlayerListAccess;
import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundChangeDifficultyPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerAbilitiesPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoRemovePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundRespawnPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.portal.DimensionTransition;

public final class DimensionSessions {
    private static final ThreadLocal<GameProfile> CONSTRUCTING_CREATIVE = new ThreadLocal<>();
    private DimensionSessions() {}

    public static boolean creative(ServerPlayer player) {
        return PlayerRoles.creative(player);
    }

    public static boolean roleModeAllowed(ServerPlayer player, GameType mode) {
        if (RealmGuard.quarantined(player)) return mode == GameType.SPECTATOR;
        if (WorldSessions.isChild(player.getServer())) return mode == GameType.CREATIVE;
        if (!creative(player)) return true;
        return mode == GameType.CREATIVE || mode == GameType.SPECTATOR
                && CreativeDimensions.managed(player.serverLevel()) && RealmGuard.marked(player);
    }

    public static boolean constructingCreative(GameProfile profile) { return CONSTRUCTING_CREATIVE.get() == profile; }

    public static ServerPlayer createRole(MinecraftServer server, ServerLevel target, GameProfile profile, ClientInformation info) {
        profile = RoleProfiles.forRole(profile, CreativeDimensions.isCreative(target.dimension()));
        boolean creative = CreativeDimensions.isCreative(target.dimension());
        if (creative) RealmGuard.checkIdentityAvailable(server, profile);
        var previous = CONSTRUCTING_CREATIVE.get();
        if (creative) CONSTRUCTING_CREATIVE.set(profile); else CONSTRUCTING_CREATIVE.remove();
        ServerPlayer player;
        try { player = new ServerPlayer(server, target, profile, info); }
        finally { if (previous == null) CONSTRUCTING_CREATIVE.remove(); else CONSTRUCTING_CREATIVE.set(previous); }
        ((CreativeRoleAccess) player).fasterCreative$setCreativeRole(creative);
        if (creative) RealmGuard.register(player);
        return player;
    }

    public static boolean permitsTravel(Entity entity, ServerLevel target) {
        if (RealmGuard.recoveryAllowed(entity, target)) return true;
        if (entity.level() == null || target == null) return false;
        if ((CreativeDimensions.isCreative(entity.level().dimension()) || CreativeDimensions.isCreative(target.dimension()))
                && entity.level() != target) return false;
        return CreativeDimensions.compatible(entity.level(), target);
    }

    public static Result enter(ServerPlayer player) {
        if (!WorldSessions.isConnectedPlayer(player)) return Result.NOT_CONNECTED_PLAYER;
        if (creative(player)) return Result.ALREADY_IN_CREATIVE;
        var levels = CreativeDimensions.levels(player.getServer());
        return levels.isEmpty() ? Result.DISABLED : select(player, levels.getFirst());
    }

    public static Result select(ServerPlayer player, ServerLevel target) {
        if (!WorldSessions.isConnectedPlayer(player)) return Result.NOT_CONNECTED_PLAYER;
        if (!FasterCreative.clientSupportsSwitch.test(player)) return Result.CLIENT_MOD_REQUIRED;
        if (!player.isAlive()) return Result.PLAYER_NOT_ALIVE;
        if (player.isPassenger() || player.isVehicle()) return Result.DISMOUNT_REQUIRED;
        if (target == null || target.getServer() != player.getServer()) return Result.UNAVAILABLE;
        if (target == player.serverLevel()) return creative(player) ? Result.ALREADY_IN_CREATIVE : Result.REQUESTED;

        boolean toCreative = CreativeDimensions.isCreative(target.dimension());
        ServerLevel origin = player.serverLevel();
        if (!toCreative && !creative(player)) return Result.NOT_IN_CREATIVE;
        if (toCreative && CreativeDimensions.rebuilding(player.getServer())) return Result.SWITCH_IN_PROGRESS;
        if (toCreative && !CreativeDimensions.levels(player.getServer()).contains(target)) return Result.UNAVAILABLE;
        if (toCreative && creative(player)) return Result.ALREADY_IN_CREATIVE;
        return replaceRole(player, origin, target, toCreative);
    }

    public static Result leave(ServerPlayer player) {
        if (!WorldSessions.isConnectedPlayer(player)) return Result.NOT_CONNECTED_PLAYER;
        if (!creative(player) || !RealmGuard.marked(player)) return Result.NOT_IN_CREATIVE;
        return select(player, player.getServer().overworld());
    }

    static boolean canReturnForRebuild(ServerPlayer player) throws java.io.IOException {
        if (!WorldSessions.isConnectedPlayer(player) || !RealmGuard.marked(player) || RealmGuard.quarantined(player)
                || !CreativeDimensions.managed(player.serverLevel()) || !FasterCreative.clientSupportsSwitch.test(player)) {
            return false;
        }
        var overworld = player.getServer().overworld();
        return savedLevel(overworld, RoleStateStorage.readReturn(player)) != null;
    }

    static Result leaveForRebuild(ServerPlayer player) {
        if (!WorldSessions.isConnectedPlayer(player) || RealmGuard.quarantined(player)) return Result.NOT_CONNECTED_PLAYER;
        player.stopRiding();
        player.ejectPassengers();
        return replaceRole(player, player.serverLevel(), player.getServer().overworld(), false);
    }

    public static void sendRole(ServerPlayer player, boolean creative) {
        FasterCreative.serverSender.send(player, new ControlPacket.ToClient(ControlPacket.Signal.ROLE,
                creative && CreativeDimensions.canManage(player) ? 1 : 0, player.getUUID().toString()));
    }

    private static Result replaceRole(ServerPlayer player, ServerLevel origin, ServerLevel target, boolean toCreative) {
        var server = player.getServer();
        var playerList = server.getPlayerList();
        var access = (DimensionPlayerListAccess) playerList;
        ServerPlayer replacement;
        try {
            if (toCreative) RealmGuard.checkIdentityAvailable(server, player.getGameProfile());
            player.closeContainer();
            player.stopUsingItem();
            ((PlayerGameModeAccess) player.gameMode).fasterCreative$stopMining();
            if (toCreative) RoleStateStorage.captureReturn(player);
            access.fasterCreative$save(player);
            if (toCreative) CreativeDimensions.prepareSpawn(target);
            replacement = createRole(server, target, player.getGameProfile(), player.clientInformation());
            var stored = toCreative ? access.fasterCreative$playerIo().load(replacement)
                    : java.util.Optional.of(RoleStateStorage.readReturn(player));
            if (!toCreative) replacement.load(stored.orElseThrow().copy());
            ((CreativeRoleAccess) replacement).fasterCreative$setCreativeRole(toCreative);
            replacement.setUUID(PlayerRoles.storageIdentity(player.getGameProfile().getId(), toCreative));
            var savedLevel = savedLevel(target, stored.orElse(null));
            if (!toCreative && (savedLevel == null || !CreativeDimensions.compatible(target, savedLevel))) {
                throw new IllegalStateException("The original survival dimension is unavailable; return was blocked");
            }
            if (savedLevel == null || !CreativeDimensions.compatible(target, savedLevel) || toCreative && savedLevel != target) {
                replacement.moveTo(replacement.adjustSpawnLocation(target, target.getSharedSpawnPos()).getBottomCenter(),
                        target.getSharedSpawnAngle(), 0);
            } else {
                target = savedLevel;
                replacement.setServerLevel(target);
            }
            var mode = stored.map(data -> GameType.byId(data.getInt("playerGameType")))
                    .orElse(toCreative ? GameType.CREATIVE : server.getDefaultGameType());
            if (toCreative && mode != GameType.SPECTATOR) mode = GameType.CREATIVE;
            ((PlayerGameModeAccess) replacement.gameMode).fasterCreative$loadMode(mode);
            target.getChunk(replacement.blockPosition());
        } catch (RuntimeException | java.io.IOException failure) {
            FasterCreative.LOGGER.error("Could not prepare creative dimension switch for {}", player.getGameProfile().getName(), failure);
            return Result.UNAVAILABLE;
        }

        var connection = player.connection;
        var previousIdentity = player.getUUID();
        replacement.connection = connection;
        replacement.setId(player.getId());
        replacement.onUpdateAbilities();
        player.getAdvancements().stopListening();
        var previousStorage = PlayerRoles.storageIdentity(player);
        access.fasterCreative$advancements().remove(previousStorage);
        access.fasterCreative$stats().remove(previousStorage);
        origin.removePlayerImmediately(player, Entity.RemovalReason.CHANGED_DIMENSION);
        var players = access.fasterCreative$players();
        players.set(players.indexOf(player), replacement);
        access.fasterCreative$playersByUUID().remove(previousIdentity, player);
        access.fasterCreative$playersByUUID().put(replacement.getUUID(), replacement);
        connection.player = replacement;
        playerList.broadcastAll(new ClientboundPlayerInfoRemovePacket(List.of(previousIdentity)));
        playerList.broadcastAll(ClientboundPlayerInfoUpdatePacket.createPlayerInitializing(List.of(replacement)));
        sendRole(replacement, toCreative);
        connection.send(new ClientboundRespawnPacket(replacement.createCommonSpawnInfo(target), (byte) 0));
        var initialEntityData = replacement.getEntityData().getNonDefaultValues();
        if (initialEntityData != null) {
            connection.send(new ClientboundSetEntityDataPacket(replacement.getId(), initialEntityData));
        }
        connection.send(new ClientboundChangeDifficultyPacket(target.getDifficulty(), target.getLevelData().isDifficultyLocked()));
        connection.teleport(replacement.getX(), replacement.getY(), replacement.getZ(), replacement.getYRot(), replacement.getXRot());
        connection.resetPosition();
        target.addDuringTeleport(replacement);
        replacement.initInventoryMenu();
        playerList.sendLevelInfo(replacement, target);
        playerList.sendPlayerPermissionLevel(replacement);
        playerList.sendAllPlayerInfo(replacement);
        playerList.sendActivePlayerEffects(replacement);
        connection.send(new ClientboundPlayerAbilitiesPacket(replacement.getAbilities()));
        replacement.getRecipeBook().sendInitialRecipeBook(replacement);
        replacement.getAdvancements().flushDirty(replacement);
        FasterCreative.roleChanged.accept(replacement, origin);
        RealmGuard.removed(player);
        RealmGuard.accepted(replacement);
        CreativeMemoryDiagnostics.switched(server);
        return Result.REQUESTED;
    }

    private static ServerLevel savedLevel(ServerLevel group, CompoundTag data) {
        if (data == null) return null;
        var name = net.minecraft.resources.ResourceLocation.tryParse(data.getString("Dimension"));
        return name == null ? null : CreativeDimensions.accessibleLevel(group, ResourceKey.create(Registries.DIMENSION, name));
    }

}
