package dev.fastercreative;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public final class CreativeSaveItem extends Item {
    public CreativeSaveItem() {
        super(new Item.Properties().stacksTo(1));
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
    }
}
