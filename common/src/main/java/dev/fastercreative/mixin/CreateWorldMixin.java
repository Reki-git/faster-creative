package dev.fastercreative.mixin;

import dev.fastercreative.CreativeSettings;
import dev.fastercreative.FasterCreative;
import dev.fastercreative.client.CreativeRulesScreen;
import java.io.IOException;
import java.util.Optional;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.components.tabs.TabManager;
import net.minecraft.client.gui.components.tabs.TabNavigationBar;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.components.toasts.SystemToast;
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
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(CreateWorldScreen.class)
abstract class CreateWorldMixin extends Screen {
    @Shadow @Final private HeaderAndFooterLayout layout;
    @Shadow @Final private TabManager tabManager;
    @Shadow private TabNavigationBar tabNavigationBar;
    @Unique private CreativeSettings fasterCreative$settings = CreativeSettings.defaults();
    @Unique private CycleButton<Boolean> fasterCreative$enable;
    @Unique private Button fasterCreative$rules;
    @Unique private StringWidget fasterCreative$title;

    protected CreateWorldMixin(Component title) {
        super(title);
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void fasterCreative$addOptions(CallbackInfo callback) {
        fasterCreative$title = addRenderableWidget(new StringWidget(Component.translatable("faster_creative.settings"), font));
        fasterCreative$enable = addRenderableWidget(CycleButton.onOffBuilder(fasterCreative$settings.enabled()).create(
                0, 0, 132, 20, Component.translatable("faster_creative.settings"), (button, value) -> {
                    fasterCreative$settings = fasterCreative$settings.withEnabled(value);
                    fasterCreative$rules.active = value;
                }));
        fasterCreative$rules = addRenderableWidget(Button.builder(Component.translatable("faster_creative.rules"), button ->
                CreativeRulesScreen.configure(this, fasterCreative$settings, chosen -> fasterCreative$settings = chosen)).width(92).build());
        fasterCreative$rules.active = fasterCreative$settings.enabled();
        fasterCreative$enable.setTooltip(Tooltip.create(Component.translatable("faster_creative.fixed_flat")));
        fasterCreative$position();
    }

    @Inject(method = "repositionElements", at = @At("TAIL"))
    private void fasterCreative$positionElements(CallbackInfo callback) {
        fasterCreative$position();
    }

    @Unique
    private void fasterCreative$position() {
        if (fasterCreative$title == null || tabNavigationBar == null) {
            return;
        }
        int bottom = height - layout.getFooterHeight();
        int top = tabNavigationBar.getRectangle().bottom();
        tabManager.setTabArea(new ScreenRectangle(0, top, width, Math.max(0, bottom - 39 - top)));
        fasterCreative$title.setPosition(width / 2 - fasterCreative$title.getWidth() / 2, bottom - 37);
        fasterCreative$enable.setPosition(width / 2 - 114, bottom - 24);
        fasterCreative$rules.setPosition(width / 2 + 22, bottom - 24);
    }

    @Inject(method = "createNewWorldDirectory", at = @At("RETURN"))
    private void fasterCreative$writeSettings(CallbackInfoReturnable<Optional<LevelStorageSource.LevelStorageAccess>> callback) {
        callback.getReturnValue().ifPresent(access -> {
            try {
                if (fasterCreative$settings.enabled()) {
                    fasterCreative$settings.write(access.getLevelPath(LevelResource.ROOT));
                }
            } catch (IOException failure) {
                FasterCreative.LOGGER.error("Could not save creative sub-save options", failure);
                SystemToast.add(minecraft.getToasts(), SystemToast.SystemToastId.WORLD_ACCESS_FAILURE,
                        Component.translatable("faster_creative.save_error", failure.getMessage()), null);
            }
        });
    }
}
