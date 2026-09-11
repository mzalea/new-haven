package com.newhaven.core;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

@EventBusSubscriber(modid = NewHavenCoreMod.MOD_ID)
public final class ColorCommand {
    private ColorCommand() {}

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("color")
                .requires(source -> source.getEntity() instanceof ServerPlayer)
                .executes(ColorCommand::show)
                .then(Commands.argument("name", StringArgumentType.word())
                        .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(ChatColors.CHOICES, builder))
                        .executes(ColorCommand::set)));
    }

    private static int show(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        MutableComponent line = Component.literal("Chat name color: ").withStyle(ChatFormatting.GRAY)
                .append(Component.literal(ChatColorsSavedData.get(player.serverLevel()).get(player.getUUID())));
        ctx.getSource().sendSuccess(() -> line, false);
        MutableComponent choices = Component.literal("Choose: ").withStyle(ChatFormatting.GRAY);
        for (String color : ChatColors.CHOICES) {
            choices.append(Component.literal(color + "  ").withStyle(style -> style
                    .withColor(color.equals("default") ? ChatFormatting.WHITE : ChatColors.formatting(color))
                    .withClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, "/color " + color))));
        }
        ctx.getSource().sendSuccess(() -> choices, false);
        return 1;
    }

    private static int set(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        var color = ChatColors.parse(StringArgumentType.getString(ctx, "name"));
        if (color.isEmpty()) {
            ctx.getSource().sendFailure(Component.literal("Unknown color. Use /color to see the readable palette."));
            return 0;
        }
        ChatColorsSavedData.get(player.serverLevel()).set(player.getUUID(), color.get());
        ctx.getSource().sendSuccess(() -> Component.literal("Chat name color: ").withStyle(ChatFormatting.GRAY)
                .append(Component.literal(color.get()).withStyle(color.get().equals("default")
                        ? ChatFormatting.WHITE : ChatColors.formatting(color.get()))), false);
        return 1;
    }
}
