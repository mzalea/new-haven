package com.newhaven.core;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.LinkedHashMap;
import java.util.Map;

/** Incremental off-tick replay of server-authored events. The outbox remains the durable receipt. */
final class FeedbackLocalJournal {
    private final Map<String, JsonObject> entries = new LinkedHashMap<>();
    private long offset;
    private Object fileKey;
    private boolean caughtUp;

    synchronized void refresh(Path path) throws java.io.IOException {
        if (!Files.exists(path)) { caughtUp = true; return; }
        var attrs = Files.readAttributes(path, BasicFileAttributes.class);
        if (attrs.size() < offset || (fileKey != null && !fileKey.equals(attrs.fileKey()))) {
            // Retain known receipts on rotation; replayed operation IDs deduplicate.
            offset = 0;
        }
        fileKey = attrs.fileKey();
        try (var file = new RandomAccessFile(path.toFile(), "r")) {
            file.seek(offset);
            long start = offset;
            while (file.getFilePointer() - start < 256 * 1024) {
                long before = file.getFilePointer();
                String line = file.readLine();
                if (line == null) break;
                // Do not acknowledge a partially written final line.
                long end = file.getFilePointer();
                file.seek(end - 1);
                if (file.read() != '\n') { file.seek(before); break; }
                file.seek(end);
                try {
                    accept(JsonParser.parseString(new String(line.getBytes(StandardCharsets.ISO_8859_1), StandardCharsets.UTF_8)).getAsJsonObject());
                } catch (RuntimeException ignored) { /* Unrelated/malformed lines never prevent later receipt recovery. */ }
                offset = end;
            }
            caughtUp = offset >= file.length();
        }
    }

    synchronized void accept(JsonObject event) {
        String type = FeedbackInbox.text(event,"type");
        if (!type.equals("feedback") && !type.equals("feedback_reply") && !type.equals("feedback_read")) return;
        String id = FeedbackInbox.text(event,"id");
        if (!id.isBlank()) entries.putIfAbsent(id,event.deepCopy());
    }
    synchronized java.util.List<JsonObject> snapshot() { return entries.values().stream().map(JsonObject::deepCopy).toList(); }
    synchronized boolean caughtUp() { return caughtUp; }
}
