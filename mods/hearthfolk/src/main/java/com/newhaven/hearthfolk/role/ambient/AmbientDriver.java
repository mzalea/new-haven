package com.newhaven.hearthfolk.role.ambient;

import com.newhaven.hearthfolk.HearthfolkMod;
import com.newhaven.hearthfolk.economy.Season;
import com.newhaven.hearthfolk.role.farmer.SeasonBridge;
import com.newhaven.hearthfolk.village.DayClock;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Drives the ambient tier (behaviors note §2, spec §5.7) on a throttled server
 * tick, mixin-free and without touching {@code makeBrain} — the same means the
 * economy's {@link com.newhaven.hearthfolk.role.farmer.TheaterDriver} uses, but a
 * separate loop because the ambient tier has no economy and, crucially, no
 * {@code Village} record: a hamlet of only librarians and nitwits has no ledger,
 * so this driver scans villagers near <em>players</em> directly rather than
 * iterating the village registry.
 *
 * <p>Proximity to a player is exactly the right gate: the beat's whole output is
 * particles and positional sound, which only a nearby client ever perceives.
 * Villagers out of every player's range cost nothing. The scan is throttled to
 * {@value #SCAN_INTERVAL} ticks and each beat is told the {@code (from, to]}
 * game-time window so a swing or sound boundary between samples is never missed.
 */
@EventBusSubscriber(modid = HearthfolkMod.MOD_ID)
public final class AmbientDriver {

    /** Sample the beat this often — well under the 60–100 tick swing cadence. */
    static final int SCAN_INTERVAL = 10;
    /** Only villagers this close to a player run the beat (particles/sound range). */
    static final int AMBIENT_RADIUS = 48;

    private AmbientDriver() {}

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (server.getTickCount() % SCAN_INTERVAL != 0) {
            return;
        }
        for (ServerLevel level : server.getAllLevels()) {
            tickLevel(level);
        }
    }

    private static void tickLevel(ServerLevel level) {
        if (level.players().isEmpty()) {
            return;
        }
        long toTick = level.getGameTime();
        long fromTick = toTick - SCAN_INTERVAL;
        DayClock.Band band = DayClock.bandAt(level.getDayTime());
        Season season = SeasonBridge.current(level); // one read per level per scan (§3.7)

        Set<Integer> seen = new HashSet<>();
        for (ServerPlayer player : level.players()) {
            AABB box = player.getBoundingBox().inflate(AMBIENT_RADIUS);
            for (Villager villager : level.getEntitiesOfClass(Villager.class, box)) {
                if (!seen.add(villager.getId())) {
                    continue; // already handled via another player this scan
                }
                run(villager, level, band, season, fromTick, toTick);
            }
        }
    }

    private static void run(Villager villager, ServerLevel level, DayClock.Band band,
                            Season season, long fromTick, long toTick) {
        switch (AmbientBeats.classify(villager)) {
            case JOB_SITE_BEAT -> {
                VillagerProfession profession = villager.getVillagerData().getProfession();
                AmbientBeatRow row = AmbientBeatRegistry.rowFor(profession);
                JobSiteBeat.tick(villager, level, row, fromTick, toTick, band, season);
            }
            case NITWIT_LEISURE -> NitwitLeisure.tick(villager, level, band, season);
            case UNTOUCHED, WORKING_ROLE -> { /* vanilla job-hunt / the economy owns it */ }
        }
    }
}
