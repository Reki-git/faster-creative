package dev.fastercreative;

import java.util.UUID;

/** Assigned from the player's dimension when the player object is created. */
public interface CreativeRoleAccess {
    boolean fasterCreative$creativeRole();
    void fasterCreative$setCreativeRole(boolean creative);
    default UUID fasterCreative$creativeStorageId() { return null; }
    default void fasterCreative$setCreativeStorageId(UUID id) {}
}
