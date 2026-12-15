package dev.fastercreative;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

public final class GeneratorItem extends Item {
    private record Selection(ResourceLocation dimension, ResourceLocation choice, int size) {}
    private record Preview(ServerLevel level, InteractionHand hand, ItemStack item, Selection selection, BlockPos pos, Direction face,
                           CreativeStructures.Plan plan, long expires) {}
    private static final WeakPlayerMap<Preview> PREVIEWS = new WeakPlayerMap<>();

    public GeneratorItem() {
        super(generatorProperties());
    }

    static Properties generatorProperties() {
        return new Properties().stacksTo(1).component(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer server) use(server, hand, null, null);
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide());
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (context.getPlayer() instanceof ServerPlayer player) {
            use(player, context.getHand(), context.getClickedPos(), context.getClickedFace());
        }
        return InteractionResult.sidedSuccess(context.getLevel().isClientSide());
    }

    static void use(ServerPlayer player, InteractionHand hand, BlockPos position, Direction face) {
        if (!CreativeFeatures.allowed(player)) {
            tell(player, "faster_creative.structure_creative_only");
            return;
        }
        var item = player.getItemInHand(hand);
        boolean biome = item.getItem() instanceof GeneratorItem;
        var level = player.serverLevel();
        var selected = selection(item);
        if (selected == null || player.isShiftKeyDown()) {
            clearPreview(player, hand);
            open(player, hand, biome);
            return;
        }
        var source = GeneratedRegions.source(level, selected.dimension());
        if (!valid(player, source, selected.choice(), biome)) {
            tell(player, "faster_creative.generator_unavailable");
            return;
        }
        if (biome) {
            var range = GenerationRange.centered(player.blockPosition(), selected.size());
            var border = level.getWorldBorder();
            if (!border.isWithinBounds(new BlockPos(range.minX(), player.getBlockY(), range.minZ()))
                    || !border.isWithinBounds(new BlockPos(range.maxX(), player.getBlockY(), range.maxZ()))) {
                tell(player, "faster_creative.generator_outside");
                return;
            }
            if (GeneratedRegions.get(level).enqueue(range, new GeneratedRegions.Profile(selected.dimension(), selected.choice()), player.getUUID())) {
                outline(player, hand, range.outline(player.getBlockY(), player.getBlockY() + 1), false);
                tell(player, "faster_creative.generator_range_queued", selected.size());
            } else {
                tell(player, "faster_creative.generator_busy");
            }
            return;
        }
        if (position == null) {
            tell(player, "faster_creative.generator_aim");
            return;
        }
        try {
            var previous = PREVIEWS.get(player);
            if (previous != null && previous.level() == level && previous.hand() == hand && previous.item() == item
                    && previous.selection().equals(selected) && previous.pos().equals(position) && previous.face() == face
                    && previous.expires() >= level.getGameTime()) {
                CreativeStructures.enqueue(player, previous.plan(), new GeneratedRegions.Profile(selected.dimension(), null), selected.choice());
                clearPreview(player, hand);
                tell(player, "faster_creative.structure_queued");
            } else {
                clearPreview(player, hand);
                var plan = CreativeStructures.prepare(level, source, selected.choice(), position.relative(face));
                PREVIEWS.put(player, new Preview(level, hand, item, selected, position.immutable(), face, plan, level.getGameTime() + 400));
                outline(player, hand, plan.bounds(), true);
                tell(player, "faster_creative.generator_confirm");
            }
        } catch (CreativeStructures.Rejected failure) {
            tell(player, failure.getMessage());
        } catch (RuntimeException failure) {
            FasterCreative.LOGGER.error("Could not prepare creative structure {}", selected.choice(), failure);
            tell(player, "faster_creative.structure_failed");
        }
    }

    public static void tickPreviews(ServerLevel level) {
        for (var player : level.players()) {
            var preview = PREVIEWS.get(player);
            if (preview != null && (preview.level() != level || preview.item() != player.getItemInHand(preview.hand())
                    || !player.isCreative() || level.getGameTime() > preview.expires())) {
                clearPreview(player, preview.hand());
            }
        }
    }

    private static void open(ServerPlayer player, InteractionHand hand, boolean biome) {
        var data = new CompoundTag();
        var choices = new ListTag();
        // A connected player requests the list after world loading. Use the live registries on every request.
        for (var level : player.getServer().getAllLevels()) {
            if (!CreativeDimensions.isCreative(level.dimension()) && (!biome || CreativeTerrain.supported(level, true))) {
                choices.add(StringTag.valueOf(level.dimension().location().toString()));
            }
        }
        data.put("choices", choices);
        data.putBoolean("biome_tool", biome);
        send(player, FeaturePacket.Action.GENERATOR_SOURCES, hand, "", data);
    }

    static void options(ServerPlayer player, InteractionHand hand, String value) {
        var item = player.getItemInHand(hand).getItem();
        boolean biome = item instanceof GeneratorItem;
        if (!biome && !(item instanceof StructureBuilderItem)) return;
        var id = ResourceLocation.tryParse(value);
        var source = id == null ? null : GeneratedRegions.source(player.serverLevel(), id);
        if (source == null || biome && !CreativeTerrain.supported(source, true)) {
            tell(player, "faster_creative.generator_unavailable");
            return;
        }
        var possible = source.getChunkSource().getGenerator().getBiomeSource().possibleBiomes();
        var choices = new ListTag();
        if (biome) {
            possible.stream().flatMap(holder -> holder.unwrapKey().stream()).map(key -> key.location()).sorted()
                    .forEach(key -> choices.add(StringTag.valueOf(key.toString())));
        } else {
            var structures = player.registryAccess().registryOrThrow(Registries.STRUCTURE);
            structures.keySet().stream().sorted().filter(key -> possible.stream().anyMatch(structures.get(key).biomes()::contains))
                    .forEach(key -> choices.add(StringTag.valueOf(key.toString())));
        }
        var data = new CompoundTag();
        data.putBoolean("biome_tool", biome);
        data.putInt("size", terrainSize(player.getItemInHand(hand)));
        data.put("choices", choices);
        send(player, FeaturePacket.Action.GENERATOR_OPTIONS, hand, id.toString(), data);
    }

    static void select(ServerPlayer player, InteractionHand hand, String value, CompoundTag choice) {
        var item = player.getItemInHand(hand);
        boolean biome = item.getItem() instanceof GeneratorItem;
        if (!biome && !(item.getItem() instanceof StructureBuilderItem)) return;
        var dimension = ResourceLocation.tryParse(value);
        var id = ResourceLocation.tryParse(choice.getString("choice"));
        int size = choice.contains("size") ? choice.getInt("size") : GenerationRange.DEFAULT_SIZE;
        var source = dimension == null ? null : GeneratedRegions.source(player.serverLevel(), dimension);
        if (!valid(player, source, id, biome) || biome && !GenerationRange.validSize(size)) {
            tell(player, "faster_creative.generator_unavailable");
            return;
        }
        var data = item.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        data.putString("dimension", dimension.toString());
        data.putString("choice", id.toString());
        if (biome) data.putInt("size", size);
        item.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
        player.getInventory().setChanged();
        player.containerMenu.broadcastChanges();
        clearPreview(player, hand);
        tell(player, "faster_creative.generator_selected");
    }

    private static boolean valid(ServerPlayer player, ServerLevel source, ResourceLocation choice, boolean biome) {
        if (source == null || choice == null || biome && !CreativeTerrain.supported(source, true)) return false;
        var possible = source.getChunkSource().getGenerator().getBiomeSource().possibleBiomes();
        if (biome) return possible.stream().anyMatch(holder -> holder.is(choice));
        var structure = player.registryAccess().registryOrThrow(Registries.STRUCTURE).get(choice);
        return structure != null && possible.stream().anyMatch(structure.biomes()::contains);
    }

    private static Selection selection(ItemStack stack) {
        var data = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        String dimension = data.getString("dimension");
        String choice = data.getString("choice");
        var source = dimension.isBlank() ? null : ResourceLocation.tryParse(dimension);
        var selected = choice.isBlank() ? null : ResourceLocation.tryParse(choice);
        return source == null || selected == null ? null : new Selection(source, selected, size(data));
    }

    private static int size(CompoundTag data) {
        int size = data.getInt("size");
        return GenerationRange.validSize(size) ? size : GenerationRange.DEFAULT_SIZE;
    }

    public static int terrainSize(ItemStack stack) {
        var selection = stack.getItem() instanceof GeneratorItem ? selection(stack) : null;
        return selection == null ? 0 : selection.size();
    }

    public static Component sourceName(String id) {
        return switch (id) {
            case "minecraft:overworld" -> Component.translatable("faster_creative.source_overworld");
            case "minecraft:the_nether" -> Component.translatable("faster_creative.source_nether");
            case "minecraft:the_end" -> Component.translatable("faster_creative.source_end");
            default -> Component.literal(id);
        };
    }

    public static Component choiceName(boolean biome, String id) {
        var key = ResourceLocation.parse(id);
        return biome ? Component.translatableWithFallback(key.toLanguageKey("biome"), id) : StructureNames.display(id);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        describe(stack, lines, true);
    }

    static void describe(ItemStack stack, List<Component> lines, boolean biome) {
        var selection = selection(stack);
        if (selection != null) {
            lines.add(sourceName(selection.dimension().toString()));
            lines.add(choiceName(biome, selection.choice().toString()));
            if (biome) lines.add(Component.translatable("faster_creative.generator_size_display", selection.size(), selection.size()));
        }
        lines.add(Component.translatable(biome ? "faster_creative.generator_tooltip" : "faster_creative.structure_tooltip"));
    }

    private static void outline(ServerPlayer player, InteractionHand hand, BoundingBox box, boolean structure) {
        var data = new CompoundTag();
        data.putIntArray("bounds", new int[]{box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ()});
        data.putBoolean("structure", structure);
        data.putLong("expires", player.serverLevel().getGameTime() + (structure ? 400 : 120));
        send(player, FeaturePacket.Action.GENERATOR_PREVIEW, hand, "", data);
    }

    private static void clearPreview(ServerPlayer player, InteractionHand hand) {
        PREVIEWS.remove(player);
        send(player, FeaturePacket.Action.GENERATOR_PREVIEW, hand, "", new CompoundTag());
    }

    private static void tell(ServerPlayer player, String key, Object... args) {
        player.displayClientMessage(Component.translatable(key, args), true);
    }

    private static void send(ServerPlayer player, FeaturePacket.Action action, InteractionHand hand, String value, CompoundTag data) {
        FasterCreative.featureSender.accept(player, new FeaturePacket.ToClient(action, hand, value, data));
    }
}
