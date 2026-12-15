package dev.fastercreative.mixin;

import dev.fastercreative.CreativeDimensions;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EndPortalBlock;
import net.minecraft.world.level.block.NetherPortalBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin({NetherPortalBlock.class, EndPortalBlock.class})
abstract class DimensionPortalMixin {
    @Redirect(method = "getPortalDestination", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/server/level/ServerLevel;dimension()Lnet/minecraft/resources/ResourceKey;"))
    private ResourceKey<Level> fasterCreative$useOriginalPortalType(ServerLevel level) {
        return CreativeDimensions.portalDimension(level);
    }

    @Redirect(method = "getPortalDestination", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/server/MinecraftServer;getLevel(Lnet/minecraft/resources/ResourceKey;)Lnet/minecraft/server/level/ServerLevel;"))
    private ServerLevel fasterCreative$resolvePortalWithinGroup(MinecraftServer server, ResourceKey<Level> key,
                                                               ServerLevel origin, Entity entity, BlockPos portal) {
        return CreativeDimensions.portalTarget(origin, key);
    }
}
