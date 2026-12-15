package dev.fastercreative.mixin;

import dev.fastercreative.client.ClientSessions;
import dev.fastercreative.client.CreativeFeatureUi;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.layouts.GridLayout;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.LocalCapture;

@Mixin(PauseScreen.class)
abstract class PauseScreenMixin extends Screen {
    @Shadow private Button disconnectButton;

    protected PauseScreenMixin(Component title) {
        super(title);
    }

    @Inject(method = "createPauseMenu", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/client/gui/layouts/GridLayout;arrangeElements()V"), locals = LocalCapture.CAPTURE_FAILHARD)
    private void fasterCreative$creativeButtons(CallbackInfo callback, GridLayout grid, GridLayout.RowHelper row) {
        if (ClientSessions.creative() && disconnectButton != null) {
            disconnectButton.setMessage(Component.translatable("faster_creative.return"));
        }
        if (ClientSessions.canManageCreative()) {
            row.addChild(Button.builder(Component.translatable("faster_creative.rules"),
                    button -> CreativeFeatureUi.requestRules()).width(98).build());
            row.addChild(Button.builder(Component.translatable("faster_creative.reset"),
                    button -> CreativeFeatureUi.requestReset()).width(98).build());
        }
    }

    @Inject(method = "onDisconnect", at = @At("HEAD"), cancellable = true)
    private void fasterCreative$returnToMain(CallbackInfo callback) {
        if (ClientSessions.creative()) {
            ClientSessions.requestReturn();
            callback.cancel();
        }
    }
}
