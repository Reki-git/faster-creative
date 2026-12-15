package dev.fastercreative.client;

import dev.fastercreative.CreativeDimensions;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

public final class CreativeHud {
    private static final Component RETURN_HINT = Component.translatable("faster_creative.return_hint");
    private static java.lang.ref.WeakReference<net.minecraft.client.multiplayer.ClientLevel> lastLevel = new java.lang.ref.WeakReference<>(null);
    private static long enteredAt;

    private CreativeHud() {}

    public static void render(GuiGraphics graphics) {
        var client = Minecraft.getInstance();
        if (client.level == null || !CreativeDimensions.isCreative(client.level.dimension())) {
            lastLevel.clear();
            return;
        }
        if (lastLevel.get() != client.level) {
            lastLevel = new java.lang.ref.WeakReference<>(client.level);
            enteredAt = System.nanoTime();
        }
        if (client.screen != null || client.options.hideGui || System.nanoTime() - enteredAt >= 5_000_000_000L) return;
        int center = graphics.guiWidth() / 2;
        int textY = Math.max(12, graphics.guiHeight() - 88);
        int halfWidth = (client.font.width(RETURN_HINT) + 24) / 2;
        graphics.fill(center - halfWidth, textY - 5, center + halfWidth, textY + 13, 0xB0202923);
        graphics.fill(center - halfWidth, textY - 5, center - halfWidth + 2, textY + 13, 0xFF8BCC8B);
        graphics.drawCenteredString(client.font, RETURN_HINT, center, textY, 0xFFFFFFFF);
    }
}
