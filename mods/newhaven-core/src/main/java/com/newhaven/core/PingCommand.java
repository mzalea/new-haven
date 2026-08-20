package com.newhaven.core;

import com.google.gson.JsonObject;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import org.slf4j.Logger;

/**
 * Worked example of the pack event channel: {@code /ping [note]} emits a {@code ping} event that the
 * Discord sidecar answers by calling a basic public API and sending the result back to the player
 * in-game. It exists to prove the whole slash-command → event → sidecar → API → in-game-ack path end
 * to end; the mod itself still makes no network call. Kept trivial on purpose.
 *
 * <p>Permission level 0 like {@link FeedbackCommand}; gated only on the event channel's master switch.
 * Registered via {@code @EventBusSubscriber}, so it needs no wiring in {@link NewHavenCoreMod}.
 */
@EventBusSubscriber(modid = NewHavenCoreMod.MOD_ID)
public final class PingCommand {

    private static final Logger LOGGER = LogUtils.getLogger();

    private PingCommand() {}

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("ping")
                .executes(PingCommand::submit) // /ping with no note
                .then(Commands.argument("note", StringArgumentType.greedyString())
                        .executes(PingCommand::submit)));
    }

    private static int submit(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        CommandSourceStack source = ctx.getSource();
        if (!NewHavenCoreConfig.EVENTS_ENABLED.get()) {
            source.sendFailure(Component.literal("Server commands are currently closed."));
            return 0;
        }
        ServerPlayer player = source.getPlayerOrException();

        // The note arg is optional; getString throws if the node wasn't matched (bare /ping).
        String note = "";
        try {
            note = PackEvents.sanitize(
                    StringArgumentType.getString(ctx, "note"), NewHavenCoreConfig.EVENTS_MAX_LENGTH.get());
        } catch (IllegalArgumentException noArg) {
            // bare /ping — leave note empty
        }

        JsonObject payload = new JsonObject();
        payload.addProperty("note", note);
        String line = PackEvents.envelope(
                UUID.randomUUID().toString(),
                System.currentTimeMillis(),
                "ping",
                player.getUUID().toString(),
                player.getGameProfile().getName(),
                payload);
        try {
            PackEvents.append(FMLPaths.GAMEDIR.get().resolve(PackEvents.OUTBOX_FILE), line);
        } catch (IOException e) {
            LOGGER.error("Failed to write /ping to the event outbox", e);
            source.sendFailure(Component.literal("Sorry — couldn't reach the crew. Please try again in a bit."));
            return 0;
        }

        source.sendSuccess(() -> Component.literal("Pinging the New Haven crew…")
                .withStyle(ChatFormatting.AQUA), false);
        return 1;
    }
}
