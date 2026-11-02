package com.newhaven.core.gametest;

import com.mojang.authlib.GameProfile;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.commands.CommandSource;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

@net.neoforged.neoforge.gametest.GameTestHolder("newhaven_core")
@net.neoforged.neoforge.gametest.PrefixGameTestTemplate(false)
public class FeedbackWorkflowGameTests {
    @GameTest(template="newhavencoregametests.arena")
    public void realCommandsKeepReceiptsPersonalAndAdminViewExplicit(GameTestHelper helper) throws Exception {
        var dispatcher=helper.getLevel().getServer().getCommands().getDispatcher();
        var alice=FakePlayerFactory.get(helper.getLevel(),new GameProfile(UUID.randomUUID(),"FeedbackAlice"));
        var bob=FakePlayerFactory.get(helper.getLevel(),new GameProfile(UUID.randomUUID(),"FeedbackBob"));
        var capture=new Capture();var source=alice.createCommandSourceStack().withPermission(0).withSource(capture);
        dispatcher.execute("feedback",source);
        helper.assertTrue(capture.text().contains("reviewers"),"help explains publication audience");
        capture.messages.clear();
        dispatcher.execute("feedback A unique corn maze report",source);
        helper.assertTrue(capture.text().contains("Saved your feedback"),"submission must confirm local saving");
        helper.assertTrue(capture.text().contains("pending"),"must not claim issue creation before sidecar confirmation");
        String command=capture.messages.stream().map(c->c.getStyle().getClickEvent()).filter(java.util.Objects::nonNull)
            .map(e->e.getValue()).filter(s->s.startsWith("/feedback status R-")).findFirst().orElseThrow();
        capture.messages.clear();dispatcher.execute(command.substring(1),source);
        helper.assertTrue(capture.text().contains("You wrote: A unique corn maze report"),"own receipt resolves before GitHub mapping");
        var foreign=new Capture();var other=bob.createCommandSourceStack().withPermission(2).withSource(foreign);
        dispatcher.execute(command.substring(1),other);
        helper.assertFalse(foreign.text().contains("corn maze"),"operator's personal lookup must not expose another player's report");
        foreign.messages.clear();dispatcher.execute("feedback status",other);
        helper.assertFalse(foreign.text().contains("corn maze"),"operator's default inbox remains personal");
        foreign.messages.clear();dispatcher.execute("feedback admin list",other);
        helper.assertTrue(foreign.text().contains("corn maze"),"explicit privileged list can inspect report titles");
        helper.assertFalse(dispatcher.getRoot().getChild("feedback").getChild("admin").canUse(source),"ordinary players cannot access admin listing");
        helper.succeed();
    }
    @GameTest(template="newhavencoregametests.arena")
    public void overlengthSubmissionIsRejectedInsteadOfTruncated(GameTestHelper helper) throws Exception {
        var player=FakePlayerFactory.get(helper.getLevel(),new GameProfile(UUID.randomUUID(),"FeedbackLimit"));
        var capture=new Capture();
        int result=helper.getLevel().getServer().getCommands().getDispatcher().execute("feedback "+"x".repeat(2001),
            player.createCommandSourceStack().withPermission(0).withSource(capture));
        helper.assertTrue(result==0 && capture.text().contains("nothing was sent"),"oversized input must not silently truncate or submit");
        helper.succeed();
    }
    private static final class Capture implements CommandSource {
        final List<Component> messages=new ArrayList<>();
        @Override public void sendSystemMessage(Component message){messages.add(message);}
        @Override public boolean acceptsSuccess(){return true;}
        @Override public boolean acceptsFailure(){return true;}
        @Override public boolean shouldInformAdmins(){return false;}
        String text(){return messages.stream().map(Component::getString).reduce("",(a,b)->a+"\n"+b);}
    }
}
