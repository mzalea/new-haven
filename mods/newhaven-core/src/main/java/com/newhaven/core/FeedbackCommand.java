package com.newhaven.core;

import com.google.gson.JsonObject;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** Personal feedback inbox. Only the server-authored outbox carries player identity. */
@EventBusSubscriber(modid = NewHavenCoreMod.MOD_ID)
public final class FeedbackCommand {
    private FeedbackCommand() {}
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("MMM d HH:mm 'UTC'").withZone(ZoneOffset.UTC);
    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("feedback").executes(FeedbackCommand::help)
            .then(Commands.literal("status").executes(c -> list(c,1,false))
                .then(Commands.argument("reference",StringArgumentType.word()).executes(FeedbackCommand::detail)))
            .then(Commands.literal("list").executes(c -> list(c,1,false))
                .then(Commands.argument("page",IntegerArgumentType.integer(1)).executes(c -> list(c,IntegerArgumentType.getInteger(c,"page"),false))))
            .then(Commands.literal("history")
                .then(Commands.argument("reference",StringArgumentType.word()).executes(c -> history(c,1))
                    .then(Commands.argument("page",IntegerArgumentType.integer(1)).executes(c -> history(c,IntegerArgumentType.getInteger(c,"page"))))))
            .then(Commands.literal("reply")
                .then(Commands.argument("reference",StringArgumentType.word())
                    .then(Commands.argument("message",StringArgumentType.greedyString()).executes(FeedbackCommand::reply))))
            .then(Commands.literal("admin").requires(s -> s.hasPermission(2))
                .then(Commands.literal("list").executes(c -> list(c,1,true))
                    .then(Commands.argument("page",IntegerArgumentType.integer(1)).executes(c -> list(c,IntegerArgumentType.getInteger(c,"page"),true)))))
            .then(Commands.argument("message",StringArgumentType.greedyString()).executes(FeedbackCommand::submit)));
    }
    private static void say(CommandSourceStack s,String text) { s.sendSuccess(() -> Component.literal(text),false); }
    private static MutableComponent action(String label,String command,boolean suggest) {
        var text = Component.literal(label).withStyle(ChatFormatting.AQUA);
        if (command.matches("/feedback [A-Za-z0-9# /-]+")) text.withStyle(style -> style.withClickEvent(
            new ClickEvent(suggest ? ClickEvent.Action.SUGGEST_COMMAND : ClickEvent.Action.RUN_COMMAND,command)));
        return text;
    }
    private static int help(CommandContext<CommandSourceStack> c) {
        var s=c.getSource();
        say(s,"/feedback <message> — send a bug or idea to the New Haven crew.");
        say(s,"Feedback and replies are shared with the GitHub issue's reviewers. Keep private information out.");
        s.sendSuccess(() -> action("[Your feedback]","/feedback status",false),false);
        return 1;
    }
    private static String date(long at) { return at > 0 ? DATE.format(Instant.ofEpochMilli(at)) : "date unavailable"; }
    private static void availability(CommandSourceStack source,FeedbackInbox.Snapshot box) {
        if (box.loading()) say(source,"Loading your saved feedback history…");
        if (box.stale()) say(source,"Showing saved information · last checked " + date(box.generatedAt()));
        if (!box.problem().isBlank()) say(source,box.problem());
        if (box.generatedAt()==0 && !box.loading() && box.problem().isBlank()) say(source,"Detailed feedback tracking is not enabled here yet. Local receipts are still saved.");
    }
    private static int list(CommandContext<CommandSourceStack> c,int page,boolean admin) throws CommandSyntaxException {
        var s=c.getSource();
        String uuid=admin && !s.isPlayer() ? "" : s.getPlayerOrException().getUUID().toString();
        var box=PlayerEventPublisher.inbox(); availability(s,box);
        var rows=FeedbackInbox.owned(box,uuid,admin);
        if (rows.isEmpty()) { say(s,box.loading() || box.stale() || box.generatedAt()==0 ? "No reports are visible in the saved information yet." : "No feedback reports yet. Use /feedback <message>.");return 1; }
        int pages=(rows.size()+4)/5;
        if (page>pages) { say(s,"That page is unavailable. There are " + pages + " pages."); return 0; }
        say(s,(admin ? "All feedback" : "Your feedback") + " · page " + page + "/" + pages);
        for (var r: rows.stream().skip((long)(page-1)*5).limit(5).toList()) {
            String badge=r.status().equals("needs_information") ? "HELP " : r.unread() ? "NEW " : "";
            if (admin && !r.owner().equalsIgnoreCase(uuid)) {
                // Admin listings are an explicit privileged view; detail/reply remain personal.
                say(s,r.reference() + " · " + r.title() + " — " + FeedbackInbox.label(r.status()));
            } else s.sendSuccess(() -> action(badge + r.reference()+" · "+r.title(),"/feedback status "+r.reference(),false),false);
            say(s,"  " + FeedbackInbox.label(r.status()) + " · updated " + date(r.updatedAt()));
        }
        if (page>1) s.sendSuccess(() -> action("[Previous]","/feedback "+(admin?"admin list ":"list ")+(page-1),false),false);
        if (page<pages) s.sendSuccess(() -> action("[Next]","/feedback "+(admin?"admin list ":"list ")+(page+1),false),false);
        return rows.size();
    }
    private static FeedbackInbox.Report find(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        var player=c.getSource().getPlayerOrException();
        var r=FeedbackInbox.find(PlayerEventPublisher.inbox(),StringArgumentType.getString(c,"reference"),player.getUUID().toString());
        if (r==null) say(c.getSource(),"That report is unavailable. Use /feedback status to find your report reference.");
        return r;
    }
    private static int detail(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        var r=find(c); if(r==null)return 0;
        var s=c.getSource(); availability(s,PlayerEventPublisher.inbox());
        say(s,r.reference()+" — "+r.title());
        say(s,"Submitted "+date(r.createdAt())+" · updated "+date(r.updatedAt()));
        say(s,"You wrote: "+r.message());
        say(s,"Status: "+FeedbackInbox.label(r.status()));
        if(!r.summary().isBlank())say(s,"Update: "+r.summary());
        if(!r.nextAction().isBlank())say(s,"Next: "+r.nextAction());
        if (r.status().equals("awaiting_review") || r.status().equals("disposition_review")) say(s,"A maintainer decision is pending; implementation is not approved.");
        var shown=r.history().stream().skip(Math.max(0,r.history().size()-3)).toList();
        showHistory(s,shown);
        for(var pending:r.pendingReplies())say(s,pending);
        s.sendSuccess(() -> action("[Add information]","/feedback reply "+r.reference()+" ",true)
            .append(Component.literal("  ")).append(action("[History]","/feedback history "+r.reference()+" 1",false)),false);
        say(s,"Replies are shared with the GitHub issue's reviewers.");
        if(r.issueNumber()>0)s.sendSuccess(() -> Component.literal("[GitHub — optional]").withStyle(style -> style.withColor(ChatFormatting.AQUA)
            .withClickEvent(new ClickEvent(ClickEvent.Action.OPEN_URL,"https://github.com/mzalea/new-haven/issues/"+r.issueNumber()))),false);
        for (var h : shown) if (!h.read()) markRead(c,r,h.sequence());
        return 1;
    }
    private static void showHistory(CommandSourceStack s,List<FeedbackInbox.Update> rows) {
        for(var h:rows) {
            say(s,date(h.at())+" · "+(h.actor().equals("worker")?"Automated investigation":h.actor().equals("operator")?"Maintainer":h.actor().equals("player")?"Player":"Earlier record")+": "+h.summary());
            if(h.relatedIssue()>0)say(s,"Related report #"+h.relatedIssue()+". Your report remains separately tracked.");
        }
    }
    private static int history(CommandContext<CommandSourceStack> c,int page) throws CommandSyntaxException {
        var r=find(c);if(r==null)return 0;
        int pages=Math.max(1,(r.history().size()+4)/5);
        if(page>pages){say(c.getSource(),"That history page is unavailable.");return 0;}
        say(c.getSource(),"History for "+r.reference()+" · page "+page+"/"+pages+" (newest first)");
        var shown=new java.util.ArrayList<>(r.history());java.util.Collections.reverse(shown);
        var rows=shown.stream().skip((long)(page-1)*5).limit(5).toList();showHistory(c.getSource(),rows);
        for (var h : rows) if (!h.read()) markRead(c,r,h.sequence());
        if(page<pages)c.getSource().sendSuccess(() -> action("[Earlier]","/feedback history "+r.reference()+" "+(page+1),false),false);
        return 1;
    }
    private static String message(CommandContext<CommandSourceStack> c) {
        String raw=StringArgumentType.getString(c,"message");
        if(raw.length()>NewHavenCoreConfig.FEEDBACK_MAX_LENGTH.get()) {
            say(c.getSource(),"That message is too long (maximum "+NewHavenCoreConfig.FEEDBACK_MAX_LENGTH.get()+" characters). Shorten it; nothing was sent.");return null;
        }
        String text=PackEvents.sanitize(raw,NewHavenCoreConfig.FEEDBACK_MAX_LENGTH.get());
        return text.isBlank()?null:text;
    }
    private static boolean append(CommandContext<CommandSourceStack> c,String type,JsonObject payload,String id) throws CommandSyntaxException {
        if(!NewHavenCoreConfig.EVENTS_ENABLED.get() || (!type.equals("feedback_read") && !NewHavenCoreConfig.FEEDBACK_ENABLED.get())) {
            if (!type.equals("feedback_read")) say(c.getSource(),"Feedback submissions are currently closed. Your saved history remains available.");
            return false;
        }
        var p=c.getSource().getPlayerOrException();
        String line=PackEvents.envelope(id,System.currentTimeMillis(),type,p.getUUID().toString(),p.getGameProfile().getName(),payload);
        try {
            PackEvents.append(FMLPaths.GAMEDIR.get().resolve(PackEvents.OUTBOX_FILE),line);
            PlayerEventPublisher.recordFeedbackEvent(com.google.gson.JsonParser.parseString(line).getAsJsonObject());return true;
        } catch(IOException e) {
            LogUtils.getLogger().error("Feedback could not be saved",e);
            say(c.getSource(),"Couldn't save that message. Nothing was confirmed; please try again.");return false;
        }
    }
    private static int submit(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        String text=message(c);if(text==null)return 0;
        String id=UUID.randomUUID().toString();var p=new JsonObject();p.addProperty("text",text);
        if(!append(c,"feedback",p,id))return 0;
        say(c.getSource(),"Saved your feedback. Issue creation is pending; you don't need to submit again.");
        say(c.getSource(),"Shared with the GitHub issue's reviewers. Keep private information out of feedback.");
        c.getSource().sendSuccess(() -> action("[View saved report]","/feedback status R-"+id,false),false);return 1;
    }
    private static int reply(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        var r=find(c);if(r==null)return 0;
        if(r.issueNumber()<1){say(c.getSource(),"Wait until this report has an issue number before adding a reply.");return 0;}
        String text=message(c);if(text==null)return 0;
        var p=new JsonObject();p.addProperty("reportEventId",r.eventId());p.addProperty("text",text);
        if(!append(c,"feedback_reply",p,UUID.randomUUID().toString()))return 0;
        say(c.getSource(),"Reply saved for publication to this report's GitHub reviewers. It will appear in your report history when published.");return 1;
    }
    private static void markRead(CommandContext<CommandSourceStack> c,FeedbackInbox.Report r,long sequence) throws CommandSyntaxException {
        if(sequence<=r.readSequence() || r.issueNumber()<1)return;
        var p=new JsonObject();p.addProperty("reportEventId",r.eventId());p.addProperty("sequence",sequence);
        append(c,"feedback_read",p,UUID.randomUUID().toString());
    }
}
