package com.newhaven.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

/**
 * Pure test of the two things that must be right off a running server: the message sanitizer and the
 * JSONL line the sidecar parses. Escaping and single-line-ness matter because a mangled line would
 * either break the tailer's line split or inject content into the GitHub issue.
 */
class FeedbackOutboxTest {

    @Test
    void sanitizeCollapsesWhitespaceAndTrims() {
        assertEquals("the boat is too slow", FeedbackOutbox.sanitize("  the boat\tis   too  slow ", 500));
    }

    @Test
    void sanitizeFlattensNewlinesSoTheRecordStaysOneLine() {
        assertEquals("line one line two", FeedbackOutbox.sanitize("line one\nline two", 500));
    }

    @Test
    void sanitizeTruncatesToMaxLength() {
        String out = FeedbackOutbox.sanitize("x".repeat(50), 10);
        assertEquals(10, out.length());
    }

    @Test
    void buildOutboxLineIsSingleLineParseableJsonWithAllFields() {
        String line = FeedbackOutbox.buildLine(
                "id-123", 1_700_000_000_000L, "uuid-abc", "SirZalea", "please add more docks");
        assertFalse(line.contains("\n"), "record must be one line");
        JsonObject o = JsonParser.parseString(line).getAsJsonObject();
        assertEquals("id-123", o.get("id").getAsString());
        assertEquals(1_700_000_000_000L, o.get("ts").getAsLong());
        assertEquals("uuid-abc", o.get("uuid").getAsString());
        assertEquals("SirZalea", o.get("name").getAsString());
        assertEquals("please add more docks", o.get("text").getAsString());
    }

    @Test
    void buildOutboxLineEscapesQuotesAndBackslashesSoJsonSurvives() {
        String nasty = "quote \" backslash \\ and }brace{ text";
        String line = FeedbackOutbox.buildLine("i", 1L, "u", "n", nasty);
        assertFalse(line.contains("\n"), "record must stay one line");
        JsonObject o = JsonParser.parseString(line).getAsJsonObject();
        assertEquals(nasty, o.get("text").getAsString());
    }
}
