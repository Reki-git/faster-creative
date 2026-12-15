package dev.fastercreative.mixin;

import dev.fastercreative.ChildProcess;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.LoadingOverlay;
import net.minecraft.server.packs.resources.ReloadInstance;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LoadingOverlay.class)
abstract class BackgroundLoadingOverlayMixin {
    @Shadow @Final private ReloadInstance reload;

    @Inject(method = "render", at = @At("HEAD"))
    private void fasterCreative$reportReloadProgress(GuiGraphics graphics, int mouseX, int mouseY, float delta, CallbackInfo callback) {
        if (ChildProcess.backgroundClient()) ChildProcess.reportResourceProgress(reload.getActualProgress());
    }
}
