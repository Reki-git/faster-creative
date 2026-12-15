package dev.fastercreative.mixin;

import dev.fastercreative.CreativeDimensions;
import java.util.List;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(CommandSourceStack.class)
abstract class DimensionCommandSourceMixin {
    @Inject(method = "withLevel", at = @At("HEAD"))
    private void fasterCreative$preventChangingCommandGroup(ServerLevel target, CallbackInfoReturnable<CommandSourceStack> callback) {
        var source = (CommandSourceStack) (Object) this;
        if (!CreativeDimensions.compatible(source.getLevel(), target)) {
            throw new IllegalStateException("Commands cannot cross the creative dimension boundary");
        }
    }

    @Inject(method = "broadcastToAdmins", at = @At("HEAD"), cancellable = true)
    private void fasterCreative$keepCreativeFeedbackLocal(Component message, CallbackInfo callback) {
        var source = (CommandSourceStack) (Object) this;
        if (CreativeDimensions.isCreative(source.getLevel().dimension())) callback.cancel();
    }

    @Redirect(method = "broadcastToAdmins", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/server/players/PlayerList;getPlayers()Ljava/util/List;"))
    private List<ServerPlayer> fasterCreative$filterFeedbackRecipients(PlayerList list) {
        var source = (CommandSourceStack) (Object) this;
        return list.getPlayers().stream()
                .filter(player -> CreativeDimensions.compatible(source.getLevel(), player.serverLevel())).toList();
    }
}
