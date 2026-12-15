package dev.fastercreative.mixin;

import dev.fastercreative.WorldSessions;
import dev.fastercreative.CreativeDimensions;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerChunkCache.class)
abstract class ServerChunkCacheMixin {
    @Shadow @Final private ServerLevel level;

    @Inject(method = "addRegionTicket(Lnet/minecraft/server/level/TicketType;Lnet/minecraft/world/level/ChunkPos;ILjava/lang/Object;)V",
            at = @At("HEAD"), cancellable = true)
    private <T> void fasterCreative$noCreativeSpawnTickets(TicketType<T> type, ChunkPos pos, int radius, T owner,
                                                            CallbackInfo callback) {
        if (type == TicketType.START && (WorldSessions.isChild(level.getServer()) || CreativeDimensions.isCreative(level.dimension()))) {
            callback.cancel();
        }
    }
}
