package dev.fastercreative.mixin;

import com.mojang.brigadier.context.CommandContext;
import dev.fastercreative.CreativeDimensions;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.DimensionArgument;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(DimensionArgument.class)
abstract class DimensionArgumentMixin {
    @Redirect(method = "getDimension", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/server/MinecraftServer;getLevel(Lnet/minecraft/resources/ResourceKey;)Lnet/minecraft/server/level/ServerLevel;"))
    private static ServerLevel fasterCreative$resolveCommandDimension(MinecraftServer server, ResourceKey<Level> key,
            CommandContext<CommandSourceStack> context, String argument) {
        return CreativeDimensions.accessibleLevel(context.getSource().getLevel(), key);
    }
}
