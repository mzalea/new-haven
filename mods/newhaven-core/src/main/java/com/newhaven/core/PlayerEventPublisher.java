package com.newhaven.core;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.slf4j.Logger;

/**
 * Emits a {@code player_join} event to the pack event outbox when a player logs in.
 *
 * <p>Historical join events remain compatible with the event channel. A fresh
 * online snapshot, refreshed periodically, drives sidecar notification delivery.
 * Projection reads and snapshot writes run off the server tick with one I/O job
 * in flight; only collecting the current player identities happens on the tick.
 *
 * <p>Writing to the outbox is best-effort: a failed write is logged but does not prevent login.
 * Periodic online snapshots still let the sidecar discover the player.
 */
@EventBusSubscriber(modid = NewHavenCoreMod.MOD_ID)
public final class PlayerEventPublisher {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final AtomicBoolean IO_BUSY = new AtomicBoolean();
    private static volatile JsonObject statusCache;

    private static volatile JsonObject inboxProjection;
    private static volatile String inboxProblem = "";
    private static final FeedbackLocalJournal LOCAL = new FeedbackLocalJournal();
    static JsonObject statusProjection() { return statusCache; }
    static FeedbackInbox.Snapshot inbox() {
        var p = inboxProjection;
        boolean stale = p != null && (System.currentTimeMillis() - FeedbackInbox.number(p,"generatedAt") > 30000 || !inboxProblem.isEmpty());
        return FeedbackInbox.build(p,LOCAL.snapshot(),!LOCAL.caughtUp(),stale,inboxProblem);
    }
    static void recordFeedbackEvent(JsonObject event) { LOCAL.accept(event); }


    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post event) {
        if (!NewHavenCoreConfig.EVENTS_ENABLED.get() || event.getServer().getTickCount() % 100 != 0
                || !IO_BUSY.compareAndSet(false, true)) return;
        JsonObject snapshot = new JsonObject();
        snapshot.addProperty("v", 1);
        snapshot.addProperty("ts", System.currentTimeMillis());
        JsonArray players = new JsonArray();
        for (var player : event.getServer().getPlayerList().getPlayers()) {
            JsonObject identity = new JsonObject();
            identity.addProperty("uuid", player.getUUID().toString());
            identity.addProperty("name", player.getGameProfile().getName());
            players.add(identity);
        }
        snapshot.add("players", players);
        var directory = FMLPaths.GAMEDIR.get();
        CompletableFuture.runAsync(() -> {
            try {
                var tmp = directory.resolve("feedback-online.json.tmp");
                Files.writeString(tmp, snapshot.toString());
                Files.move(tmp, directory.resolve("feedback-online.json"),
                        StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                LOCAL.refresh(directory.resolve(PackEvents.OUTBOX_FILE));
                var legacy = FeedbackStatusParser.readProjection(directory.resolve(FeedbackStatusParser.STATUS_FILE),
                        msg -> LOGGER.debug("Feedback projection: {}", msg));
                if (legacy != null) statusCache = legacy;
                var fresh = FeedbackInbox.readV2(directory);
                if (fresh != null) { inboxProjection = fresh; inboxProblem = ""; }
                else if ((inboxProjection == null || FeedbackInbox.number(inboxProjection,"generatedAt") == 0) && legacy != null) {
                    JsonObject converted = new JsonObject();
                    converted.addProperty("v",2);
                    converted.addProperty("generatedAt",0);
                    JsonObject reports = new JsonObject();
                    for (var pair : FeedbackInbox.object(legacy,"by_issue").entrySet()) {
                        if (!pair.getValue().isJsonObject()) continue;
                        var row = pair.getValue().getAsJsonObject().deepCopy();
                        row.addProperty("issueNumber",Integer.parseInt(pair.getKey()));
                        row.addProperty("text","Report #" + pair.getKey() + " (earlier status format)");
                        reports.add(FeedbackInbox.text(row,"eventId"),row);
                    }
                    converted.add("reports",reports); inboxProjection = converted;
                    inboxProblem = "Detailed tracking is not enabled yet. Showing earlier status.";
                } else if (fresh == null) inboxProblem = "Feedback tracking is not configured or temporarily unavailable.";
            } catch (Exception e) {
                inboxProblem = "Feedback updates are temporarily unavailable; showing saved information.";
                LOGGER.warn("Feedback background I/O failed; will retry", e);
            } finally { IO_BUSY.set(false); }
        });
    }

    private PlayerEventPublisher() {}

    @SubscribeEvent
    public static void onPlayerJoin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!NewHavenCoreConfig.EVENTS_ENABLED.get()) return;
        var player = event.getEntity();
        String line = PackEvents.envelope(
                UUID.randomUUID().toString(),
                System.currentTimeMillis(),
                "player_join",
                player.getUUID().toString(),
                player.getGameProfile().getName(),
                new JsonObject());
        try {
            PackEvents.append(FMLPaths.GAMEDIR.get().resolve(PackEvents.OUTBOX_FILE), line);
        } catch (IOException e) {
            LOGGER.warn("Failed to write player_join event for {} — periodic snapshot will refresh online state",
                    player.getGameProfile().getName(), e);
        }
    }
}
