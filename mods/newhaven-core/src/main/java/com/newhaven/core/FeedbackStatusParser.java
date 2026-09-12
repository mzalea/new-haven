package com.newhaven.core;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Pure, Minecraft-free parser for the {@code feedback-status.json} projection written by the
 * Discord sidecar. Kept free of Minecraft/NeoForge types so the parsing and filtering logic
 * is unit-testable without booting a server (same split as {@link PackEvents}).
 *
 * <p>{@link FeedbackCommand} delegates to this class for all JSON work, staying thin.
 */
final class FeedbackStatusParser {

    /** The projection file written by the sidecar, co-located with the event outbox. */
    static final String STATUS_FILE = "feedback-status.json";

    private FeedbackStatusParser() {}

    /** An entry from the status projection, suitable for in-game display. */
    record StatusEntry(int issueNumber, String status, String reason, String env, String playerName) {}

    /**
     * Read and parse the projection file. Returns null (and calls {@code onError}) on any
     * I/O or parse error.
     *
     * @param path     the file to read
     * @param onError  called with a user-facing message on any failure
     */
    static JsonObject readProjection(Path path, java.util.function.Consumer<String> onError) {
        if (!Files.exists(path)) {
            onError.accept("No feedback status data yet — check back after your first report is filed.");
            return null;
        }
        try {
            byte[] bytes;
            try (var input = Files.newInputStream(path)) {
                bytes = input.readNBytes(4 * 1024 * 1024 + 1);
            }
            if (bytes.length > 4 * 1024 * 1024) {
                onError.accept("Feedback status data exceeds the supported size.");
                return null;
            }
            String json = new String(bytes, java.nio.charset.StandardCharsets.UTF_8);
            JsonElement el = JsonParser.parseString(json);
            if (!el.isJsonObject()) {
                onError.accept("Feedback status data is unreadable. Please try again shortly.");
                return null;
            }
            JsonObject root = el.getAsJsonObject();
            if (!root.has("v") || !root.get("v").isJsonPrimitive()
                    || !"1".equals(root.get("v").getAsString())
                    || !root.has("by_issue") || !root.get("by_issue").isJsonObject()) {
                onError.accept("Feedback status format is unsupported.");
                return null;
            }
            return root;
        } catch (IOException | JsonParseException e) {
            onError.accept("Feedback status is temporarily unavailable.");
            return null;
        }
    }

    /**
     * Collect all entries from a projection for display.
     *
     * @param projection the root JSON object (must have {@code by_issue})
     * @param callerUuid the calling player's UUID (lowercase), or null if console/operator
     * @param isOp       true → show all entries; false → filter to callerUuid's own only
     */
    static List<StatusEntry> collectEntries(JsonObject projection, String callerUuid, boolean isOp) {
        List<StatusEntry> result = new ArrayList<>();
        if (!projection.has("by_issue")) return result;
        JsonObject byIssue = projection.getAsJsonObject("by_issue");
        for (Map.Entry<String, JsonElement> kv : byIssue.entrySet()) {
            if (!kv.getValue().isJsonObject()) continue;
            JsonObject obj = kv.getValue().getAsJsonObject();
            String entryUuid = obj.has("playerUuid") ? obj.get("playerUuid").getAsString().toLowerCase() : "";
            if (!isOp && !entryUuid.equals(callerUuid)) continue;
            int issueNumber;
            try {
                issueNumber = Integer.parseInt(kv.getKey());
            } catch (NumberFormatException ignored) {
                continue;
            }
            result.add(parseEntry(issueNumber, obj));
        }
        result.sort((a, b) -> Integer.compare(a.issueNumber(), b.issueNumber()));
        return result;
    }

    /** Parse one {@code by_issue} entry into a {@link StatusEntry}. */
    static StatusEntry parseEntry(int issueNumber, JsonObject obj) {
        String status = obj.has("status") ? obj.get("status").getAsString() : "recorded";
        String reason = (obj.has("reason") && !obj.get("reason").isJsonNull())
                ? obj.get("reason").getAsString() : null;
        String env = (obj.has("env") && !obj.get("env").isJsonNull())
                ? obj.get("env").getAsString() : null;
        String playerName = obj.has("playerName") ? obj.get("playerName").getAsString() : "?";
        return new StatusEntry(issueNumber, status, reason, env, playerName);
    }

    /** Human-readable label for a status value. */
    static String statusLabel(String status, String reason, String env) {
        return switch (status) {
            case "recorded" -> "Logged";
            case "needs_information" -> "Need more info";
            case "being_investigated" -> "Looking into it";
            case "in_beta_testing" -> "In beta testing" + (env != null ? " (" + env + ")" : "");
            case "available_on_live" -> "Available on live";
            case "not_planned" -> "Not planned" + (reason != null && !reason.isEmpty() ? " — " + reason : "");
            default -> status;
        };
    }
}
