package dev.fastercreative;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.InteractionHand;

public final class FeaturePacket {
    private FeaturePacket() {}
    public enum Action {
        OPEN_RULES, SAVE_RULES, SELECT_STRUCTURE, STRUCTURES, NOTICE, RESET_PROMPT, RESET_CONFIRM,
        GENERATOR_SOURCES, GENERATOR_OPTIONS, GENERATOR_SELECT, GENERATOR_PREVIEW, TOGGLE_CREATIVE_MODE
    }

    private static CompoundTag readTag(RegistryFriendlyByteBuf buffer) {
        var tag = buffer.readNbt(NbtAccounter.create(1024 * 1024));
        return tag instanceof CompoundTag compound ? compound : new CompoundTag();
    }

    public record ToServer(Action action, InteractionHand hand, String value, CompoundTag data) implements CustomPacketPayload {
        public static final Type<ToServer> TYPE = new Type<>(FasterCreative.id("feature_request_v1"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ToServer> CODEC = StreamCodec.of(
                (buffer, packet) -> { buffer.writeEnum(packet.action); buffer.writeEnum(packet.hand); buffer.writeUtf(packet.value, 256); buffer.writeNbt(packet.data); },
                buffer -> new ToServer(buffer.readEnum(Action.class), buffer.readEnum(InteractionHand.class), buffer.readUtf(256), readTag(buffer)));
        @Override public Type<ToServer> type() { return TYPE; }
    }

    public record ToClient(Action action, InteractionHand hand, String value, CompoundTag data) implements CustomPacketPayload {
        public static final Type<ToClient> TYPE = new Type<>(FasterCreative.id("feature_ui_v1"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ToClient> CODEC = StreamCodec.of(
                (buffer, packet) -> { buffer.writeEnum(packet.action); buffer.writeEnum(packet.hand); buffer.writeUtf(packet.value, 256); buffer.writeNbt(packet.data); },
                buffer -> new ToClient(buffer.readEnum(Action.class), buffer.readEnum(InteractionHand.class), buffer.readUtf(256), readTag(buffer)));
        @Override public Type<ToClient> type() { return TYPE; }
    }
}
