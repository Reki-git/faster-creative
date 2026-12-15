package dev.fastercreative.mixin;

import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.world.level.GameRules;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(GameRules.Value.class)
public interface RuleValueAccess {
    @Invoker("updateFromArgument")
    void fasterCreative$updateFromArgument(CommandContext<CommandSourceStack> context, String name);
}
