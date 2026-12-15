package dev.fastercreative.client;

import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.fastercreative.CreativeDimensions;
import dev.fastercreative.GenerationRange;
import dev.fastercreative.GeneratorItem;
import dev.fastercreative.StructureBuilderItem;
import java.util.OptionalDouble;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.AABB;

public final class GeneratorOutline {
    private record Outline(ClientLevel level, InteractionHand hand, AABB box, boolean structure, long expires) {}
    private static final MultiBufferSource.BufferSource BUFFER = MultiBufferSource.immediate(new ByteBufferBuilder(4096));
    private static Outline selected;

    private GeneratorOutline() {}

    static void receive(InteractionHand hand, CompoundTag data, ClientLevel level) {
        var box = data.getIntArray("bounds");
        selected = box.length == 6 ? new Outline(level, hand,
                new AABB(box[0], box[1] + 0.04, box[2], box[3] + 1.0, box[4] + 1.0, box[5] + 1.0),
                data.getBoolean("structure"), data.getLong("expires")) : null;
    }

    public static void render(PoseStack poses, Camera camera) {
        var client = Minecraft.getInstance();
        var player = client.player;
        if (poses == null || player == null || client.level == null || !CreativeDimensions.isCreative(client.level.dimension())) {
            selected = null;
            return;
        }
        if (selected != null && (selected.level() != client.level || client.level.getGameTime() > selected.expires()
                || (selected.structure() && !(player.getItemInHand(selected.hand()).getItem() instanceof StructureBuilderItem)))) {
            selected = null;
        }
        var outline = selected == null ? null : selected.box();
        if (outline == null && player.isCreative()) {
            int size = GeneratorItem.terrainSize(player.getMainHandItem());
            if (size == 0) size = GeneratorItem.terrainSize(player.getOffhandItem());
            if (size > 0) {
                var range = GenerationRange.centered(player.blockPosition(), size);
                double y = player.getY() + 0.06;
                outline = new AABB(range.minX(), y, range.minZ(), range.maxX() + 1.0, y + 0.7, range.maxZ() + 1.0);
            }
        }
        if (outline == null) return;
        var view = camera.getPosition();
        var type = OutlineLines.TYPE;
        LevelRenderer.renderLineBox(poses, BUFFER.getBuffer(type), outline.move(-view.x, -view.y, -view.z),
                0.31F, 0.96F, 0.76F, 0.9F);
        BUFFER.endBatch(type);
    }

    private static final class OutlineLines extends RenderStateShard {
        private static final RenderType TYPE = RenderType.create("faster_creative_generator_outline",
                DefaultVertexFormat.POSITION_COLOR_NORMAL, VertexFormat.Mode.LINES, 4096,
                RenderType.CompositeState.builder().setShaderState(RENDERTYPE_LINES_SHADER)
                        .setLineState(new LineStateShard(OptionalDouble.of(2.5))).setCullState(NO_CULL)
                        .setTransparencyState(TRANSLUCENT_TRANSPARENCY).setDepthTestState(NO_DEPTH_TEST)
                        .setWriteMaskState(COLOR_WRITE).createCompositeState(false));
        private OutlineLines() { super("faster_creative_generator_outline", () -> {}, () -> {}); }
    }
}
