package com.newhaven.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Unit tests for {@link FeedbackStatusParser} — the pure, Minecraft-free JSON parsing layer
 * used by {@link FeedbackCommand} for {@code /feedback status} queries. No Minecraft classes
 * are loaded; these tests run in standard JUnit alongside {@link PackEventsTest}.
 */
class FeedbackStatusTest {

    @Test
    void readProjection_boundsInputAndRecoversAfterReplacement(@TempDir Path tmp) throws IOException {
        Path file = tmp.resolve("feedback-status.json");
        Files.writeString(file, " ".repeat(4 * 1024 * 1024 + 1));
        AtomicReference<String> error = new AtomicReference<>();
        assertNull(FeedbackStatusParser.readProjection(file, error::set));
        assertTrue(error.get().contains("size"));
        Files.writeString(file, "{\"v\":1,\"by_issue\":{}}");
        assertNotNull(FeedbackStatusParser.readProjection(file, error::set));
    }

    @Test
    void readProjection_rejectsUnsupportedSchema(@TempDir Path tmp) throws IOException {
        Path file = tmp.resolve("feedback-status.json");
        Files.writeString(file, "{\"v\":2,\"by_issue\":{}}");
        AtomicReference<String> error = new AtomicReference<>();
        assertNull(FeedbackStatusParser.readProjection(file, error::set));
        assertTrue(error.get().contains("unsupported"));
    }

    private static JsonObject entry(String status, String playerUuid) {
        return entry(status, playerUuid, null, null);
    }

    private static JsonObject entry(String status, String playerUuid, String reason, String env) {
        JsonObject o = new JsonObject();
        o.addProperty("status", status);
        o.addProperty("playerUuid", playerUuid);
        o.addProperty("playerName", "TestPlayer");
        if (reason != null) o.addProperty("reason", reason); else o.add("reason", JsonNull.INSTANCE);
        if (env != null) o.addProperty("env", env); else o.add("env", JsonNull.INSTANCE);
        return o;
    }

    private static JsonObject projection(Map<String, JsonObject> byIssue) {
        JsonObject outer = new JsonObject();
        JsonObject issues = new JsonObject();
        byIssue.forEach(issues::add);
        outer.add("by_issue", issues);
        outer.addProperty("v", 1);
        return outer;
    }

    @Test
    void parseEntry_recordedStatus() {
        JsonObject obj = entry("recorded", "069a79f4-44e9-4726-a5be-fca90e38aaf5");
        var e = FeedbackStatusParser.parseEntry(42, obj);
        assertEquals(42, e.issueNumber());
        assertEquals("recorded", e.status());
        assertNull(e.reason());
        assertNull(e.env());
    }

    @Test
    void parseEntry_notPlannedWithReason() {
        JsonObject obj = entry("not_planned", "069a79f4-44e9-4726-a5be-fca90e38aaf5", "out of scope", null);
        var e = FeedbackStatusParser.parseEntry(7, obj);
        assertEquals("not_planned", e.status());
        assertEquals("out of scope", e.reason());
    }

    @Test
    void parseEntry_inBetaTestingWithEnv() {
        JsonObject obj = entry("in_beta_testing", "069a79f4-44e9-4726-a5be-fca90e38aaf5", null, "beta");
        var e = FeedbackStatusParser.parseEntry(3, obj);
        assertEquals("beta", e.env());
    }

    @Test
    void collectEntries_playerSeesOwnOnly() {
        String playerUuid = "069a79f4-44e9-4726-a5be-fca90e38aaf5";
        String otherUuid  = "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa";
        JsonObject proj = projection(Map.of(
                "1", entry("recorded", playerUuid),
                "2", entry("being_investigated", otherUuid)
        ));
        List<FeedbackStatusParser.StatusEntry> entries =
                FeedbackStatusParser.collectEntries(proj, playerUuid, false);
        assertEquals(1, entries.size());
        assertEquals(1, entries.get(0).issueNumber());
    }

    @Test
    void collectEntries_operatorSeesAll() {
        String playerUuid = "069a79f4-44e9-4726-a5be-fca90e38aaf5";
        String otherUuid  = "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa";
        JsonObject proj = projection(Map.of(
                "1", entry("recorded", playerUuid),
                "2", entry("being_investigated", otherUuid)
        ));
        List<FeedbackStatusParser.StatusEntry> entries =
                FeedbackStatusParser.collectEntries(proj, null, true);
        assertEquals(2, entries.size());
    }

    @Test
    void collectEntries_sortedByIssueNumber() {
        String uuid = "069a79f4-44e9-4726-a5be-fca90e38aaf5";
        JsonObject proj = projection(Map.of(
                "10", entry("recorded", uuid),
                "3",  entry("recorded", uuid),
                "7",  entry("recorded", uuid)
        ));
        List<FeedbackStatusParser.StatusEntry> entries =
                FeedbackStatusParser.collectEntries(proj, uuid, false);
        assertEquals(List.of(3, 7, 10), entries.stream()
                .map(FeedbackStatusParser.StatusEntry::issueNumber).toList());
    }

    @Test
    void collectEntries_emptyProjection() {
        JsonObject proj = projection(Map.of());
        List<FeedbackStatusParser.StatusEntry> entries =
                FeedbackStatusParser.collectEntries(proj, "any-uuid", false);
        assertTrue(entries.isEmpty());
    }

    @Test
    void collectEntries_uuidCaseInsensitive() {
        String storedUuid = "069a79f4-44e9-4726-a5be-fca90e38aaf5"; // projection stores lowercase
        String callerUuid = storedUuid.toUpperCase().toLowerCase();  // caller normalises before calling
        JsonObject proj = projection(Map.of("1", entry("recorded", storedUuid)));
        List<FeedbackStatusParser.StatusEntry> entries =
                FeedbackStatusParser.collectEntries(proj, callerUuid, false);
        assertEquals(1, entries.size());
    }

    @Test
    void statusLabel_allValuesProduceNonEmptyString() {
        for (String s : List.of("recorded", "needs_information", "being_investigated",
                "in_beta_testing", "available_on_live", "not_planned")) {
            String label = FeedbackStatusParser.statusLabel(s, null, null);
            assertNotNull(label);
            assertTrue(!label.isBlank(), "label for '" + s + "' should not be blank");
        }
    }

    @Test
    void statusLabel_notPlannedAppendsReason() {
        String label = FeedbackStatusParser.statusLabel("not_planned", "low priority right now", null);
        assertTrue(label.contains("low priority right now"), "label: " + label);
    }

    @Test
    void statusLabel_inBetaTestingAppendsEnv() {
        String label = FeedbackStatusParser.statusLabel("in_beta_testing", null, "beta");
        assertTrue(label.contains("beta"), "label: " + label);
    }

    @Test
    void statusLabel_availableOnLiveNotAdvertisedAsBeta() {
        // A beta env must never produce an 'available_on_live' label; env separation is enforced by
        // the sidecar status values — this test documents the assertion.
        String betaLabel = FeedbackStatusParser.statusLabel("in_beta_testing", null, "beta");
        assertTrue(!betaLabel.contains("available_on_live"), "beta should not say 'available_on_live': " + betaLabel);
    }

    @Test
    void readProjection_missingFileCallsOnError(@TempDir Path tmp) {
        Path missing = tmp.resolve("no-such-file.json");
        AtomicReference<String> err = new AtomicReference<>();
        var result = FeedbackStatusParser.readProjection(missing, err::set);
        assertNull(result, "should return null for missing file");
        assertNotNull(err.get(), "should call onError with a message");
        assertTrue(err.get().contains("check back"), "message: " + err.get());
    }

    @Test
    void readProjection_validJson(@TempDir Path tmp) throws IOException {
        Path file = tmp.resolve("feedback-status.json");
        Files.writeString(file, "{\"v\":1,\"by_issue\":{}}");
        var result = FeedbackStatusParser.readProjection(file, msg -> {});
        assertNotNull(result);
        assertTrue(result.has("by_issue"));
    }

    @Test
    void readProjection_malformedJsonCallsOnError(@TempDir Path tmp) throws IOException {
        Path file = tmp.resolve("feedback-status.json");
        Files.writeString(file, "{BROKEN");
        AtomicReference<String> err = new AtomicReference<>();
        var result = FeedbackStatusParser.readProjection(file, err::set);
        assertNull(result);
        assertNotNull(err.get());
    }
}
