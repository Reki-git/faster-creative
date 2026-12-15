package dev.fastercreative.mixin;

import com.mojang.serialization.Dynamic;
import dev.fastercreative.ChildProcess;
import dev.fastercreative.StartupProgress;
import java.nio.file.Path;
import net.minecraft.server.Main;
import net.minecraft.server.WorldLoader;
import net.minecraft.server.dedicated.DedicatedServerProperties;
import net.minecraft.server.packs.repository.PackRepository;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Main.class)
abstract class ChildDedicatedMainMixin {
    @ModifyArg(method = "main", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/server/dedicated/DedicatedServerSettings;<init>(Ljava/nio/file/Path;)V"), index = 0)
    private static Path fasterCreative$chooseProperties(Path normalPath) {
        return ChildProcess.serverProperties(normalPath);
    }

    @Inject(method = "loadOrCreateConfig", at = @At("HEAD"), cancellable = true)
    private static void fasterCreative$chooseDataPacks(DedicatedServerProperties properties, Dynamic<?> existingData,
                                                      boolean safeMode, PackRepository packs,
                                                      CallbackInfoReturnable<WorldLoader.InitConfig> callback) {
        if (ChildProcess.enabled()) {
            ChildProcess.reportProgress(StartupProgress.DATA_PACKS);
            callback.setReturnValue(new WorldLoader.InitConfig(ChildProcess.configuredPacks(packs, safeMode),
                    net.minecraft.commands.Commands.CommandSelection.DEDICATED, properties.functionPermissionLevel));
        }
    }
}
