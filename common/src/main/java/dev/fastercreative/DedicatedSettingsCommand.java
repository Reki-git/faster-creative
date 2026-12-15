package dev.fastercreative;

import com.mojang.brigadier.arguments.BoolArgumentType;
import java.io.IOException;
import java.nio.file.Path;
import java.util.function.UnaryOperator;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;

final class DedicatedSettingsCommand {
    private DedicatedSettingsCommand() {}

    static void register(MinecraftServer server, Path directory) {
        server.getCommands().getDispatcher().register(Commands.literal("fastercreative")
                .requires(source -> server.isDedicatedServer() && source.hasPermission(4) && source.getEntity() == null)
                .then(Commands.literal("enabled")
                        .then(Commands.argument("value", BoolArgumentType.bool())
                                .executes(context -> {
                                    boolean enabled = BoolArgumentType.getBool(context, "value");
                                    return write(context.getSource(), directory, settings -> settings.withEnabled(enabled), enabled);
                                })))
                .then(Commands.literal("owner").then(Commands.argument("player", EntityArgument.player())
                        .executes(context -> {
                            var player = EntityArgument.getPlayer(context, "player");
                            try {
                                CreativeDimensions.assignOwner(server, player.getGameProfile().getId());
                                context.getSource().sendSuccess(() -> Component.translatable(
                                        "faster_creative.owner_saved", player.getName()), false);
                                return 1;
                            } catch (IOException failure) {
                                context.getSource().sendFailure(Component.translatable("faster_creative.save_error", failure.getMessage()));
                                return 0;
                            }
                        }))));
    }

    private static int write(CommandSourceStack source, Path directory, UnaryOperator<CreativeSettings> update, Object value) {
        try {
            update.apply(CreativeSettings.read(directory)).write(directory);
            source.sendSuccess(() -> Component.translatable("faster_creative.server_saved", value), false);
            return 1;
        } catch (IOException failure) {
            source.sendFailure(Component.translatable("faster_creative.save_error", failure.getMessage()));
            return 0;
        }
    }
}
