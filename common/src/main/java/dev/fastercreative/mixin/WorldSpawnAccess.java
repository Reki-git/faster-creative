package dev.fastercreative.mixin;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.storage.ServerLevelData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(MinecraftServer.class)
public interface WorldSpawnAccess {
    @Invoker("setInitialSpawn")
    static void fasterCreative$setInitialSpawn(ServerLevel level, ServerLevelData data,
                                               boolean bonusChest, boolean debugWorld) {
        throw new AssertionError();
    }
}
