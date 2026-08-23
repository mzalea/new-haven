package com.newhaven.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

/**
 * Pure test of the two things that must be right off a running server: the argument sanitizer and the
 * JSONL envelope the sidecar parses + dispatches. Escaping and single-line-ness matter because a
 * mangled line would break the tailer's line split or the sidecar's type dispatch.
 */
class PackEventsTest {

    @Test
    void sanitizeCollapsesWhitespaceAndTrims() {
        assertEquals("the boat is too slow", PackEvents.sanitize("  the boat\tis   too  slow ", 500));
    }

    @Test
    void sanitizeFlattensNewlinesSoTheRecordStaysOneLine() {
        assertEquals("line one line two", PackEvents.sanitize("line one\nline two", 500));
    }

    @Test
    void sanitizeTruncatesToMaxLength() {
        assertEquals(10, PackEvents.sanitize("x".repeat(50), 10).length());
    }

    @Test
    void envelopeIsSingleLineParseableJsonWithTypeAndPayload() {
        JsonObject payload = new JsonObject();
        payload.addProperty("text", "please add more docks");
        String line = PackEvents.envelope(
                "id-123", 1_700_000_000_000L, "feedback", "uuid-abc", "SirZalea", payload);
        assertFalse(line.contains("\n"), "record must be one line");
        JsonObject o = JsonParser.parseString(line).getAsJsonObject();
        assertEquals("id-123", o.get("id").getAsString());
        assertEquals(1_700_000_000_000L, o.get("ts").getAsLong());
        assertEquals("feedback", o.get("type").getAsString());
        assertEquals("uuid-abc", o.get("uuid").getAsString());
        assertEquals("SirZalea", o.get("name").getAsString());
        assertEquals("please add more docks",
                o.get("payload").getAsJsonObject().get("text").getAsString());
    }

    @Test
    void envelopeEscapesQuotesAndBackslashesSoJsonSurvives() {
        String nasty = "quote \" backslash \\ and }brace{ text";
        JsonObject payload = new JsonObject();
        payload.addProperty("text", nasty);
        String line = PackEvents.envelope("i", 1L, "feedback", "u", "n", payload);
        assertFalse(line.contains("\n"), "record must stay one line");
        JsonObject o = JsonParser.parseString(line).getAsJsonObject();
        assertEquals(nasty, o.get("payload").getAsJsonObject().get("text").getAsString());
    }

    @Test
    void envelopeWithNullPayloadWritesAnEmptyObject() {
        String line = PackEvents.envelope("i", 1L, "feedback", "u", "n", null);
        JsonObject o = JsonParser.parseString(line).getAsJsonObject();
        assertEquals(0, o.get("payload").getAsJsonObject().size());
    }
}
