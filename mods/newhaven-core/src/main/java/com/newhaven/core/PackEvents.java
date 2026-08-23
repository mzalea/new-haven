package com.newhaven.core;

import com.google.gson.JsonObject;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/**
 * The pack's event channel: pure, Minecraft-free helpers that turn an in-game command into one JSON
 * line appended to {@code events.jsonl} in the server directory. The Discord sidecar
 * (server/discord-bot) tails that file and dispatches each line by its {@code type} to a handler
 * ({@code feedback} → GitHub issue, and future types as they are added). This mod holds no token and
 * makes no network call — it only writes the file.
 *
 * <p>Kept free of Minecraft/command types (the same split as {@code TreeArtifactCleanupCore} vs
 * {@code TreeArtifactCleanup}) so the escaping and single-line invariants are unit-tested without
 * booting Minecraft. Commands stay thin: sanitize the input, build a payload, {@link #envelope} +
 * {@link #append}. Absorbs the old one-purpose {@code FeedbackOutbox}.
 */
final class PackEvents {

    /** The one outbox file every command writes; the sidecar tails it. */
    static final String OUTBOX_FILE = "events.jsonl";

    /** Shared across every command so concurrent writes to the one outbox never interleave a line. */
    private static final Object WRITE_LOCK = new Object();

    private PackEvents() {}

    /** Collapse all whitespace (incl. newlines) to single spaces, trim, and cap length. */
    static String sanitize(String raw, int maxLen) {
        String collapsed = raw.replaceAll("\\s+", " ").trim();
        if (collapsed.length() > maxLen) {
            collapsed = collapsed.substring(0, maxLen).trim();
        }
        return collapsed;
    }

    /**
     * Build one JSONL event envelope: {@code {id, ts, type, uuid, name, payload}}. Gson handles
     * escaping, so the line stays valid and single-line regardless of what the payload contains.
     */
    static String envelope(String id, long ts, String type, String uuid, String name, JsonObject payload) {
        JsonObject o = new JsonObject();
        o.addProperty("id", id);
        o.addProperty("ts", ts);
        o.addProperty("type", type);
        o.addProperty("uuid", uuid);
        o.addProperty("name", name);
        o.add("payload", payload == null ? new JsonObject() : payload);
        return o.toString();
    }

    /** Append one line to the outbox, creating it if absent. Synchronized so lines never interleave. */
    static void append(Path outbox, String line) throws IOException {
        synchronized (WRITE_LOCK) {
            Files.writeString(outbox, line + "\n", StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        }
    }
}
