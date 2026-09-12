package com.newhaven.core;

import com.google.gson.JsonObject;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.util.List;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import org.slf4j.Logger;

/**
 * In-game player feedback and status queries on the pack event channel ({@link PackEvents}).
 *
 * <p>{@code /feedback <message>} emits a {@code feedback} event to {@code events.jsonl}. The
 * Discord sidecar tails that file, opens a GitHub issue, and acks the player with the issue number.
 *
 * <p>{@code /feedback status} lists all of the caller's feedback reports and their current
 * lifecycle state. Operators (permission ≥ 2) see all reports; players see only their own.
 *
 * <p>{@code /feedback status <id>} shows the status of a specific report by GitHub issue number.
 *
 * <p>Status is read from {@code feedback-status.json} in the game directory, written atomically
 * by the sidecar. All JSON parsing is delegated to {@link FeedbackStatusParser} (Minecraft-free,
 * unit-testable). This class stays thin: command wiring, config gates, player/permission lookups.
 *
 * <p>This mod holds no GitHub token and makes no network call.
 */
@EventBusSubscriber(modid = NewHavenCoreMod.MOD_ID)
public final class FeedbackCommand {

    private static final Logger LOGGER = LogUtils.getLogger();

    private FeedbackCommand() {}

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("feedback")
                .then(Commands.literal("status")
                        .executes(FeedbackCommand::statusAll)
                        .then(Commands.argument("id", IntegerArgumentType.integer(1))
                                .executes(FeedbackCommand::statusById)))
                .then(Commands.argument("message", StringArgumentType.greedyString())
                        .executes(FeedbackCommand::submit)));
    }

    // ── /feedback <message> ───────────────────────────────────────────────────

    private static int submit(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        CommandSourceStack source = ctx.getSource();
        if (!NewHavenCoreConfig.EVENTS_ENABLED.get() || !NewHavenCoreConfig.FEEDBACK_ENABLED.get()) {
            source.sendFailure(Component.literal("Feedback is currently closed. Thanks anyway!"));
            return 0;
        }
        // Players only: the outbox attributes each note to a Minecraft identity, which the console lacks.
        ServerPlayer player = source.getPlayerOrException();

        String text = PackEvents.sanitize(
                StringArgumentType.getString(ctx, "message"), NewHavenCoreConfig.FEEDBACK_MAX_LENGTH.get());
        if (text.isEmpty()) {
            source.sendFailure(Component.literal("Please include a message: /feedback <your note>"));
            return 0;
        }

        JsonObject payload = new JsonObject();
        payload.addProperty("text", text);
        String line = PackEvents.envelope(
                UUID.randomUUID().toString(),
                System.currentTimeMillis(),
                "feedback",
                player.getUUID().toString(),
                player.getGameProfile().getName(),
                payload);
        try {
            PackEvents.append(FMLPaths.GAMEDIR.get().resolve(PackEvents.OUTBOX_FILE), line);
        } catch (IOException e) {
            LOGGER.error("Failed to write /feedback to the event outbox", e);
            source.sendFailure(Component.literal("Sorry — couldn't record that. Please try again in a bit."));
            return 0;
        }

        source.sendSuccess(() -> Component.literal(
                        "Thanks — your feedback was queued for the New Haven crew. ✔")
                .withStyle(ChatFormatting.GREEN), false);
        return 1;
    }

    // ── /feedback status ──────────────────────────────────────────────────────

    private static int statusAll(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        CommandSourceStack source = ctx.getSource();
        JsonObject projection = PlayerEventPublisher.statusProjection();
        if (projection == null) {
            source.sendFailure(Component.literal("Feedback status is loading or unavailable. Please try again shortly."));
            return 0;
        }

        boolean isOp = source.hasPermission(2);
        String callerUuid = source.isPlayer()
                ? source.getPlayerOrException().getUUID().toString().toLowerCase() : null;

        List<FeedbackStatusParser.StatusEntry> entries =
                FeedbackStatusParser.collectEntries(projection, callerUuid, isOp);
        if (entries.isEmpty()) {
            source.sendSuccess(() -> Component.literal(isOp
                    ? "No feedback reports on record."
                    : "You haven't submitted any feedback yet. Use /feedback <message>."), false);
            return 1;
        }

        source.sendSuccess(() -> Component.literal("Feedback reports:").withStyle(ChatFormatting.YELLOW), false);
        for (FeedbackStatusParser.StatusEntry e : entries.stream().skip(Math.max(0, entries.size() - 10)).toList()) {
            source.sendSuccess(() -> formatEntry(e), false);
        }
        return entries.size();
    }

    private static int statusById(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        CommandSourceStack source = ctx.getSource();
        int id = IntegerArgumentType.getInteger(ctx, "id");
        JsonObject projection = PlayerEventPublisher.statusProjection();
        if (projection == null) {
            source.sendFailure(Component.literal("Feedback status is loading or unavailable. Please try again shortly."));
            return 0;
        }

        boolean isOp = source.hasPermission(2);
        String callerUuid = source.isPlayer()
                ? source.getPlayerOrException().getUUID().toString().toLowerCase() : null;

        JsonObject byIssue = projection.has("by_issue") ? projection.getAsJsonObject("by_issue") : null;
        if (byIssue == null || !byIssue.has(String.valueOf(id))) {
            source.sendFailure(Component.literal("Issue #" + id + " not found in the feedback ledger."));
            return 0;
        }

        JsonObject entry = byIssue.getAsJsonObject(String.valueOf(id));
        String entryUuid = entry.has("playerUuid") ? entry.get("playerUuid").getAsString().toLowerCase() : "";

        if (!isOp && (callerUuid == null || !callerUuid.equals(entryUuid))) {
            source.sendFailure(Component.literal("Issue #" + id + " is not one of your reports."));
            return 0;
        }

        FeedbackStatusParser.StatusEntry e = FeedbackStatusParser.parseEntry(id, entry);
        source.sendSuccess(() -> formatEntry(e), false);
        return 1;
    }

    // ── display helpers ───────────────────────────────────────────────────────

    private static MutableComponent formatEntry(FeedbackStatusParser.StatusEntry e) {
        String label = FeedbackStatusParser.statusLabel(e.status(), e.reason(), e.env());
        ChatFormatting color = statusColor(e.status());
        return Component.literal("  #" + e.issueNumber() + " — " + label)
                .withStyle(color);
    }

    private static ChatFormatting statusColor(String status) {
        return switch (status) {
            case "available_on_live" -> ChatFormatting.GREEN;
            case "in_beta_testing" -> ChatFormatting.DARK_AQUA;
            case "being_investigated" -> ChatFormatting.AQUA;
            case "not_planned" -> ChatFormatting.GRAY;
            default -> ChatFormatting.YELLOW;
        };
    }
}
