package com.newhaven.core;

import com.mojang.brigadier.context.CommandContext;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** Replaces bare {@code /help}; Brigadier retains vanilla's {@code /help <command>} child. */
@EventBusSubscriber(modid = NewHavenCoreMod.MOD_ID)
public final class HelpCommand {

    private HelpCommand() {}

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        // RegisterCommandsEvent runs after vanilla registration. addChild merges the existing literal,
        // replacing its executor while retaining its argument children and permission predicate.
        event.getDispatcher().register(Commands.literal("help").executes(HelpCommand::show));
    }

    private static final ResourceLocation HELP_VIEWED =
            ResourceLocation.fromNamespaceAndPath(NewHavenCoreMod.MOD_ID, "help_viewed");

    private static int show(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        int level = permissionLevel(source);

        source.sendSuccess(
                () -> Component.literal("Server commands").withStyle(ChatFormatting.WHITE), false);
        for (HelpEntries.Entry entry : HelpEntries.visibleTo(level)) {
            source.sendSuccess(
                    () -> Component.literal(entry.usage()).withStyle(ChatFormatting.AQUA)
                            .append(Component.literal("  —  " + entry.summary())
                                    .withStyle(ChatFormatting.GRAY)),
                    false);
        }
        if (source.getEntity() instanceof ServerPlayer player) {
            player.awardStat(Stats.CUSTOM.get(HELP_VIEWED));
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
