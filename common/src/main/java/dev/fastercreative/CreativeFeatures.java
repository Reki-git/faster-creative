package dev.fastercreative;

import com.mojang.serialization.Dynamic;
import java.util.UUID;
import net.minecraft.Util;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.storage.LevelResource;

public final class CreativeFeatures {
    private record ResetConfirmation(String token, long expiresAt) {}
    private static final WeakPlayerMap<ResetConfirmation> RESETS = new WeakPlayerMap<>();

    private CreativeFeatures() {}

    public static boolean allowed(ServerPlayer player) {
        return activeRole(player) && player.isCreative();
    }

    private static boolean activeRole(ServerPlayer player) {
        return WorldSessions.isConnectedPlayer(player) && player.isAlive() && !RealmGuard.quarantined(player)
                && RealmGuard.marked(player)
                && CreativeDimensions.managed(player.serverLevel())
                && player.getUUID().equals(PlayerRoles.storageIdentity(player.getGameProfile().getId(), true));
    }

    public static void handle(ServerPlayer player, FeaturePacket.ToServer packet) {
        if (!activeRole(player)) return;
        boolean settings = switch (packet.action()) {
            case OPEN_RULES, SAVE_RULES, RESET_PROMPT, RESET_CONFIRM -> true;
            default -> false;
        };
        if (settings && !CreativeDimensions.canManage(player)) {
            player.sendSystemMessage(Component.translatable("faster_creative.reset_denied"));
            return;
        }
        if (!settings && packet.action() != FeaturePacket.Action.TOGGLE_CREATIVE_MODE && !player.isCreative()) return;
        try {
            switch (packet.action()) {
                case OPEN_RULES -> FasterCreative.featureSender.accept(player, new FeaturePacket.ToClient(
                        FeaturePacket.Action.OPEN_RULES, packet.hand(), "", player.serverLevel().getGameRules().createTag()));
                case SAVE_RULES -> {
                    var rules = new GameRules(new Dynamic<>(NbtOps.INSTANCE, packet.data()));
                    rules.getRule(GameRules.RULE_SPAWN_CHUNK_RADIUS).set(0, null);
                    var root = player.getServer().getWorldPath(LevelResource.ROOT);
                    CreativeSettings.read(root).withRules(rules.createTag()).write(root);
                    player.serverLevel().getGameRules().assignFrom(rules, null);
                    CreativeDimensions.rulesConfigured(player.serverLevel(), rules.createTag());
                    player.sendSystemMessage(Component.translatable("faster_creative.rules_saved"));
                }
                case GENERATOR_OPTIONS -> GeneratorItem.options(player, packet.hand(), packet.value());
                case GENERATOR_SELECT -> GeneratorItem.select(player, packet.hand(), packet.value(), packet.data());
                case TOGGLE_CREATIVE_MODE -> toggleMode(player);
                case RESET_PROMPT -> requestReset(player);
                case RESET_CONFIRM -> confirmReset(player, packet.value());
                default -> { }
            }
        } catch (java.io.IOException | IllegalArgumentException failure) {
            FasterCreative.LOGGER.error("Could not update the creative dimension's options", failure);
            player.sendSystemMessage(Component.translatable("faster_creative.save_error", failure.getMessage()));
        }
    }

    private static void toggleMode(ServerPlayer player) {
        if (player.isSpectator()) {
            var body = player.getDimensions(Pose.STANDING).makeBoundingBox(player.position());
            if (!player.serverLevel().noCollision(player, body)) {
                player.displayClientMessage(Component.translatable("faster_creative.mode_obstructed"), true);
                return;
            }
            player.setCamera(player);
            player.setGameMode(GameType.CREATIVE);
        } else if (player.isCreative()) {
            player.closeContainer();
            player.stopUsingItem();
            ((PlayerGameModeAccess) player.gameMode).fasterCreative$stopMining();
            player.setGameMode(GameType.SPECTATOR);
        }
    }

    private static void requestReset(ServerPlayer player) {
        var token = UUID.randomUUID().toString();
        RESETS.put(player, new ResetConfirmation(token, Util.getMillis() + 60_000));
        FasterCreative.featureSender.accept(player, new FeaturePacket.ToClient(
                FeaturePacket.Action.RESET_PROMPT, InteractionHand.MAIN_HAND, token, new CompoundTag()));
    }

    private static void confirmReset(ServerPlayer player, String token) {
        var confirmation = RESETS.get(player);
        RESETS.remove(player);
        if (confirmation == null || !confirmation.token().equals(token) || confirmation.expiresAt() < Util.getMillis()) {
            player.sendSystemMessage(Component.translatable("faster_creative.reset_expired"));
            return;
        }
        try {
            if (!CreativeDimensions.rebuild(player)) {
                player.connection.player.sendSystemMessage(Component.translatable("faster_creative.reset_blocked"));
            }
        } catch (java.io.IOException | RuntimeException failure) {
            FasterCreative.LOGGER.error("Could not rebuild the creative dimension", failure);
            player.connection.player.sendSystemMessage(Component.translatable("faster_creative.reset_failed"));
        }
    }

}
