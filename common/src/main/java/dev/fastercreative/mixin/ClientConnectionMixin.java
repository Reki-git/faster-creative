package dev.fastercreative.mixin;

import dev.fastercreative.ControlPacket;
import dev.fastercreative.client.ClientSessions;
import io.netty.channel.ChannelHandlerContext;
import net.minecraft.client.multiplayer.ClientHandshakePacketListenerImpl;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.ClientboundKeepAlivePacket;
import net.minecraft.network.protocol.common.ClientboundPingPacket;
import net.minecraft.network.protocol.common.ServerboundKeepAlivePacket;
import net.minecraft.network.protocol.common.ServerboundPongPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerCombatKillPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

@Mixin(Connection.class)
abstract class ClientConnectionMixin {
    @ModifyArgs(method = "initiateServerboundPlayConnection(Ljava/lang/String;ILnet/minecraft/network/ProtocolInfo;Lnet/minecraft/network/ProtocolInfo;Lnet/minecraft/network/ClientboundPacketListener;Z)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/network/Connection;initiateServerboundConnection(Ljava/lang/String;ILnet/minecraft/network/ProtocolInfo;Lnet/minecraft/network/ProtocolInfo;Lnet/minecraft/network/ClientboundPacketListener;Lnet/minecraft/network/protocol/handshake/ClientIntent;)V"))
    private void fasterCreative$sendAdmission(Args args) {
        if (args.get(4) instanceof ClientHandshakePacketListenerImpl listener) {
            String host = ClientSessions.handshakeHost(((ClientLoginAccess) listener).fasterCreative$serverData());
            if (host != null) args.set(0, host);
        }
    }

    @Inject(method = "channelRead0(Lio/netty/channel/ChannelHandlerContext;Lnet/minecraft/network/protocol/Packet;)V",
            at = @At("HEAD"), cancellable = true)
    private void fasterCreative$keepBackgroundConnection(ChannelHandlerContext context, Packet<?> packet,
                                                          CallbackInfo callback) {
        Connection connection = (Connection) (Object) this;
        if (!ClientSessions.isBackground(connection)) {
            return;
        }
        if (packet instanceof ClientboundKeepAlivePacket keepAlive) {
            connection.send(new ServerboundKeepAlivePacket(keepAlive.getId()));
        } else if (packet instanceof ClientboundPingPacket ping) {
            connection.send(new ServerboundPongPacket(ping.getId()));
        } else if (packet instanceof ClientboundCustomPayloadPacket custom
                && custom.payload() instanceof ControlPacket.ToClient control) {
            ClientSessions.receiveBackground(connection, control);
        } else if (packet instanceof ClientboundPlayerCombatKillPacket death) {
            ClientSessions.backgroundDeath(connection, death.message());
        }
        callback.cancel();
    }
}
