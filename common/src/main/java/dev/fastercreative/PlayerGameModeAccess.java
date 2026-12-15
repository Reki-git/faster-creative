package dev.fastercreative;

import net.minecraft.world.level.GameType;

public interface PlayerGameModeAccess {
    void fasterCreative$loadMode(GameType mode);
    void fasterCreative$stopMining();
}
