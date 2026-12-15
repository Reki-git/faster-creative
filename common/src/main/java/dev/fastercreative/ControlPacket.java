package dev.fastercreative;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public final class ControlPacket {
    private ControlPacket() {}

    public enum Request {
        USE_MAIN_HAND, USE_OFF_HAND, RETURN
    }

    public enum Signal {
        ENTER, RETURN, AT_CREATIVE, DEATH, ROLE
    }

    public record ToServer(Request request) implements CustomPacketPayload {
        public static final Type<ToServer> TYPE = new Type<>(FasterCreative.id("request_v4"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ToServer> CODEC = StreamCodec.of(
                (buffer, packet) -> buffer.writeEnum(packet.request),
                buffer -> new ToServer(buffer.readEnum(Request.class))
        );

        @Override
        public Type<ToServer> type() {
            return TYPE;
        }
    }

    public record ToClient(Signal signal, int port, String message) implements CustomPacketPayload {
        public static final Type<ToClient> TYPE = new Type<>(FasterCreative.id("signal_v4"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ToClient> CODEC = StreamCodec.of(
                (buffer, packet) -> {
                    buffer.writeEnum(packet.signal);
                    buffer.writeVarInt(packet.port);
                    buffer.writeUtf(packet.message, 1024);
                },
                buffer -> new ToClient(buffer.readEnum(Signal.class), buffer.readVarInt(), buffer.readUtf(1024))
        );

        @Override
        public Type<ToClient> type() {
            return TYPE;
        }
    }
}
