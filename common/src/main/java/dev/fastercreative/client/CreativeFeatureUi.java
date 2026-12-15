package dev.fastercreative.client;

import com.mojang.serialization.Dynamic;
import dev.fastercreative.FeaturePacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.worldselection.EditGameRulesScreen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.GameRules;

public final class CreativeFeatureUi {
    private CreativeFeatureUi() {}

    public static void requestRules() {
        send(new FeaturePacket.ToServer(FeaturePacket.Action.OPEN_RULES, InteractionHand.MAIN_HAND, "", new CompoundTag()));
    }

    public static void requestReset() {
        send(new FeaturePacket.ToServer(FeaturePacket.Action.RESET_PROMPT, InteractionHand.MAIN_HAND, "", new CompoundTag()));
    }

    public static void send(FeaturePacket.ToServer packet) {
        var connection = Minecraft.getInstance().getConnection();
        if (connection != null) connection.send(new ServerboundCustomPayloadPacket(packet));
    }

    public static void receive(FeaturePacket.ToClient packet) {
        var client = Minecraft.getInstance();
        client.execute(() -> {
            if (client.level == null || !dev.fastercreative.CreativeDimensions.isCreative(client.level.dimension())) return;
            var parent = client.screen;
            switch (packet.action()) {
                case OPEN_RULES -> client.setScreen(new EditGameRulesScreen(new GameRules(new Dynamic<>(NbtOps.INSTANCE, packet.data())), result -> {
                    result.ifPresent(rules -> send(new FeaturePacket.ToServer(FeaturePacket.Action.SAVE_RULES,
                            packet.hand(), "", rules.createTag())));
                    client.setScreen(parent);
                }));
                case RESET_PROMPT -> client.setScreen(new ConfirmScreen(confirmed -> {
                    if (confirmed) {
                        client.setScreen(null);
                        send(new FeaturePacket.ToServer(FeaturePacket.Action.RESET_CONFIRM,
                                InteractionHand.MAIN_HAND, packet.value(), new CompoundTag()));
                    } else {
                        client.setScreen(parent);
                    }
                }, Component.translatable("faster_creative.reset_title"), Component.translatable("faster_creative.reset_warning"),
                        Component.translatable("faster_creative.reset"), CommonComponents.GUI_CANCEL));
                default -> { }
            }
        });
    }

}
