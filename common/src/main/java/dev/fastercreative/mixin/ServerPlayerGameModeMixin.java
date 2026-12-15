package dev.fastercreative.mixin;

import dev.fastercreative.PlayerGameModeAccess;
import dev.fastercreative.DimensionSessions;
import dev.fastercreative.RealmGuard;
import dev.fastercreative.WorldSessions;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.level.GameType;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerPlayerGameMode.class)
abstract class ServerPlayerGameModeMixin implements PlayerGameModeAccess {
    @ModifyVariable(method = "setGameModeForPlayer", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private GameType fasterCreative$lockQuarantinedMode(GameType requested) {
        return RealmGuard.quarantined(player) ? GameType.SPECTATOR : requested;
    }

    @Inject(method = "getGameModeForPlayer", at = @At("HEAD"), cancellable = true)
    private void fasterCreative$quarantinedMode(CallbackInfoReturnable<GameType> callback) {
        if (RealmGuard.quarantined(player)) callback.setReturnValue(GameType.SPECTATOR);
    }

    @Inject(method = {"isCreative", "isSurvival"}, at = @At("HEAD"), cancellable = true)
    private void fasterCreative$quarantinedHasNoBuildMode(CallbackInfoReturnable<Boolean> callback) {
        if (RealmGuard.quarantined(player)) callback.setReturnValue(false);
    }

    @Inject(method = "destroyBlock", at = @At("HEAD"), cancellable = true)
    private void fasterCreative$noQuarantinedBlockBreaking(BlockPos pos, CallbackInfoReturnable<Boolean> callback) {
        if (RealmGuard.quarantined(player)) callback.setReturnValue(false);
    }
    @Shadow protected abstract void setGameModeForPlayer(GameType mode, GameType previousMode);
    @Shadow protected ServerLevel level;
    @Shadow @Final protected ServerPlayer player;
    @Shadow private boolean isDestroyingBlock;
    @Shadow private BlockPos destroyPos;
    @Shadow private boolean hasDelayedDestroy;
    @Shadow private BlockPos delayedDestroyPos;

    @Override
    public void fasterCreative$loadMode(GameType mode) {
        setGameModeForPlayer(mode, null);
    }

    @Override
    public void fasterCreative$stopMining() {
        if (isDestroyingBlock) {
            level.destroyBlockProgress(player.getId(), destroyPos, -1);
            isDestroyingBlock = false;
        }
        if (hasDelayedDestroy) {
            level.destroyBlockProgress(player.getId(), delayedDestroyPos, -1);
            hasDelayedDestroy = false;
        }
    }

    @Inject(method = "changeGameModeForPlayer", at = @At("HEAD"), cancellable = true)
    private void fasterCreative$rejectNonCreative(GameType gameMode, CallbackInfoReturnable<Boolean> callback) {
        if (RealmGuard.quarantined(player)) {
            if (gameMode != GameType.SPECTATOR) callback.setReturnValue(false);
        } else if (gameMode != GameType.CREATIVE && (WorldSessions.isChild(player.getServer()) || DimensionSessions.creative(player))) {
            callback.setReturnValue(false);
        }
    }
}
