package dev.fastercreative;

import org.slf4j.Logger;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.BiConsumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.LevelStorageSource;

public final class FasterCreative {
    public static final String MOD_ID = "faster_creative";
    public static final Logger LOGGER = LogUtils.getLogger();
    public static Supplier<Item> saveItem;
    public static Supplier<Item> structureItem;
    public static Supplier<Item> biomeGeneratorItem;
    public static BiConsumer<ServerPlayer, FeaturePacket.ToClient> featureSender;
    public static ServerSender serverSender;
    public static Predicate<ServerPlayer> clientSupportsSwitch;
    public static ChildLauncher childLauncher;
    public static String childManifest;
    public static volatile Supplier<List<String>> clientEntrypoint;
    public static volatile InstalledGame installedGame;
    public static Consumer<LevelStorageSource.LevelStorageAccess> readChildSaveMetadata = storage -> {};
    public static AnvilWear anvilWear = (player, result, left, right) -> 0.12F;
    public static Consumer<ServerLevel> dimensionLoaded = level -> {};
    public static Consumer<ServerLevel> dimensionUnloaded = level -> {};
    public static BiConsumer<ServerPlayer, ServerLevel> roleChanged = (player, origin) -> {};
    public static PlayerSaveHook playerSaved = (player, directory, identity) -> {};

    private FasterCreative() {}

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }

    @FunctionalInterface
    public interface ServerSender {
        void send(ServerPlayer player, ControlPacket.ToClient packet);
    }

    @FunctionalInterface
    public interface ChildLauncher {
        List<String> arguments(Path directory) throws IOException;
    }

    @FunctionalInterface
    public interface AnvilWear {
        float chance(Player player, ItemStack result, ItemStack left, ItemStack right);
    }

    @FunctionalInterface
    public interface PlayerSaveHook {
        void accept(ServerPlayer player, java.io.File directory, String identity);
    }
}
