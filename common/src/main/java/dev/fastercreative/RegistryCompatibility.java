package dev.fastercreative;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;

final class RegistryCompatibility {
    private RegistryCompatibility() {}

    static String fingerprint() {
        try {
            var digest = MessageDigest.getInstance("SHA-256");
            for (Registry<?> registry : List.of(BuiltInRegistries.BLOCK, BuiltInRegistries.ITEM, BuiltInRegistries.FLUID,
                    BuiltInRegistries.ENTITY_TYPE, BuiltInRegistries.BLOCK_ENTITY_TYPE, BuiltInRegistries.DATA_COMPONENT_TYPE)) {
                addRegistry(digest, registry);
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private static <T> void addRegistry(MessageDigest digest, Registry<T> registry) {
        var keys = registry.keySet().stream().sorted().toList();
        for (var key : keys) {
            String value = registry.key().location() + "/" + key + "=" + registry.getId(registry.get(key)) + "\n";
            digest.update(value.getBytes(StandardCharsets.UTF_8));
        }
    }
}
