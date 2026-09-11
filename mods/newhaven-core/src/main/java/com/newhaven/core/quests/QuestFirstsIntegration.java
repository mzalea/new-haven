package com.newhaven.core.quests;

import com.newhaven.core.Calendar;
import com.newhaven.core.CalendarMath;
import com.newhaven.core.NewHavenCoreConfig;
import dev.architectury.event.EventResult;
import dev.ftb.mods.ftbquests.events.ObjectCompletedEvent;
import dev.ftb.mods.ftbquests.quest.Quest;
import dev.ftb.mods.ftbquests.quest.ServerQuestFile;
import dev.ftb.mods.ftbquests.quest.TeamData;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The FTB-facing half of quest server-firsts — loaded only when {@code ftbquests} is present (see
 * {@code NewHavenCoreMod}), so nothing here is class-loaded on a pack without FTB and startup never
 * breaks in its absence. It:
 *
 * <ul>
 *   <li>listens on FTB's supported {@link ObjectCompletedEvent#QUEST} to record the first completion of
 *       each quest, naming a player only when FTB provides one unambiguous candidate ({@link
 *       QuestFirstAttribution});</li>
 *   <li>migrates already-completed quests to a dateless "before records began" marker once tracking
 *       begins, without inventing identity or date;</li>
 *   <li>syncs the full ledger to each player on login and broadcasts each new first as it lands.</li>
 * </ul>
 *
 * <p>Persistence lives in {@link QuestFirstsSavedData} (New Haven's own file), independent of FTB, so
 * records survive both restarts and ordinary FTB resets.
 */
public final class QuestFirstsIntegration {

    private static final Logger LOG = LoggerFactory.getLogger(QuestFirstsIntegration.class);

    private static MinecraftServer server;
    // Migration runs once per server boot; tied to the live server instance so a reload re-migrates.
    private static MinecraftServer migratedFor;

    private QuestFirstsIntegration() {}

    /** Wire up the FTB completion listener and the game-bus handlers. Called from mod setup. */
    public static void install() {
        ObjectCompletedEvent.QUEST.register(QuestFirstsIntegration::onQuestCompleted);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.register(QuestFirstsIntegration.class);
        LOG.info("Quest server-firsts tracking installed (FTB Quests present)");
    }

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        server = event.getServer();
    }

    /** Send the joining player the full ledger; also a safety-net migration if FTB loaded late. */
    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!NewHavenCoreConfig.QUEST_FIRSTS_ENABLED.get()) {
            return;
        }
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        ensureMigrated(player.server, null);
        QuestFirstsSavedData data = QuestFirstsSavedData.get(player.serverLevel());
        PacketDistributor.sendToPlayer(player,
                new QuestFirstsSyncPayload(data.ledger().toJsonString(), false));
    }

    /**
     * Record the first completion of a quest. First-writer-wins: an already-recorded quest is a no-op,
     * so re-completing after an FTB reset never overwrites the original first, and races on the single
     * server thread resolve to whichever completion the game delivered first.
     */
    private static EventResult onQuestCompleted(ObjectCompletedEvent.QuestEvent event) {
        try {
            if (!NewHavenCoreConfig.QUEST_FIRSTS_ENABLED.get() || server == null) {
                return EventResult.pass();
            }
            Quest quest = event.getQuest();
            if (QuestFirstsPolicy.EXCLUDED_CHAPTER_FILENAMES.contains(quest.getChapter().getFilename())) {
                return EventResult.pass();
            }
            String questId = quest.getCodeString();
            ensureMigrated(server, questId);
            ServerLevel overworld = server.overworld();
            QuestFirstsSavedData data = QuestFirstsSavedData.get(overworld);
            if (data.ledger().contains(questId)) {
                return EventResult.pass();
            }

            QuestFirst.Stamp stamp = stampNow(overworld);
            TeamData team = event.getData();
            Optional<UUID> teamId = Optional.ofNullable(team.getTeamId());
            Optional<String> teamName = Optional.ofNullable(team.getName());

            List<QuestFirstAttribution.Candidate> candidates =
                    candidates(event.getNotifiedPlayers(), event.getOnlineMembers());
            QuestFirst first = QuestFirstAttribution.choose(candidates)
                    .map(c -> QuestFirst.player(questId, c.id(), c.name(), teamId, teamName, stamp))
                    .orElseGet(() -> QuestFirst.unknown(questId, teamId, teamName, stamp));

            if (data.ledger().claim(first)) {
                data.setDirty();
                if (NewHavenCoreConfig.QUEST_FIRSTS_ENABLED.get()) {
                    PacketDistributor.sendToAllPlayers(
                            new QuestFirstsSyncPayload(QuestFirstsLedger.of(first).toJsonString(), true));
                }
            }
        } catch (RuntimeException | LinkageError e) {
            // Never let a bookkeeping hiccup interfere with the actual quest completion.
            LOG.warn("Quest server-first hook failed", e);
        }
        return EventResult.pass();
    }

    /** Prefer FTB's notified players (who actually progressed it), fall back to the team's online members. */
    private static List<QuestFirstAttribution.Candidate> candidates(
            List<ServerPlayer> notified, List<ServerPlayer> online) {
        List<ServerPlayer> source = (notified != null && !notified.isEmpty()) ? notified : online;
        Map<UUID, String> byId = new LinkedHashMap<>();
        if (source != null) {
            for (ServerPlayer p : source) {
                if (p != null) {
                    byId.putIfAbsent(p.getUUID(), p.getGameProfile().getName());
                }
            }
        }
        List<QuestFirstAttribution.Candidate> out = new ArrayList<>(byId.size());
        byId.forEach((id, name) -> out.add(new QuestFirstAttribution.Candidate(id, name)));
        return out;
    }

    private static QuestFirst.Stamp stampNow(ServerLevel overworld) {
        long totalDays = CalendarMath.totalDays(overworld.getDayTime());
        return new QuestFirst.Stamp(
                Calendar.subSeasonKey(overworld, totalDays),
                CalendarMath.yearOf(totalDays),
                CalendarMath.dayOfYear(totalDays));
    }

    /**
     * One-shot per boot: mark every quest that is already complete (in any team's data) but not yet in
     * our ledger as a dateless pre-records first. Idempotent — a quest we already track is skipped, so a
     * genuine first recorded live is never clobbered, and a quest cleared by an FTB reset is not
     * re-marked because it is no longer completed by any team.
     */
    private static synchronized void ensureMigrated(MinecraftServer srv, String completingQuestId) {
        if (srv == null || srv == migratedFor) {
            return;
        }
        ServerQuestFile file = ServerQuestFile.INSTANCE;
        if (file == null) {
            return; // FTB not ready yet; a later login will retry.
        }
        migratedFor = srv;
        QuestFirstsSavedData data = QuestFirstsSavedData.get(srv.overworld());
        List<TeamData> teams = new ArrayList<>(file.getAllTeamData());
        boolean[] changed = {false};
        file.forAllQuests(quest -> {
            if (QuestFirstsPolicy.EXCLUDED_CHAPTER_FILENAMES.contains(quest.getChapter().getFilename())) {
                return;
            }
            String questId = quest.getCodeString();
            if (questId.equals(completingQuestId) || data.ledger().contains(questId)) {
                return;
            }
            for (TeamData team : teams) {
                if (team.isCompleted(quest)) {
                    if (data.ledger().markPreRecords(questId)) {
                        changed[0] = true;
                    }
                    break;
                }
            }
        });
        if (changed[0]) {
            data.setDirty();
            LOG.info("Migrated pre-existing FTB quest completions to 'before records began'");
        }
    }
}
