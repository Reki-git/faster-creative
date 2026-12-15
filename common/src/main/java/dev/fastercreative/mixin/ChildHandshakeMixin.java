package dev.fastercreative.mixin;

import dev.fastercreative.Admission;
import dev.fastercreative.ChildConnectionAccess;
import dev.fastercreative.WorldSessions;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.handshake.ClientIntentionPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerHandshakePacketListenerImpl;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerHandshakePacketListenerImpl.class)
abstract class ChildHandshakeMixin {
    @Shadow @Final private Connection connection;
    @Shadow @Final private MinecraftServer server;

    @Inject(method = "beginLogin", at = @At("HEAD"))
    private void fasterCreative$readAdmission(ClientIntentionPacket packet, boolean transferred, CallbackInfo callback) {
        if (WorldSessions.isChild(server)) {
            ((ChildConnectionAccess) connection).fasterCreative$setTicket(Admission.fromHandshake(packet.hostName()));
        }
    }
}
