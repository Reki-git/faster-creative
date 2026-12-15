package dev.fastercreative.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import dev.fastercreative.CreativeDimensions;
import dev.fastercreative.client.CreativeFeatureUi;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardHandler.class)
abstract class CreativeDebugKeyMixin {
    @Shadow @Final private Minecraft minecraft;
    @Shadow private boolean handledDebugKey;

    @Inject(method = "keyPress", at = @At("HEAD"), cancellable = true)
    private void fasterCreative$toggleCreativeMode(long window, int key, int scanCode, int action, int mods, CallbackInfo callback) {
        if (window != minecraft.getWindow().getWindow() || key != GLFW.GLFW_KEY_F4 || action == GLFW.GLFW_RELEASE
                || minecraft.screen != null || minecraft.level == null
                || !CreativeDimensions.isCreative(minecraft.level.dimension())
                || !InputConstants.isKeyDown(window, GLFW.GLFW_KEY_F3)) return;
        if (action == GLFW.GLFW_PRESS) CreativeFeatureUi.toggleMode();
        handledDebugKey = true;
        callback.cancel();
    }
}
