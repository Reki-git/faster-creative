package dev.fastercreative.mixin;

import dev.fastercreative.CreativeDimensions;
import net.minecraft.commands.CommandSourceStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.commands.WeatherCommand;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(WeatherCommand.class)
abstract class DimensionWeatherMixin {
    @Redirect(method = {"setClear", "setRain", "setThunder"}, at = @At(value = "INVOKE", target =
            "Lnet/minecraft/server/MinecraftServer;overworld()Lnet/minecraft/server/level/ServerLevel;"))
    private static ServerLevel fasterCreative$localWeather(MinecraftServer server, CommandSourceStack source, int duration) {
        return CreativeDimensions.isCreative(source.getLevel().dimension()) ? source.getLevel() : server.overworld();
    }
}
