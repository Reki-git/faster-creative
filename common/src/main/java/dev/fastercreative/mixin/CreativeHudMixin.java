package dev.fastercreative.mixin;

import dev.fastercreative.client.CreativeHud;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Gui.class)
abstract class CreativeHudMixin {
    @Inject(method = "render", at = @At("TAIL"))
    private void fasterCreative$returnHint(GuiGraphics graphics, DeltaTracker delta, CallbackInfo callback) {
        CreativeHud.render(graphics);
    }
}
