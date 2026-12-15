package dev.fastercreative.mixin;

import dev.fastercreative.client.ClientSessions;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin({ConnectScreen.class, ReceivingLevelScreen.class})
abstract class LoadingScreenMixin {
    @ModifyArg(method = "render", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/client/gui/GuiGraphics;drawCenteredString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;III)V"),
            index = 1)
    private Component fasterCreative$showTransferLabel(Component vanillaLabel) {
        Component label = ClientSessions.loadingLabel();
        return label == null ? vanillaLabel : label;
    }
}
