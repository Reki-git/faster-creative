package dev.fastercreative.mixin;

import dev.fastercreative.CreativeDimensions;
import java.util.function.Function;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.neoforged.neoforge.common.world.chunk.ForcedChunkManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ForcedChunkManager.class)
abstract class NeoForgeForcedChunkMixin {
    @Inject(method = "forceChunk(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/resources/ResourceLocation;Ljava/lang/Comparable;IIZZLnet/minecraft/server/level/TicketType;Ljava/util/function/Function;)Z",
            at = @At("HEAD"), cancellable = true, remap = false)
    private static void fasterCreative$rejectHiddenDimensionTickets(ServerLevel level, ResourceLocation controller,
            Comparable<?> owner, int x, int z, boolean add, boolean ticking, TicketType<?> type,
            Function<?, ?> ticketGetter, CallbackInfoReturnable<Boolean> callback) {
        if (level == null || add && CreativeDimensions.isCreative(level.dimension())) callback.setReturnValue(false);
    }
}
