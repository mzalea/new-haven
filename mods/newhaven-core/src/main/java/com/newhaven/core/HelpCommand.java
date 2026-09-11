package com.newhaven.core;

import com.mojang.brigadier.context.CommandContext;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** Registers {@code /newhaven}, a permission-aware list of the pack's commands. */
@EventBusSubscriber(modid = NewHavenCoreMod.MOD_ID)
public final class HelpCommand {

    private HelpCommand() {}

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("newhaven").executes(HelpCommand::show));
    }

    private static int show(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        int level = permissionLevel(source);

        source.sendSuccess(
                () -> Component.literal("New Haven commands").withStyle(ChatFormatting.GOLD), false);
        for (HelpEntries.Entry entry : HelpEntries.visibleTo(level)) {
            source.sendSuccess(
                    () -> Component.literal(entry.usage()).withStyle(ChatFormatting.YELLOW)
                            .append(Component.literal("  —  " + entry.summary())
                                    .withStyle(ChatFormatting.GRAY)),
                    false);
        }
        return 1;
    }

    private static int permissionLevel(CommandSourceStack source) {
        for (int level = Commands.LEVEL_OWNERS; level > 0; level--) {
            if (source.hasPermission(level)) {
                return level;
            }
        }
        return 0;
    }
}
