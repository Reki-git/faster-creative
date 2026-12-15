package dev.fastercreative.mixin;

import dev.fastercreative.ChildProcess;
import dev.fastercreative.FasterCreative;
import dev.fastercreative.InstalledGame;
import net.minecraft.client.main.GameConfig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameConfig.class)
abstract class GameConfigMixin {
    @Inject(method = "<init>", at = @At("RETURN"))
    private void fasterCreative$captureInstalledGame(CallbackInfo callback) {
        if (ChildProcess.backgroundClient()) return;
        GameConfig config = (GameConfig) (Object) this;
        FasterCreative.installedGame = new InstalledGame(config.location.gameDirectory.toPath().toAbsolutePath(),
                config.location.assetDirectory.toPath().toAbsolutePath(), config.location.assetIndex,
                config.game.launchVersion, config.game.versionType);
    }
}
