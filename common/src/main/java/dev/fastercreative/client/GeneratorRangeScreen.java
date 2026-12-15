package dev.fastercreative.client;

import dev.fastercreative.GenerationRange;
import java.util.function.IntConsumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

final class GeneratorRangeScreen extends Screen {
    private final Screen parent;
    private final IntConsumer select;
    private String value;

    GeneratorRangeScreen(Screen parent, int previous, IntConsumer select) {
        super(Component.translatable("faster_creative.generator_size"));
        this.parent = parent;
        this.select = select;
        value = Integer.toString(GenerationRange.validSize(previous) ? previous : GenerationRange.DEFAULT_SIZE);
    }

    @Override
    protected void init() {
        int x = width / 2;
        int y = height / 2;
        var input = addRenderableWidget(new EditBox(font, x - 50, y - 10, 100, 20, title));
        input.setMaxLength(2);
        input.setFilter(text -> text.chars().allMatch(ch -> ch >= '0' && ch <= '9'));
        input.setValue(value);
        var confirm = addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> select.accept(size()))
                .bounds(x - 104, y + 35, 102, 20).build());
        confirm.active = GenerationRange.validSize(size());
        input.setResponder(text -> {
            value = text;
            confirm.active = GenerationRange.validSize(size());
        });
        addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, button -> onClose())
                .bounds(x + 2, y + 35, 102, 20).build());
        setInitialFocus(input);
    }

    private int size() { return value.isEmpty() ? 0 : Integer.parseInt(value); }

    @Override public void onClose() { minecraft.setScreen(parent); }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics, mouseX, mouseY, partialTick);
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.drawCenteredString(font, title, width / 2, height / 2 - 39, 0xFFFFFF);
        var size = size();
        var label = GenerationRange.validSize(size) ? Component.translatable("faster_creative.generator_size_display", size, size)
                : Component.translatable("faster_creative.generator_size_hint", GenerationRange.MAX_SIZE);
        graphics.drawCenteredString(font, label, width / 2, height / 2 + 17, 0xAAAAAA);
    }
}
