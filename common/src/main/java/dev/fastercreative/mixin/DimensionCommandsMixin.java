package dev.fastercreative.mixin;

import com.mojang.brigadier.ParseResults;
import dev.fastercreative.CreativeDimensions;
import java.util.Set;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Commands.class)
abstract class DimensionCommandsMixin {
    @Unique private static final Set<String> fasterCreative$local = Set.of(
            "fastercreative", "gamerule", "time", "weather", "difficulty", "tp", "teleport",
            "give", "clear", "kill", "summon", "setblock", "fill", "clone", "effect", "enchant",
            "spawnpoint", "setworldspawn", "locate");

    @Inject(method = "performCommand", at = @At("HEAD"), cancellable = true)
    private void fasterCreative$localCommands(ParseResults<CommandSourceStack> parsed, String input, CallbackInfo callback) {
        var source = parsed.getContext().getSource();
        if (!CreativeDimensions.isCreative(source.getLevel().dimension())) return;
        var nodes = parsed.getContext().getNodes();
        if (nodes.isEmpty()) return;
        String command = nodes.getFirst().getNode().getName();
        if (command.startsWith("minecraft:")) command = command.substring("minecraft:".length());
        if (!fasterCreative$local.contains(command)) {
            source.sendFailure(Component.translatable("faster_creative.command_boundary"));
            callback.cancel();
            return;
        }
        boolean changesSettings = switch (command) {
            case "gamerule" -> nodes.size() > 2;
            case "difficulty" -> nodes.size() > 1;
            case "time" -> nodes.size() > 1 && !nodes.get(1).getNode().getName().equals("query");
            case "weather", "setworldspawn" -> true;
            default -> false;
        };
        if (changesSettings && (!(source.getEntity() instanceof ServerPlayer player) || !CreativeDimensions.canManage(player))) {
            source.sendFailure(Component.translatable("faster_creative.reset_denied"));
            callback.cancel();
        }
    }
}
