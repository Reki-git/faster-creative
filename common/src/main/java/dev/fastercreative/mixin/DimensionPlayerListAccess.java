package dev.fastercreative.mixin;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.PlayerAdvancements;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.stats.ServerStatsCounter;
import net.minecraft.world.level.storage.PlayerDataStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(PlayerList.class)
public interface DimensionPlayerListAccess {
    @Accessor("playerIo") PlayerDataStorage fasterCreative$playerIo();
    @Accessor("players") List<ServerPlayer> fasterCreative$players();
    @Accessor("playersByUUID") Map<UUID, ServerPlayer> fasterCreative$playersByUUID();
    @Accessor("advancements") Map<UUID, PlayerAdvancements> fasterCreative$advancements();
    @Accessor("stats") Map<UUID, ServerStatsCounter> fasterCreative$stats();
    @Invoker("save") void fasterCreative$save(ServerPlayer player);
}
