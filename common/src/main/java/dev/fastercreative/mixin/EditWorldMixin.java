package dev.fastercreative.mixin;

import dev.fastercreative.CreativeSettings;
import dev.fastercreative.FasterCreative;
import dev.fastercreative.client.CreativeRulesScreen;
import java.io.IOException;
import java.nio.file.Path;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.EditWorldScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EditWorldScreen.class)
abstract class EditWorldMixin extends Screen {
    @Shadow @Final private LevelStorageSource.LevelStorageAccess levelAccess;
    @Shadow @Final private LinearLayout layout;
    @Unique private CreativeSettings fasterCreative$settings;
    @Unique private CycleButton<Boolean> fasterCreative$enable;
    @Unique private Button fasterCreative$rules;
    @Unique private boolean fasterCreative$dirty;

    protected EditWorldMixin(Component title) {
        super(title);
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void fasterCreative$addOptions(CallbackInfo callback) {
        Path world = levelAccess.getLevelPath(LevelResource.ROOT);
        if (CreativeSettings.isChild(world)) {
            return;
        }
        if (fasterCreative$settings == null) {
            try {
                fasterCreative$settings = CreativeSettings.read(world);
            } catch (IOException failure) {
                fasterCreative$showError(failure);
                return;
            }
            LinearLayout row = layout.addChild(LinearLayout.horizontal().spacing(4));
            fasterCreative$enable = row.addChild(CycleButton.onOffBuilder(fasterCreative$settings.enabled())
                    .create(0, 0, 132, 20, Component.translatable("faster_creative.settings"), (button, value) -> {
                        fasterCreative$settings = fasterCreative$settings.withEnabled(value);
                        fasterCreative$dirty = true;
                        fasterCreative$rules.active = value;
                    }));
            fasterCreative$rules = row.addChild(Button.builder(Component.translatable("faster_creative.rules"), button ->
                    CreativeRulesScreen.configure(this, fasterCreative$settings, chosen -> {
                        fasterCreative$settings = chosen;
                        fasterCreative$dirty = true;
                    })).width(92).build());
            fasterCreative$enable.setTooltip(Tooltip.create(Component.translatable("faster_creative.fixed_flat")));
        }
        addRenderableWidget(fasterCreative$enable);
        fasterCreative$rules.active = fasterCreative$settings.enabled();
        addRenderableWidget(fasterCreative$rules);
        repositionElements();
    }

    @Inject(method = "onRename", at = @At("HEAD"), cancellable = true)
    private void fasterCreative$saveSettings(String name, CallbackInfo callback) {
        if (!fasterCreative$dirty) {
            return;
        }
        try {
            fasterCreative$settings.write(levelAccess.getLevelPath(LevelResource.ROOT));
        } catch (IOException failure) {
            fasterCreative$showError(failure);
            callback.cancel();
        }
    }

    @Unique
    private void fasterCreative$showError(IOException failure) {
        FasterCreative.LOGGER.error("Could not edit creative sub-save options", failure);
        SystemToast.add(minecraft.getToasts(), SystemToast.SystemToastId.WORLD_ACCESS_FAILURE,
                Component.translatable("faster_creative.save_error", failure.getMessage()), null);
    }
}
