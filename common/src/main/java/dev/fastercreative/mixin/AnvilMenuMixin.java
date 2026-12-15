package dev.fastercreative.mixin;

import dev.fastercreative.AnvilRecipes;
import dev.fastercreative.FasterCreative;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.ItemCombinerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.AnvilBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AnvilMenu.class)
abstract class AnvilMenuMixin extends ItemCombinerMenu {
    @Shadow @Final private DataSlot cost;

    protected AnvilMenuMixin(MenuType<?> type, int id, Inventory inventory, ContainerLevelAccess access) {
        super(type, id, inventory, access);
    }

    @Inject(method = "createResult", at = @At("HEAD"), cancellable = true)
    private void fasterCreative$preview(CallbackInfo callback) {
        AnvilMenu menu = (AnvilMenu) (Object) this;
        ItemStack result = AnvilRecipes.result(menu.getSlot(0).getItem(), menu.getSlot(1).getItem());
        if (!result.isEmpty()) {
            menu.getSlot(2).set(result);
            cost.set(AnvilRecipes.COST);
            menu.broadcastChanges();
            callback.cancel();
        }
    }

    @Inject(method = "onTake", at = @At("HEAD"), cancellable = true)
    private void fasterCreative$take(Player player, ItemStack taken, CallbackInfo callback) {
        AnvilMenu menu = (AnvilMenu) (Object) this;
        ItemStack left = menu.getSlot(0).getItem();
        ItemStack right = menu.getSlot(1).getItem();
        ItemStack expected = AnvilRecipes.result(left, right);
        if (!expected.isEmpty()) {
            if (!player.getAbilities().instabuild) {
                player.giveExperienceLevels(-AnvilRecipes.COST);
            }
            float breakChance = FasterCreative.anvilWear.chance(player, expected, left, right);
            menu.getSlot(0).set(left.copyWithCount(left.getCount() - 1));
            menu.getSlot(1).set(right.copyWithCount(right.getCount() - 1));
            menu.createResult();
            access.execute((level, position) -> {
                BlockState state = level.getBlockState(position);
                if (!player.getAbilities().instabuild && state.is(BlockTags.ANVIL) && player.getRandom().nextFloat() < breakChance) {
                    BlockState damaged = AnvilBlock.damage(state);
                    if (damaged == null) {
                        level.removeBlock(position, false);
                        level.levelEvent(1029, position, 0);
                        return;
                    }
                    level.setBlock(position, damaged, 2);
                }
                level.levelEvent(1030, position, 0);
            });
            callback.cancel();
        }
    }
}
