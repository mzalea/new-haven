package com.newhaven.hearthfolk.role.farmer;

import com.newhaven.hearthfolk.HearthfolkAttachments;
import com.newhaven.hearthfolk.HearthfolkMod;
import com.newhaven.hearthfolk.economy.EnvironmentSurvey;
import com.newhaven.hearthfolk.economy.LedgerConfig;
import com.newhaven.hearthfolk.economy.Season;
import com.newhaven.hearthfolk.village.DayClock;
import com.newhaven.hearthfolk.village.Village;
import com.newhaven.hearthfolk.village.VillageRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Drives the WORK theater's economy beat (spec §3.6/§4.1.2) on a throttled
 * server tick, mixin-free and without touching {@code makeBrain}: for each
 * village with a player inside the hibernation bubble (§3.6, within
 * {@value #WAKE_RADIUS} blocks of center), evaluate the pure {@link FarmPlan}
 * for each installed role villager and run its deposit effect ({@link FarmWork}).
 *
 * <p>The gate is the whole point of hibernation: villages with no audience never
 * enter this loop — their days resolve abstractly through the ledger instead
 * (§3.6). Villages are few and the per-village scan is bounded to the leash, so
 * this stays cheap. The visual walk/tend/fireside beats ride vanilla farmer AI;
 * this driver only moves conserved state, so it never fights vanilla navigation.
 *
 * <p>Debug note: the {@code /hearthfolk work} command runs {@link FarmWork}
 * directly, bypassing this proximity gate, so the beat is assertable over RCON
 * where no player entity exists.
 */
@EventBusSubscriber(modid = HearthfolkMod.MOD_ID)
public final class TheaterDriver {

    /** Evaluate every second (20 ticks) — responsive without per-tick cost. */
    static final int INTERVAL_TICKS = 20;
    /** §3.6 hibernation bubble: custom behavior only runs this near a player. */
    static final int WAKE_RADIUS = 128;

    private TheaterDriver() {}

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (server.getTickCount() % INTERVAL_TICKS != 0) {
            return;
        }
        for (ServerLevel level : server.getAllLevels()) {
            tickLevel(level);
        }
    }

    private static void tickLevel(ServerLevel level) {
        VillageRegistry registry = VillageRegistry.get(level);
        if (registry.count() == 0) {
            return;
        }
        long currentDay = level.getDayTime() / DayClock.TICKS_PER_DAY;
        boolean dirty = false;
        for (Village village : registry.all()) {
            if (!hasNearbyPlayer(level, village)) {
                continue; // hibernating: the ledger resolves this village abstractly
            }
            Season season = SeasonBridge.current(level); // one read per village (§3.7)

            // On first wake and weekly: refresh the environment survey from actual
            // world blocks, then reconcile the ledger to today with honest numbers
            // (§3.5/§3.6). Previously deferred until the real survey was built.
            if (village.isSurveyStale(currentDay)) {
                village.updateSurvey(FarmlandSurvey.run(level, village), currentDay);
                dirty = true;
            }
            EnvironmentSurvey survey = village.cachedSurvey();
            if (survey != null) {
                long dayBefore = village.economy().lastSimulatedDay();
                village.reconcileTo(currentDay, survey, season, LedgerConfig.DEFAULT, FarmerStock.TABLE);
                if (village.economy().lastSimulatedDay() > dayBefore) {
                    dirty = true;
                }
            }

            AABB leash = new AABB(village.center()).inflate(village.radius());
            for (Villager villager : level.getEntitiesOfClass(Villager.class, leash)) {
                if (villager.getData(HearthfolkAttachments.ROLE_STATE).role().isEmpty()) {
                    continue; // vanilla villager — no custom theater
                }
                FarmPlan.Action action = FarmPlan.next(FarmWork.snapshot(villager, level, season));
                if (FarmWork.run(villager, village, action) > 0) {
                    dirty = true;
                }
            }
        }
        if (dirty) {
            registry.setDirty();
        }
    }

    private static boolean hasNearbyPlayer(ServerLevel level, Village village) {
        BlockPos c = village.center();
        return level.hasNearbyAlivePlayer(c.getX() + 0.5, c.getY() + 0.5, c.getZ() + 0.5, WAKE_RADIUS);
    }
}
