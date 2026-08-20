package com.newhaven.core;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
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
 * In-game player feedback. {@code /feedback <message>} appends the message as one JSON line to
 * {@code feedback-outbox.jsonl} in the server directory. The Discord sidecar (server/discord-bot)
 * tails that file and opens a GitHub issue per line — so a player's note becomes a tracked issue
 * without anyone leaving the game.
 *
 * <p>This mod holds no GitHub token and makes no network call: it only writes the outbox file, which
 * the sidecar (shared {@code ./data} mount) reads. Writing to a dedicated file rather than logging a
 * marker into {@code latest.log} is deliberate — players cannot forge an outbox entry through chat,
 * and there is no log-format to parse.
 *
 * <p>Permission level 0: every player may submit. The command is registered via {@code @EventBusSubscriber}
 * (same route as {@link RepopCalibrationCommands}), so it needs no wiring in {@link NewHavenCoreMod}.
 */
@EventBusSubscriber(modid = NewHavenCoreMod.MOD_ID)
public final class FeedbackCommand {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String OUTBOX_FILE = "feedback-outbox.jsonl";
    private static final Object WRITE_LOCK = new Object();

    private FeedbackCommand() {}

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("feedback")
                .then(Commands.argument("message", StringArgumentType.greedyString())
                        .executes(FeedbackCommand::submit)));
    }

    private static int submit(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        CommandSourceStack source = ctx.getSource();
        if (!NewHavenCoreConfig.FEEDBACK_ENABLED.get()) {
            source.sendFailure(Component.literal("Feedback is currently closed. Thanks anyway!"));
            return 0;
        }
        // Players only: the outbox attributes each note to a Minecraft identity, which the console lacks.
        ServerPlayer player = source.getPlayerOrException();

        String text = FeedbackOutbox.sanitize(
                StringArgumentType.getString(ctx, "message"), NewHavenCoreConfig.FEEDBACK_MAX_LENGTH.get());
        if (text.isEmpty()) {
            source.sendFailure(Component.literal("Please include a message: /feedback <your note>"));
            return 0;
        }

        String line = FeedbackOutbox.buildLine(
                UUID.randomUUID().toString(),
                System.currentTimeMillis(),
                player.getUUID().toString(),
                player.getGameProfile().getName(),
                text);
        try {
            appendLine(FMLPaths.GAMEDIR.get().resolve(OUTBOX_FILE), line);
        } catch (IOException e) {
            LOGGER.error("Failed to write /feedback to outbox", e);
            source.sendFailure(Component.literal("Sorry — couldn't record that. Please try again in a bit."));
            return 0;
        }

        source.sendSuccess(() -> Component.literal("Thanks — your feedback was sent to the New Haven crew. ✔")
                .withStyle(ChatFormatting.GREEN), false);
        return 1;
    }

    private static void appendLine(Path path, String line) throws IOException {
        synchronized (WRITE_LOCK) {
            Files.writeString(path, line + "\n", StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        }
    }
}
