package dev.fastercreative.mixin;

import dev.fastercreative.CreativeDimensions;
import net.minecraft.commands.CommandSourceStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;
import java.util.stream.StreamSupport;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.commands.TimeCommand;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(TimeCommand.class)
abstract class DimensionTimeMixin {
    @Redirect(method = {"addTime", "setTime"}, at = @At(value = "INVOKE", target =
            "Lnet/minecraft/server/MinecraftServer;getAllLevels()Ljava/lang/Iterable;"))
    private static Iterable<ServerLevel> fasterCreative$limitTimeChange(MinecraftServer server, CommandSourceStack source, int value) {
        if (CreativeDimensions.isCreative(source.getLevel().dimension())) return List.of(source.getLevel());
        return StreamSupport.stream(server.getAllLevels().spliterator(), false)
                .filter(level -> CreativeDimensions.compatible(source.getLevel(), level)).toList();
    }
}
