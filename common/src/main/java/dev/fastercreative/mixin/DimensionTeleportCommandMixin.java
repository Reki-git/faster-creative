package dev.fastercreative.mixin;

import dev.fastercreative.CreativeDimensions;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import java.util.Set;
import net.minecraft.server.commands.TeleportCommand;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.RelativeMovement;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(TeleportCommand.class)
abstract class DimensionTeleportCommandMixin {
    @Redirect(method = "performTeleport", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/entity/Entity;teleportTo(Lnet/minecraft/server/level/ServerLevel;DDDLjava/util/Set;FF)Z"))
    private static boolean fasterCreative$noCreativeDimensionSwitch(Entity entity, ServerLevel target, double x, double y,
            double z, Set<RelativeMovement> relative, float yaw, float pitch) throws CommandSyntaxException {
        if (target != entity.level() && (CreativeDimensions.isCreative(target.dimension())
                || CreativeDimensions.isCreative(entity.level().dimension()))) {
            throw new SimpleCommandExceptionType(Component.translatable("faster_creative.command_boundary")).create();
        }
        return entity.teleportTo(target, x, y, z, relative, yaw, pitch);
    }
}
