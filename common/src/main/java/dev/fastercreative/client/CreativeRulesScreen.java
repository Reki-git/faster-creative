package dev.fastercreative.client;

import com.mojang.serialization.Dynamic;
import dev.fastercreative.CreativeSettings;
import dev.fastercreative.FeaturePacket;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.EditGameRulesScreen;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.level.GameRules;

public final class CreativeRulesScreen {
    private CreativeRulesScreen() {}

    public static void configure(Screen parent, CreativeSettings settings, Consumer<CreativeSettings> save) {
        var rules = new GameRules(new Dynamic<>(NbtOps.INSTANCE, settings.rules()));
        Minecraft.getInstance().setScreen(new EditGameRulesScreen(rules, result -> {
            result.ifPresent(value -> save.accept(settings.withRules(value.createTag())));
            Minecraft.getInstance().setScreen(parent);
        }));
    }
}
