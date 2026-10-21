package com.newhaven.core;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Pure view model. Never trusts projection titles as commands, and never exposes foreign reports. */
final class FeedbackInbox {
    record Update(long sequence, long at, String actor, String status, String summary, String nextAction, String operationId, int relatedIssue, boolean read) {}
    record Report(String eventId, int issueNumber, String owner, String message, String status,
                  String summary, String nextAction, long createdAt, long updatedAt, long readSequence,
                  List<Update> history, List<String> pendingReplies) {
        String reference() { return issueNumber > 0 ? Integer.toString(issueNumber) : "R-" + eventId; }
        String title() { return message.length() > 52 ? message.substring(0,49) + "…" : message; }
        long latest() { return history.stream().mapToLong(Update::sequence).max().orElse(0); }
        boolean unread() { return history.stream().anyMatch(h -> h.sequence() > readSequence && !h.read()); }
    }
    record Snapshot(Map<String, Report> reports, long generatedAt, boolean loading, boolean stale, String problem) {}
    static String text(JsonObject o, String key) {
        try { return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsString() : ""; }
        catch (RuntimeException e) { return ""; }
    }
    static long number(JsonObject o,String key) {
        try { return o.get(key).getAsLong(); } catch (RuntimeException e) { return 0; }
    }
    static JsonObject object(JsonObject o,String key) {
        return o.has(key) && o.get(key).isJsonObject() ? o.getAsJsonObject(key) : new JsonObject();
    }
    static JsonObject readV2(Path directory) throws java.io.IOException {
        Path file = directory.resolve("feedback-status-v2.json");
        if (!Files.exists(file)) return null;
        try (var input = Files.newInputStream(file)) {
            byte[] data = input.readNBytes(4 * 1024 * 1024 + 1);
            if (data.length > 4 * 1024 * 1024) throw new java.io.IOException("Feedback snapshot too large");
            JsonObject root = JsonParser.parseString(new String(data,java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
            if (number(root,"v") != 2 || !root.has("reports") || !root.get("reports").isJsonObject() || number(root,"generatedAt") <= 0)
                throw new java.io.IOException("Unsupported feedback snapshot");
            return root;
        } catch (RuntimeException e) { throw new java.io.IOException("Unreadable feedback snapshot",e); }
    }
    static Snapshot build(JsonObject projection,List<JsonObject> local,boolean loading,boolean stale,String problem) {
        Map<String,Report> reports = new LinkedHashMap<>();
        if (projection != null) {
            for (var pair : object(projection,"reports").entrySet()) {
                if (!pair.getValue().isJsonObject()) continue;
                JsonObject r = pair.getValue().getAsJsonObject();
                List<Update> history = new ArrayList<>();
                java.util.Set<Long> seen = new java.util.HashSet<>();
                if (r.has("readSequences") && r.get("readSequences").isJsonArray())
                    for (var seq : r.getAsJsonArray("readSequences")) try { seen.add(seq.getAsLong()); } catch (RuntimeException ignored) {}
                JsonArray updates = r.has("history") && r.get("history").isJsonArray() ? r.getAsJsonArray("history") : new JsonArray();
                for (JsonElement element : updates) {
                    if (!element.isJsonObject()) continue;
                    var h = element.getAsJsonObject();
                    history.add(new Update(number(h,"sequence"),number(h,"at"),text(h,"actor"),text(h,"status"),text(h,"summary"),text(h,"nextAction"),text(h,"operationId"),(int)number(h,"relatedIssue"),seen.contains(number(h,"sequence"))));
                }
                reports.put(pair.getKey(),new Report(pair.getKey(),(int)number(r,"issueNumber"),text(r,"playerUuid").toLowerCase(),text(r,"text"),text(r,"status"),text(r,"summary"),text(r,"nextAction"),number(r,"createdAt"),number(r,"updatedAt"),number(r,"readSequence"),List.copyOf(history),List.of()));
            }
            // Rejected/pending submissions are durable even after the local journal rotates.
            if (projection.has("pending") && projection.get("pending").isJsonArray()) {
                for (var item : projection.getAsJsonArray("pending")) {
                    if (!item.isJsonObject()) continue;
                    var p = item.getAsJsonObject();
                    if (!text(p,"report_event_id").isEmpty()) continue;
                    String id = text(p,"event_id");
                    reports.putIfAbsent(id,new Report(id,0,text(p,"player_uuid"),text(p,"text"),text(p,"state"),"","",number(p,"created_at"),number(p,"created_at"),0,List.of(),List.of()));
                }
            }
        }
        for (var e : local) {
            if (!text(e,"type").equals("feedback")) continue;
            String id = text(e,"id");
            reports.putIfAbsent(id,new Report(id,0,text(e,"uuid").toLowerCase(),text(object(e,"payload"),"text"),"queued","Saved locally; issue creation is pending.","You do not need to submit again.",number(e,"ts"),number(e,"ts"),0,List.of(),List.of()));
        }
        for (var e : local) {
            var p = object(e,"payload");
            String id = text(p,"reportEventId");
            Report r = reports.get(id);
            if (r == null || !r.owner().equalsIgnoreCase(text(e,"uuid"))) continue;
            long read = r.readSequence();
            List<String> pending = new ArrayList<>(r.pendingReplies());
            List<Update> history = r.history();
            if (text(e,"type").equals("feedback_read")) history = history.stream().map(h -> h.sequence() == number(p,"sequence")
                ? new Update(h.sequence(),h.at(),h.actor(),h.status(),h.summary(),h.nextAction(),h.operationId(),h.relatedIssue(),true) : h).toList();
            if (text(e,"type").equals("feedback_reply")) {
                String operation = "reply:" + text(e,"id");
                boolean done = r.history().stream().anyMatch(h -> h.operationId().equals(operation));
                String state = "";
                if (projection != null && projection.has("pending") && projection.get("pending").isJsonArray())
                    for (var item : projection.getAsJsonArray("pending")) if (item.isJsonObject() && text(item.getAsJsonObject(),"event_id").equals(text(e,"id"))) state = text(item.getAsJsonObject(),"state");
                if (!done) pending.add((state.equals("rate_limited") ? "Not published (reply limit): " : "Reply awaiting publication: ") + text(p,"text"));
            }
            reports.put(id,new Report(r.eventId(),r.issueNumber(),r.owner(),r.message(),r.status(),r.summary(),r.nextAction(),r.createdAt(),r.updatedAt(),read,history,List.copyOf(pending)));
        }
        // Sidecar-persisted pending replies remain visible even if an operator rotated the local outbox.
        if (projection != null && projection.has("pending") && projection.get("pending").isJsonArray()) {
            var localIds = local.stream().map(e -> text(e,"id")).collect(java.util.stream.Collectors.toSet());
            for (var item : projection.getAsJsonArray("pending")) {
                if (!item.isJsonObject()) continue;
                var p = item.getAsJsonObject();
                if (localIds.contains(text(p,"event_id"))) continue;
                var r = reports.get(text(p,"report_event_id"));
                if (r == null || !r.owner().equalsIgnoreCase(text(p,"player_uuid"))) continue;
                var pending = new ArrayList<>(r.pendingReplies());
                pending.add((text(p,"state").equals("rate_limited") ? "Not published (reply limit): " : "Reply awaiting publication: ") + text(p,"text"));
                reports.put(r.eventId(),new Report(r.eventId(),r.issueNumber(),r.owner(),r.message(),r.status(),r.summary(),r.nextAction(),r.createdAt(),r.updatedAt(),r.readSequence(),r.history(),List.copyOf(pending)));
            }
        }
        return new Snapshot(Map.copyOf(reports),projection == null ? 0 : number(projection,"generatedAt"),loading,stale,problem);
    }
    static List<Report> owned(Snapshot snapshot,String uuid,boolean admin) {
        return snapshot.reports().values().stream().filter(r -> admin || r.owner().equalsIgnoreCase(uuid))
            .sorted(Comparator.comparingInt((Report r) -> r.status().equals("needs_information") ? 0 : r.unread() ? 1 : 2)
                .thenComparing(Comparator.comparingLong(Report::updatedAt).reversed()).thenComparing(Report::eventId)).toList();
    }
    static Report find(Snapshot snapshot,String reference,String uuid) {
        String ref = reference.startsWith("#") ? reference.substring(1) : reference;
        var matches = owned(snapshot,uuid,false).stream().filter(r -> r.reference().equalsIgnoreCase(ref)
            || (ref.startsWith("R-") && r.eventId().startsWith(ref.substring(2)))).toList();
        return matches.size() == 1 ? matches.getFirst() : null;
    }
    static String label(String status) {
        return switch (status) {
            case "queued" -> "Saved · issue creation pending";
            case "rate_limited" -> "Not filed · submission limit reached";
            case "planning" -> "Preparing a proposal";
            case "awaiting_review", "disposition_review" -> "Waiting for maintainer review";
            case "approved" -> "Approved · awaiting implementation";
            case "in_development" -> "In development";
            case "deferred" -> "Deferred by maintainer";
            case "closed" -> "Closed by maintainer";
            case "archived" -> "Archived by maintainer";
            default -> FeedbackStatusParser.statusLabel(status,null,null);
        };
    }
}
