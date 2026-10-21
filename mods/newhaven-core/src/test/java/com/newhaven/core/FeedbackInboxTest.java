package com.newhaven.core;

import static org.junit.jupiter.api.Assertions.*;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class FeedbackInboxTest {
    private static final String OWNER="069a79f4-44e9-4726-a5be-fca90e38aaf5";
    private static JsonObject projection() {
        return JsonParser.parseString("""
          {"v":2,"generatedAt":1000,"reports":{
           "a":{"eventId":"a","issueNumber":42,"playerUuid":"069a79f4-44e9-4726-a5be-fca90e38aaf5","text":"Original report","status":"awaiting_review","createdAt":10,"updatedAt":20,
             "history":[{"sequence":1,"at":10,"actor":"player","summary":"Received"},{"sequence":3,"at":20,"actor":"worker","summary":"A proposal, not approval"}]},
           "foreign":{"eventId":"foreign","issueNumber":99,"playerUuid":"other","text":"Private","status":"needs_information"}}}
          """).getAsJsonObject();
    }
    private static JsonObject event(String id,String type,String payload) {
        return JsonParser.parseString("{\"id\":\""+id+"\",\"type\":\""+type+"\",\"uuid\":\""+OWNER+"\",\"ts\":15,\"payload\":"+payload+"}").getAsJsonObject();
    }
    @Test void personalLookupNeverDisclosesOtherReportsEvenWhenKnownByNumber() {
        var box=FeedbackInbox.build(projection(),List.of(),false,false,"");
        assertEquals(1,FeedbackInbox.owned(box,OWNER,false).size());
        assertEquals(2,FeedbackInbox.owned(box,OWNER,true).size());
        assertNull(FeedbackInbox.find(box,"99",OWNER));
        assertEquals("Original report",FeedbackInbox.find(box,"#42",OWNER).message());
        assertEquals("Waiting for maintainer review",FeedbackInbox.label("disposition_review"));
        assertEquals("Waiting for maintainer review",FeedbackInbox.label("awaiting_review"));
    }
    @Test void receiptSurvivesMissingProjectionAndIssueMappingDoesNotDuplicateIt() {
        var receipt=event("a","feedback","{\"text\":\"Original report\"}");
        var local=FeedbackInbox.build(null,List.of(receipt),false,false,"");
        assertEquals("queued",FeedbackInbox.find(local,"R-a",OWNER).status());
        var mapped=FeedbackInbox.build(projection(),List.of(receipt),false,false,"");
        assertEquals(1,FeedbackInbox.owned(mapped,OWNER,false).size());
        assertEquals(42,FeedbackInbox.find(mapped,"R-a",OWNER).issueNumber());
    }
    @Test void viewingOneUpdateDoesNotMarkUnshownHistoryRead() {
        var read=event("read","feedback_read","{\"reportEventId\":\"a\",\"sequence\":3}");
        var report=FeedbackInbox.find(FeedbackInbox.build(projection(),List.of(read),false,false,""),"42",OWNER);
        assertTrue(report.unread());assertFalse(report.history().getFirst().read());assertTrue(report.history().getLast().read());
        var foreignRead=read.deepCopy();foreignRead.addProperty("uuid","other");
        var untouched=FeedbackInbox.find(FeedbackInbox.build(projection(),List.of(foreignRead),false,false,""),"42",OWNER);
        assertFalse(untouched.history().getLast().read());
    }
    @Test void repliesRemainPendingUntilTheirExactOperationAppearsInHistory() {
        var reply=event("reply-one","feedback_reply","{\"reportEventId\":\"a\",\"text\":\"My answer\"}");
        var root=projection();
        assertEquals(1,FeedbackInbox.find(FeedbackInbox.build(root,List.of(reply),false,false,""),"42",OWNER).pendingReplies().size());
        var r=root.getAsJsonObject("reports").getAsJsonObject("a");
        r.getAsJsonArray("history").get(1).getAsJsonObject().addProperty("operationId","reply:reply-one");
        assertTrue(FeedbackInbox.find(FeedbackInbox.build(root,List.of(reply),false,false,""),"42",OWNER).pendingReplies().isEmpty());
    }
    @Test void journalReplaysUtf8AndPartialLinesWithoutDuplicatesOrLosingReceiptsOnRotation(@TempDir Path dir) throws Exception {
        Path file=dir.resolve("events.jsonl");String line=event("a","feedback","{\"text\":\"café corn\"}").toString();
        Files.writeString(file,line);var journal=new FeedbackLocalJournal();journal.refresh(file);
        assertFalse(journal.caughtUp());assertTrue(journal.snapshot().isEmpty());
        Files.writeString(file,line+"\n");journal.refresh(file);journal.refresh(file);
        assertTrue(journal.caughtUp());assertEquals(1,journal.snapshot().size());
        assertEquals("café corn",FeedbackInbox.text(FeedbackInbox.object(journal.snapshot().getFirst(),"payload"),"text"));
        var recovered=new FeedbackLocalJournal();recovered.refresh(file);assertEquals(1,recovered.snapshot().size());
        Files.writeString(file,"\n");journal.refresh(file);assertEquals(1,journal.snapshot().size());
    }
    @Test void pendingReplyFromSidecarRemainsVisibleWithoutLocalOutbox() {
        var root=projection();
        root.add("pending",JsonParser.parseString("""
          [{"event_id":"reply-pending","report_event_id":"a","player_uuid":"069a79f4-44e9-4726-a5be-fca90e38aaf5","text":"Saved answer","state":"queued"}]
          """));
        var r=FeedbackInbox.find(FeedbackInbox.build(root,List.of(),false,false,""),"42",OWNER);
        assertEquals(1,r.pendingReplies().size());assertTrue(r.pendingReplies().getFirst().contains("Saved answer"));
    }
    @Test void rejectsUnsupportedAndOversizedProjection(@TempDir Path dir) throws Exception {
        Path file=dir.resolve("feedback-status-v2.json");
        Files.writeString(file,"{\"v\":9}");assertThrows(java.io.IOException.class,()->FeedbackInbox.readV2(dir));
        Files.writeString(file," ".repeat(4*1024*1024+1));assertThrows(java.io.IOException.class,()->FeedbackInbox.readV2(dir));
        Files.writeString(file,projection().toString());assertNotNull(FeedbackInbox.readV2(dir));
    }
}
