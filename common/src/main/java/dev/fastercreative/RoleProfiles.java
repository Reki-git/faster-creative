package dev.fastercreative;

import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import java.util.UUID;

/** The property is only used by the client skin lookup, never as a player save identity. */
public final class RoleProfiles {
    private static final String SKIN_ACCOUNT = "faster_creative_skin_account";

    private RoleProfiles() {}

    public static GameProfile forRole(GameProfile account, boolean creative) {
        var profile = new GameProfile(account.getId(), account.getName());
        profile.getProperties().putAll(account.getProperties());
        profile.getProperties().removeAll(SKIN_ACCOUNT);
        if (creative) profile.getProperties().put(SKIN_ACCOUNT, new Property(SKIN_ACCOUNT, account.getId().toString()));
        return profile;
    }

    public static GameProfile playerInfoProfile(GameProfile profile, UUID roleId) {
        if (roleId.equals(profile.getId())) return profile;
        var playerInfoProfile = new GameProfile(roleId, profile.getName());
        playerInfoProfile.getProperties().putAll(profile.getProperties());
        return playerInfoProfile;
    }

    public static GameProfile skinProfile(GameProfile profile) {
        for (var property : profile.getProperties().get(SKIN_ACCOUNT)) {
            try {
                var account = UUID.fromString(property.value());
                if (!PlayerRoles.storageIdentity(account, true).equals(profile.getId())) continue;
                var skin = new GameProfile(account, profile.getName());
                skin.getProperties().putAll(profile.getProperties());
                skin.getProperties().removeAll(SKIN_ACCOUNT);
                return skin;
            } catch (IllegalArgumentException ignored) {
            }
        }
        return profile;
    }
}
