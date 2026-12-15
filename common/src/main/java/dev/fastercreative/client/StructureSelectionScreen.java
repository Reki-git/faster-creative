package dev.fastercreative.client;

import dev.fastercreative.FeaturePacket;
import dev.fastercreative.StructureNames;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;

public final class StructureSelectionScreen extends Screen {
    private final Screen parent;
    private final List<String> choices = new ArrayList<>();
    private final Function<String, Component> display;
    private final Consumer<String> selected;
    private final boolean closeOnChoose;
    private StructureList list;
    private Button choose;

    public StructureSelectionScreen(Screen parent, InteractionHand hand, CompoundTag data) {
        this(parent, Component.translatable("faster_creative.structure_selection"), data, "structures",
                StructureNames::display, id -> CreativeFeatureUi.send(new FeaturePacket.ToServer(
                        FeaturePacket.Action.SELECT_STRUCTURE, hand, id, new CompoundTag())), true);
    }

    StructureSelectionScreen(Screen parent, Component title, CompoundTag data, String key,
                             Function<String, Component> display, Consumer<String> selected, boolean closeOnChoose) {
        super(title);
        this.parent = parent;
        this.display = display;
        this.selected = selected;
        this.closeOnChoose = closeOnChoose;
        var names = data.getList(key, Tag.TAG_STRING);
        for (int i = 0; i < names.size(); i++) choices.add(names.getString(i));
    }

    @Override
    protected void init() {
        var search = addRenderableWidget(new EditBox(font, width / 2 - Math.min(200, (width - 32) / 2), 32,
                Math.min(400, width - 32), 20, Component.translatable("faster_creative.structure_search")));
        search.setHint(Component.translatable("faster_creative.structure_search"));
        list = addRenderableWidget(new StructureList());
        choose = addRenderableWidget(Button.builder(Component.translatable("faster_creative.structure_choose"), button -> {
            var selected = list.getSelected();
            if (selected != null) {
                this.selected.accept(selected.id);
                if (closeOnChoose) onClose();
            }
        }).bounds(width / 2 - 120, height - 28, 118, 20).build());
        choose.active = false;
        addRenderableWidget(Button.builder(Component.translatable("gui.cancel"), button -> onClose())
                .bounds(width / 2 + 2, height - 28, 118, 20).build());
        search.setResponder(list::filter);
        list.filter("");
        setInitialFocus(search);
    }

    @Override public void onClose() { minecraft.setScreen(parent); }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics, mouseX, mouseY, partialTick);
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.drawCenteredString(font, title, width / 2, 12, 0xFFFFFFFF);
    }

    private final class StructureList extends ObjectSelectionList<Row> {
        StructureList() { super(StructureSelectionScreen.this.minecraft, StructureSelectionScreen.this.width,
                StructureSelectionScreen.this.height - 100, 60, 34); }
        void filter(String value) {
            clearEntries();
            setSelected(null);
            choose.active = false;
            String query = value.toLowerCase(Locale.ROOT);
            for (String id : choices) if (id.toLowerCase(Locale.ROOT).contains(query)
                    || display.apply(id).getString().toLowerCase(Locale.ROOT).contains(query)) addEntry(new Row(id));
        }
        @Override public int getRowWidth() { return Math.min(420, StructureSelectionScreen.this.width - 36); }
    }

    private final class Row extends ObjectSelectionList.Entry<Row> {
        private final String id;
        Row(String id) { this.id = id; }
        @Override public Component getNarration() { return display.apply(id); }
        @Override public boolean mouseClicked(double x, double y, int button) {
            if (button != 0) return false;
            list.setSelected(this);
            choose.active = true;
            return true;
        }
        @Override
        public void render(GuiGraphics graphics, int index, int y, int x, int rowWidth, int rowHeight,
                           int mouseX, int mouseY, boolean hovered, float partialTick) {
            graphics.drawString(font, display.apply(id), x + 5, y + 3, 0xFFFFFFFF);
            graphics.drawString(font, id, x + 5, y + 16, 0xFF999999);
        }
    }
}
