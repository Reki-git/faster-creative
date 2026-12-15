package dev.fastercreative;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;

public final class PlayerRoles {
    private PlayerRoles() {}

    public static UUID storageIdentity(UUID account, boolean creative) {
        return creative ? UUID.nameUUIDFromBytes(("faster_creative:role:" + account).getBytes(StandardCharsets.UTF_8))
                : account;
    }

    public static UUID storageIdentity(Player player) {
        if (player instanceof CreativeRoleAccess role && role.fasterCreative$creativeRole()) {
            var stored = role.fasterCreative$creativeStorageId();
            if (stored != null) return stored;
        }
        return player.getUUID();
    }

    public static UUID creativeStorageIdentity(ServerLevel level, UUID creativeId) {
        return creativeStorageIdentity(CreativeDimensions.generation(level), creativeId);
    }

    static UUID creativeStorageIdentity(UUID generation, UUID creativeId) {
        return generation == null ? creativeId : UUID.nameUUIDFromBytes(
                ("faster_creative:storage:" + generation + ":" + creativeId).getBytes(StandardCharsets.UTF_8));
    }

    public static boolean creative(Player player) {
        return player instanceof CreativeRoleAccess role && role.fasterCreative$creativeRole()
                || player.level() != null && CreativeDimensions.isCreative(player.level().dimension());
    }
}
