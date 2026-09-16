package com.newhaven.core;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.TextColor;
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

    /** A color key rendered in its own truecolor (used for the current line and each clickable choice). */
    private static MutableComponent swatch(String key, java.util.UUID player) {
        int rgb = key.equals(ChatColors.DEFAULT) ? ChatColors.rgb(ChatColors.defaultColor(player)) : ChatColors.rgb(key);
        return Component.literal(key).withStyle(style -> style.withColor(TextColor.fromRgb(rgb)));
    }

    private static Component currentLine(ServerPlayer player, ChatColorsSavedData prefs) {
        String effective = prefs.effectiveColor(player.getUUID());
        boolean chosen = !prefs.get(player.getUUID()).equals(ChatColors.DEFAULT);
        return Msg.tint("Chat name color: ", Palette.MUTED)
                .append(swatch(effective, player.getUUID()))
                .append(Msg.tint(chosen ? " (chosen)" : " (UUID default)", Palette.MUTED));
    }

    private static int show(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        var prefs = ChatColorsSavedData.get(player.serverLevel());
        ctx.getSource().sendSuccess(() -> currentLine(player, prefs), false);
        MutableComponent choices = Msg.tint("Choose: ", Palette.MUTED);
        for (String color : ChatColors.CHOICES) {
            if (color.equals(ChatColors.DEFAULT)) continue;
            choices.append(swatch(color, player.getUUID()).withStyle(style -> style
                    .withClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, "/color " + color))))
                    .append(Msg.tint("  ", Palette.MUTED));
        }
        ctx.getSource().sendSuccess(() -> choices, false);
        ctx.getSource().sendSuccess(() -> Msg.tint("/color default restores your stable UUID color.", Palette.MUTED),
                false);
        return 1;
    }

    private static int set(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        var color = ChatColors.parse(StringArgumentType.getString(ctx, "name"));
        if (color.isEmpty()) {
            ctx.getSource().sendFailure(Msg.error("Unknown color. Use /color to see the readable palette."));
            return 0;
        }
        var prefs = ChatColorsSavedData.get(player.serverLevel());
        prefs.set(player.getUUID(), color.get());
        ctx.getSource().sendSuccess(() -> currentLine(player, prefs), false);
        return 1;
    }
}
