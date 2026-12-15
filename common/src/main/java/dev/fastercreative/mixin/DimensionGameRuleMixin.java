package dev.fastercreative.mixin;

import dev.fastercreative.CreativeDimensions;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.mojang.brigadier.context.CommandContext;
import net.minecraft.server.commands.GameRuleCommand;
import net.minecraft.world.level.GameRules;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GameRuleCommand.class)
abstract class DimensionGameRuleMixin {
    @Inject(method = "setRule", at = @At("HEAD"), cancellable = true)
    private static <T extends GameRules.Value<T>> void fasterCreative$setRule(CommandContext<CommandSourceStack> context,
            GameRules.Key<T> key, CallbackInfoReturnable<Integer> callback) {
        var source = context.getSource();
        if (!CreativeDimensions.isCreative(source.getLevel().dimension())) return;
        var rule = source.getLevel().getGameRules().getRule(key);
        ((RuleValueAccess) rule).fasterCreative$updateFromArgument(context, "value");
        source.sendSuccess(() -> Component.translatable("commands.gamerule.set", key.getId(), rule.toString()), false);
        callback.setReturnValue(rule.getCommandResult());
    }

    @Inject(method = "queryRule", at = @At("HEAD"), cancellable = true)
    private static <T extends GameRules.Value<T>> void fasterCreative$queryRule(CommandSourceStack source,
            GameRules.Key<T> key, CallbackInfoReturnable<Integer> callback) {
        if (!CreativeDimensions.isCreative(source.getLevel().dimension())) return;
        var rule = source.getLevel().getGameRules().getRule(key);
        source.sendSuccess(() -> Component.translatable("commands.gamerule.query", key.getId(), rule.toString()), false);
        callback.setReturnValue(rule.getCommandResult());
    }
}
