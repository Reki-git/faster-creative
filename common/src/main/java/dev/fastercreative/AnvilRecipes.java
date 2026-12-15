package dev.fastercreative;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;

public final class AnvilRecipes {
    private static final String BOOK_MARKER = "faster_creative:claim";
    public static final int COST = 1;

    private AnvilRecipes() {}

    public static ItemStack result(ItemStack left, ItemStack right) {
        if ((left.is(Items.BOOK) && right.is(Items.GRASS_BLOCK))
                || (left.is(Items.GRASS_BLOCK) && right.is(Items.BOOK))) {
            return new ItemStack(FasterCreative.saveItem.get());
        }
        if (left.is(Items.GRASS_BLOCK) && right.is(Items.ENCHANTED_BOOK)
                && right.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getBoolean(BOOK_MARKER)) {
            return new ItemStack(FasterCreative.saveItem.get());
        }
        return ItemStack.EMPTY;
    }
}
