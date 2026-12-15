package dev.fastercreative.mixin;

import dev.fastercreative.CreativeDimensions;
import java.util.List;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.selector.EntitySelector;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntitySelector.class)
abstract class DimensionSelectorMixin {
    @Redirect(method = "findEntities", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/server/MinecraftServer;getAllLevels()Ljava/lang/Iterable;"))
    private Iterable<ServerLevel> fasterCreative$searchLocalLevels(MinecraftServer server, CommandSourceStack source) {
        return CreativeDimensions.accessibleLevels(source.getLevel());
    }

    @Redirect(method = "findPlayers", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/server/players/PlayerList;getPlayers()Ljava/util/List;"))
    private List<ServerPlayer> fasterCreative$searchLocalPlayers(PlayerList list, CommandSourceStack source) {
        return list.getPlayers().stream().filter(player -> CreativeDimensions.compatible(source.getLevel(), player.serverLevel())).toList();
    }

    @Inject(method = "findEntities", at = @At("RETURN"), cancellable = true)
    private void fasterCreative$filterEntities(CommandSourceStack source, CallbackInfoReturnable<List<? extends Entity>> callback) {
        var result = callback.getReturnValue();
        if (result.stream().anyMatch(entity -> !CreativeDimensions.compatible(source.getLevel(), entity.level()))) {
            callback.setReturnValue(result.stream().filter(entity -> CreativeDimensions.compatible(source.getLevel(), entity.level())).toList());
        }
    }

    @Inject(method = "findPlayers", at = @At("RETURN"), cancellable = true)
    private void fasterCreative$filterPlayers(CommandSourceStack source, CallbackInfoReturnable<List<ServerPlayer>> callback) {
        var result = callback.getReturnValue();
        if (result.stream().anyMatch(player -> !CreativeDimensions.compatible(source.getLevel(), player.level()))) {
            callback.setReturnValue(result.stream().filter(player -> CreativeDimensions.compatible(source.getLevel(), player.level())).toList());
        }
    }
}
