package dev.fastercreative.mixin;

import dev.fastercreative.CreativeDimensions;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.network.protocol.game.ClientboundChangeDifficultyPacket;
import net.minecraft.server.commands.DifficultyCommand;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.storage.PrimaryLevelData;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(DifficultyCommand.class)
abstract class DimensionDifficultyMixin {
    @Inject(method = "setDifficulty", at = @At("HEAD"), cancellable = true)
    private static void fasterCreative$localDifficulty(CommandSourceStack source, Difficulty difficulty,
                                                       CallbackInfoReturnable<Integer> callback) {
        var level = source.getLevel();
        if (!CreativeDimensions.isCreative(level.dimension())) return;
        if (level.getLevelData() instanceof PrimaryLevelData data) {
            data.setDifficulty(difficulty);
            level.setSpawnSettings(difficulty != Difficulty.PEACEFUL, true);
            for (var player : level.players()) {
                player.connection.send(new ClientboundChangeDifficultyPacket(difficulty, data.isDifficultyLocked()));
            }
            source.sendSuccess(() -> Component.translatable("commands.difficulty.success", difficulty.getDisplayName()), false);
        }
        callback.setReturnValue(0);
    }
}
