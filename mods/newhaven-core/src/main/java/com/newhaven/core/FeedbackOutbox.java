package com.newhaven.core;

import com.google.gson.JsonObject;

/**
 * Pure, Minecraft-free helpers for the /feedback outbox: message sanitizing and the JSONL line the
 * issue-forwarding integration parses. Kept separate from {@link FeedbackCommand} (which touches server/command
 * types) so the escaping and single-line invariants are unit-tested without booting Minecraft.
 */
final class FeedbackOutbox {

    private FeedbackOutbox() {}

    /** Collapse all whitespace (incl. newlines) to single spaces, trim, and cap length. */
    static String sanitize(String raw, int maxLen) {
        String collapsed = raw.replaceAll("\\s+", " ").trim();
        if (collapsed.length() > maxLen) {
            collapsed = collapsed.substring(0, maxLen).trim();
        }
        return collapsed;
    }

    /** Build one JSONL outbox record. Gson handles escaping, so the line stays valid + single-line. */
    static String buildLine(String id, long ts, String uuid, String name, String text) {
        JsonObject o = new JsonObject();
        o.addProperty("id", id);
        o.addProperty("ts", ts);
        o.addProperty("uuid", uuid);
        o.addProperty("name", name);
        o.addProperty("text", text);
        return o.toString();
    }
}
