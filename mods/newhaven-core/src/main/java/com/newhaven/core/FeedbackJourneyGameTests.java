package com.newhaven.core;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

/** Opt-in actual command/file roundtrip, never an authenticated player claim. */
@net.neoforged.neoforge.gametest.GameTestHolder("newhaven_feedback_fixture")
@net.neoforged.neoforge.gametest.PrefixGameTestTemplate(false)
public class FeedbackJourneyGameTests {
    @GameTest(template="arena", timeoutTicks=120000)
    public void standaloneWorkerRoundtrip(GameTestHelper helper) throws Exception {
        helper.assertTrue(System.getenv("GITHUB_TOKEN")==null && System.getenv("GH_TOKEN")==null,"native engine must not inherit job tokens");
        Path dir=FMLPaths.GAMEDIR.get().toAbsolutePath().normalize();
        String expected=System.getenv("NH_FEEDBACK_FIXTURE_DIR");
        helper.assertTrue(expected!=null && dir.equals(Path.of(expected).toAbsolutePath().normalize()),"explicit isolated fixture directory required");
        JsonObject fixture=read(dir.resolve("fixture.json"));
        helper.assertTrue("synthetic-feedback-canary".equals(fixture.get("kind").getAsString()) && fixture.get("schema").getAsInt()==1,"fixture marker required");
        var expectedClasses=fixture.getAsJsonObject("classHashes");
        helper.assertTrue(expectedClasses!=null && expectedClasses.size()>0,"exact implementation class identity required");
        for(var item:expectedClasses.entrySet()) {
            try(var input=FeedbackJourneyGameTests.class.getClassLoader().getResourceAsStream(item.getKey())) {
                helper.assertTrue(input!=null,"candidate class resource is missing: "+item.getKey());
                String digest=java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(input.readAllBytes()));
                helper.assertTrue(digest.equals(item.getValue().getAsString()),"runtime class resource differs from candidate jar: "+item.getKey());
            }
        }
        var alice=FakePlayerFactory.get(helper.getLevel(),new GameProfile(UUID.fromString(fixture.get("alice").getAsString()),"FixtureAlice"));
        var bob=FakePlayerFactory.get(helper.getLevel(),new GameProfile(UUID.fromString(fixture.get("bob").getAsString()),"FixtureBob"));
        var capture=new Capture();var source=alice.createCommandSourceStack().withPermission(0).withSource(capture);
        boolean resume="resume".equals(System.getenv("NH_FEEDBACK_STAGE"));
        JsonObject state=resume?read(dir.resolve("core-state.json")):new JsonObject();
        if (!resume) {
            command(helper,source,capture,"feedback SYNTHETIC automation canary "+fixture.get("canaryId").getAsString());
            helper.assertTrue(capture.text().contains("Saved your feedback") && capture.text().contains("pending"),"native submission must save pending receipt");
            String click=capture.messages.stream().flatMap(c->all(c).stream()).map(c->c.getStyle().getClickEvent())
                .filter(java.util.Objects::nonNull).map(e->e.getValue()).filter(s->s.startsWith("/feedback status R-")).findFirst().orElseThrow();
            state.addProperty("eventId",click.substring("/feedback status R-".length()));
            command(helper,source,capture,click.substring(1));
            helper.assertTrue(capture.text().contains("SYNTHETIC automation canary"),"native local receipt resolves before worker mapping");
            state.addProperty("classCount",expectedClasses.size());
            state.addProperty("classSource",String.valueOf(FeedbackCommand.class.getProtectionDomain().getCodeSource().getLocation()));
            state.addProperty("phase","submitted");write(dir.resolve("core-state.json"),state);
        }
        poll(helper,dir,alice,bob,source,capture,state,resume,0);
    }
    private static void poll(GameTestHelper h,Path dir,ServerPlayer alice,ServerPlayer bob,CommandSourceStack source,Capture capture,JsonObject state,boolean resume,int stage) {
        h.runAfterDelay(stage==1?1:10,()->{
            try {
                // GameTestServer advances untimed ticks. Yield only in this opt-in
                // fixture so real worker/HTTP/file IO has bounded wall-clock time.
                Thread.sleep(10);
                var box=PlayerEventPublisher.inbox();var report=FeedbackInbox.find(box,"R-"+state.get("eventId").getAsString(),alice.getUUID().toString());
                if (resume) {
                    if(report==null || report.history().stream().noneMatch(x->x.operationId().startsWith("reply:"))){poll(h,dir,alice,bob,source,capture,state,true,stage);return;}
                    h.assertTrue(report.pendingReplies().isEmpty(),"published answer survives native restart without pending duplicate");
                    command(h,source,capture,"feedback status R-"+report.eventId());
                    h.assertTrue(capture.text().contains("AUTOMATED fixture answer") && capture.text().contains("SYNTHETIC automation canary"),"native restart restores actual worker history and original");
                    state.addProperty("phase","core-resumed");write(dir.resolve("core-state.json"),state);h.succeed();return;
                }
                if(stage==0) {
                    if(report==null || !report.status().equals("needs_information") || report.history().size()!=7 || FeedbackInbox.owned(box,alice.getUUID().toString(),false).size()!=6){poll(h,dir,alice,bob,source,capture,state,false,0);return;}
                    command(h,source,capture,"feedback list 1");h.assertTrue(capture.text().contains("page 1/2"),"actual list command has multiple pages");
                    long links=capture.messages.stream().flatMap(c->all(c).stream()).map(c->c.getStyle().getClickEvent()).filter(java.util.Objects::nonNull).filter(e->e.getValue().startsWith("/feedback status ")).count();
                    h.assertTrue(links==5,"list displays exactly five linked reports");
                    command(h,source,capture,"feedback list 2");h.assertTrue(capture.text().contains("page 2/2"),"second personal list page works");
                    String number=Integer.toString(report.issueNumber());
                    var denied=new Capture();var foreign=bob.createCommandSourceStack().withPermission(2).withSource(denied);
                    for(String cmd:List.of("feedback status "+number,"feedback history "+number,"feedback reply "+number+" foreign fixture answer")){
                        command(h,foreign,denied,cmd);h.assertTrue(denied.text().contains("unavailable") && !denied.text().contains("SYNTHETIC automation canary"),"foreign privileged player must not read/reply");
                    }
                    NewHavenCoreConfig.FEEDBACK_ENABLED.set(false);
                    try {
                        long before=Files.size(dir.resolve("events.jsonl"));
                        command(h,source,capture,"feedback disabled fixture submission");
                        h.assertTrue(capture.text().contains("closed") && Files.size(dir.resolve("events.jsonl"))==before,"disabled intake must not append a submission");
                        command(h,source,capture,"feedback history "+number+" 1");
                        h.assertTrue(capture.text().contains("page 1/2") && !capture.text().contains("Report received."),"native history stays available with intake disabled; page1 excludes oldest entries");
                    } finally { NewHavenCoreConfig.FEEDBACK_ENABLED.set(true); }
                    var changed=FeedbackInbox.find(PlayerEventPublisher.inbox(),number,alice.getUUID().toString());
                    h.assertTrue(changed.history().stream().filter(x->x.read()).count()==5,"only five displayed history sequences marked read");
                    command(h,source,capture,"feedback history "+number+" 2");
                    h.assertTrue(capture.text().contains("page 2/2") && capture.text().contains("Report received."),"history page2 exposes older entries");
                    state.addProperty("phase","native-pages-verified");write(dir.resolve("core-state.json"),state);
                    poll(h,dir,alice,bob,source,capture,state,false,1);return;
                }
                var control=readIfPresent(dir.resolve("harness-state.json"));
                if(stage==1 && "reconnect".equals(FeedbackInbox.text(control,"phase"))) {
                    var server=h.getLevel().getServer();
                    var busyField=PlayerEventPublisher.class.getDeclaredField("IO_BUSY");busyField.setAccessible(true);
                    var busy=(java.util.concurrent.atomic.AtomicBoolean)busyField.get(null);
                    if(server.getTickCount()%100!=0 || busy.get()){poll(h,dir,alice,bob,source,capture,state,false,1);return;}
                    // The real publisher synchronously captures identities before its
                    // async IO. Never expose a FakePlayer to normal tick/network work.
                    fixtureOnline(h,alice,true);
                    try { PlayerEventPublisher.onTick(new net.neoforged.neoforge.event.tick.ServerTickEvent.Post(()->true,server)); }
                    finally { fixtureOnline(h,alice,false); }
                    h.assertTrue(!server.getPlayerList().getPlayers().contains(alice),"fixture membership removed before normal tick processing");
                    // Keep this opt-in tick parked while the actual 5s worker poll
                    // consumes the snapshot, before a normal empty snapshot replaces it.
                    long until=System.nanoTime()+java.util.concurrent.TimeUnit.SECONDS.toNanos(10);
                    while(!"notice-verified".equals(FeedbackInbox.text(readIfPresent(dir.resolve("harness-state.json")),"phase")) && System.nanoTime()<until)Thread.sleep(10);
                    h.assertTrue("notice-verified".equals(FeedbackInbox.text(readIfPresent(dir.resolve("harness-state.json")),"phase")),"real worker must acknowledge captured snapshot within wall-clock bound");
                    state.addProperty("phase","simulated-reconnect");write(dir.resolve("core-state.json"),state);
                    poll(h,dir,alice,bob,source,capture,state,false,2);return;
                }
                if(stage==2 && "notice-verified".equals(FeedbackInbox.text(control,"phase"))) {
                    command(h,source,capture,"feedback reply "+report.issueNumber()+" AUTOMATED fixture answer");
                    h.assertTrue(capture.text().contains("Reply saved"),"native reply persists actual outbox event");
                    state.addProperty("phase","native-reply-saved");write(dir.resolve("core-state.json"),state);
                    poll(h,dir,alice,bob,source,capture,state,false,3);return;
                }
                if(stage==3 && report!=null && report.status().equals("being_investigated") && report.history().stream().anyMatch(x->x.operationId().startsWith("reply:"))) {
                    command(h,source,capture,"feedback status "+report.issueNumber());
                    h.assertTrue(capture.text().contains("AUTOMATED fixture answer"),"Core consumed real worker reply projection");
                    fixtureOnline(h,alice,false);
                    state.addProperty("phase","verified");write(dir.resolve("core-state.json"),state);h.succeed();return;
                }
                poll(h,dir,alice,bob,source,capture,state,false,stage);
            } catch(Exception e) { try { fixtureOnline(h,alice,false); } catch(Exception ignored) {} h.fail("fixture journey: "+e); }
        });
    }
    @SuppressWarnings("unchecked")
    private static void fixtureOnline(GameTestHelper h,ServerPlayer player,boolean online) throws Exception {
        // getPlayers() is an immutable view. Only this opt-in fixture touches the
        // backing list; this models snapshot membership, NOT network authentication.
        var list=h.getLevel().getServer().getPlayerList();
        var field=net.minecraft.server.players.PlayerList.class.getDeclaredField("players");field.setAccessible(true);
        var players=(List<ServerPlayer>)field.get(list);
        if(online && !players.contains(player))players.add(player);else if(!online)players.remove(player);
    }
    private static void command(GameTestHelper h,CommandSourceStack source,Capture c,String command) throws Exception {
        c.messages.clear();h.getLevel().getServer().getCommands().getDispatcher().execute(command,source);
    }
    private static JsonObject read(Path path) throws Exception{return JsonParser.parseString(Files.readString(path)).getAsJsonObject();}
    private static JsonObject readIfPresent(Path p) throws Exception{return Files.exists(p)?read(p):new JsonObject();}
    private static void write(Path path,JsonObject value) throws Exception {
        var temporary=path.resolveSibling(path.getFileName()+".next");Files.writeString(temporary,value.toString());Files.move(temporary,path,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
    }
    private static List<Component> all(Component c){var out=new ArrayList<Component>();out.add(c);for(var s:c.getSiblings())out.addAll(all(s));return out;}
    private static final class Capture implements CommandSource {
        final List<Component> messages=new ArrayList<>();
        public void sendSystemMessage(Component c){messages.add(c);}
        public boolean acceptsSuccess(){return true;}public boolean acceptsFailure(){return true;}public boolean shouldInformAdmins(){return false;}
        String text(){return messages.stream().map(Component::getString).reduce("",(a,b)->a+"\n"+b);}
    }
}
