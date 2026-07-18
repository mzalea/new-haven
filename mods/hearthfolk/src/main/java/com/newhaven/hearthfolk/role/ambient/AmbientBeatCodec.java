package com.newhaven.hearthfolk.role.ambient;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Pure parser from a datapack JSON element to an {@link AmbientBeatRow}
 * (behaviors note §2 schema). Minecraft-free (gson + slf4j only) so it unit-tests
 * without a live server, and total: a malformed row is logged and skipped
 * ({@link Optional#empty()}), never thrown, so one bad datapack file can never
 * break the reload or leave the whole ambient tier unloaded.
 *
 * <p>Schema:
 * <pre>{@code
 * {
 *   "profession": "minecraft:librarian",
 *   "particle": "minecraft:enchant",
 *   "sound": "minecraft:item.book.page_turn",
 *   "sound_interval_ticks": 160,
 *   "held_item": "minecraft:book",   // optional
 *   "extra": null                     // optional
 * }
 * }</pre>
 */
public final class AmbientBeatCodec {

    private static final Logger LOG = LoggerFactory.getLogger(AmbientBeatCodec.class);

    private AmbientBeatCodec() {}

    /**
     * Parse one row. Returns empty (with a warning) on any structural problem —
     * missing required field, wrong JSON type, or a value the
     * {@link AmbientBeatRow} constructor rejects.
     *
     * @param source a human-readable name for the file, used only in log lines
     */
    public static Optional<AmbientBeatRow> parse(JsonElement json, String source) {
        try {
            if (json == null || !json.isJsonObject()) {
                return warn(source, "not a JSON object");
            }
            JsonObject obj = json.getAsJsonObject();
            String profession = requireString(obj, "profession");
            String particle = requireString(obj, "particle");
            String sound = requireString(obj, "sound");
            int interval = requireInt(obj, "sound_interval_ticks");
            Optional<String> heldItem = optionalString(obj, "held_item");
            Optional<String> extra = optionalString(obj, "extra");
            return Optional.of(new AmbientBeatRow(profession, particle, sound, interval, heldItem, extra));
        } catch (IllegalArgumentException e) {
            return warn(source, e.getMessage());
        }
    }

    private static String requireString(JsonObject obj, String key) {
        JsonElement el = obj.get(key);
        if (el == null || !el.isJsonPrimitive() || !el.getAsJsonPrimitive().isString()) {
            throw new IllegalArgumentException("missing or non-string field '" + key + "'");
        }
        return el.getAsString();
    }

    private static int requireInt(JsonObject obj, String key) {
        JsonElement el = obj.get(key);
        if (el == null || !el.isJsonPrimitive() || !el.getAsJsonPrimitive().isNumber()) {
            throw new IllegalArgumentException("missing or non-numeric field '" + key + "'");
        }
        return el.getAsInt();
    }

    /** A field that may be absent or JSON null; blank/whitespace collapses to empty. */
    private static Optional<String> optionalString(JsonObject obj, String key) {
        JsonElement el = obj.get(key);
        if (el == null || el.isJsonNull()) {
            return Optional.empty();
        }
        if (!el.isJsonPrimitive() || !el.getAsJsonPrimitive().isString()) {
            throw new IllegalArgumentException("field '" + key + "' must be a string or null");
        }
        String value = el.getAsString();
        return value.isBlank() ? Optional.empty() : Optional.of(value);
    }

    private static Optional<AmbientBeatRow> warn(String source, String why) {
        LOG.warn("Skipping ambient beat row {}: {}", source, why);
        return Optional.empty();
    }
}
