package dev.fastercreative;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

public final class StructureNames {
    private StructureNames() {}
    public static Component display(String value) {
        var id = ResourceLocation.parse(value);
        var fallback = id.getPath().replace('_', ' ').replace('/', ' ');
        return Component.translatableWithFallback("structure." + id.getNamespace() + "." + id.getPath(), fallback);
    }
}
