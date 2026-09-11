package com.newhaven.core;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Surfaces New Haven's in-world calendar (see {@link Calendar}) to players across three quiet touch
 * points, each independently config-gated:
 *
 * <ul>
 *   <li><b>On join</b> — a chat two-liner: today's date, and how much in-game time slipped by while
 *       the player was away (skipped for a first-ever join or an instant relog).</li>
 *   <li><b>Dawn</b> — a once-per-in-game-day action bar (the fading text above the hotbar), so the
 *       date is a glance, not chat clutter.</li>
 *   <li><b>Season turn</b> — a chat broadcast the moment the sub-season changes (~every 16 in-game
 *       days), a rare line that reads as an event rather than a clock.</li>
 * </ul>
 *
 * <p>The dawn + season-turn checks ride the server tick, throttled to once a second and seeded on the
 * first tick after boot so a restart never re-fires a line for a day/season that was already current.
 * The away-time anchor is stored per player in {@code dayTime} ticks, so the elapsed line can report
 * hours as well as days.
 */
public final class CalendarEvents {

    private static final ResourceLocation CALENDAR_SEEN =
            ResourceLocation.fromNamespaceAndPath(NewHavenCoreMod.MOD_ID, "calendar_seen");

    // Seeded on the first tick after boot (see checkTick) so boot itself never announces.
    private static long lastDay = Long.MIN_VALUE;
    private static int lastSubIndex = -1;

    private CalendarEvents() {}

    /** Show the joining player today's date, and how long they were away. Always re-anchors their clock. */
    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!NewHavenCoreConfig.CALENDAR_ENABLED.get()) {
            return;
        }
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        long now = player.level().getDayTime();
        long totalDays = CalendarMath.totalDays(now);
        String key = Calendar.subSeasonKey(player.level(), totalDays);

        if (NewHavenCoreConfig.CALENDAR_JOIN_MESSAGE.get()) {
            // A blank line above the readout, framing it against the (blank) Xaero fair-play line that
            // lands just after — the date reads as a small card rather than loose chat.
            player.sendSystemMessage(Component.literal(" "));
            player.sendSystemMessage(Calendar.calendarCore(
                    key, CalendarMath.dayOfYear(totalDays), CalendarMath.yearOf(totalDays)));

            long lastSeen = player.getData(NewHavenCoreAttachments.PLAYER_LAST_SEEN_TICKS);
            if (lastSeen != NewHavenCoreAttachments.UNSTAMPED) {
                Component away = Calendar.elapsedLine(now - lastSeen);
                if (away != null) {
                    player.sendSystemMessage(away);
                }
            }
        }
        // Award once per login so quest 20000104/20000105 complete after the first session.
        player.awardStat(Stats.CUSTOM.get(CALENDAR_SEEN));
        // Re-anchor regardless of the join-message toggle so enabling it later can't report a huge gap.
        player.setData(NewHavenCoreAttachments.PLAYER_LAST_SEEN_TICKS, now);
    }

    /** Keep the away-time anchor current on a clean logout (login re-anchors too; this covers the gap). */
    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!NewHavenCoreConfig.CALENDAR_ENABLED.get()) {
            return;
        }
        if (event.getEntity() instanceof ServerPlayer player) {
            player.setData(NewHavenCoreAttachments.PLAYER_LAST_SEEN_TICKS, player.level().getDayTime());
        }
    }

    /** Once a second, fire the dawn action bar on a new day and the broadcast on a season turn. */
    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (!NewHavenCoreConfig.CALENDAR_ENABLED.get()) {
            return;
        }
        MinecraftServer server = event.getServer();
        if (server.getTickCount() % 20 != 0) {
            return;
        }
        ServerLevel level = server.overworld();
        long totalDays = CalendarMath.totalDays(level.getDayTime());
        String key = Calendar.subSeasonKey(level, totalDays);

        // New in-game day -> dawn action bar. Seed on the first check so boot doesn't fire one.
        if (lastDay == Long.MIN_VALUE) {
            lastDay = totalDays;
        } else if (totalDays > lastDay) {
            lastDay = totalDays;
            if (NewHavenCoreConfig.CALENDAR_DAILY_ACTIONBAR.get()) {
                MutableComponent bar = Calendar.dawnActionBar(
                        key, CalendarMath.dayOfYear(totalDays), CalendarMath.yearOf(totalDays));
                for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                    player.displayClientMessage(bar, true);
                }
            }
        }

        // Sub-season change -> broadcast. Seed on the first check so boot doesn't fire one.
        int subIndex = CalendarMath.indexOf(key);
        if (lastSubIndex == -1) {
            lastSubIndex = subIndex;
        } else if (subIndex != -1 && subIndex != lastSubIndex) {
            lastSubIndex = subIndex;
            if (NewHavenCoreConfig.CALENDAR_SEASON_ANNOUNCE.get()) {
                server.getPlayerList().broadcastSystemMessage(Calendar.seasonChange(key), false);
            }
        }
    }
}
