package dev.fastercreative.mixin;

import dev.fastercreative.ChildConnectionAccess;
import dev.fastercreative.ControlPacket;
import dev.fastercreative.WorldSessions;
import io.netty.channel.ChannelHandlerContext;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.ServerboundKeepAlivePacket;
import net.minecraft.network.protocol.common.ServerboundPongPacket;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Connection.class)
abstract class ConnectionMixin implements ChildConnectionAccess {
    @Unique private String fasterCreative$ticket;

    @Override
    public void fasterCreative$setTicket(String ticket) {
        fasterCreative$ticket = ticket;
    }

    @Override
    public String fasterCreative$getTicket() {
        return fasterCreative$ticket;
    }

    @Inject(method = "channelRead0(Lio/netty/channel/ChannelHandlerContext;Lnet/minecraft/network/protocol/Packet;)V",
            at = @At("HEAD"), cancellable = true)
    private void fasterCreative$rejectBackgroundInput(ChannelHandlerContext context, Packet<?> packet,
                                                       CallbackInfo callback) {
        Connection connection = (Connection) (Object) this;
        if (!(connection.getPacketListener() instanceof ServerGamePacketListenerImpl handler)
                || !WorldSessions.parked(handler.player)) {
            return;
        }
        if (packet instanceof ServerboundKeepAlivePacket || packet instanceof ServerboundPongPacket) {
            return;
        }
        if (packet instanceof ServerboundCustomPayloadPacket payload
                && payload.payload() instanceof ControlPacket.ToServer control
                && control.request() == ControlPacket.Request.RETURN) {
            return;
        }
        callback.cancel();
    }
}
