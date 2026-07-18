package com.newhaven.hearthfolk.role.lumberjack;

import com.newhaven.hearthfolk.HearthfolkAttachments;
import com.newhaven.hearthfolk.HearthfolkMod;
import com.newhaven.hearthfolk.economy.Season;
import com.newhaven.hearthfolk.role.RoleInstaller;
import com.newhaven.hearthfolk.role.ambient.AmbientBeatRow;
import com.newhaven.hearthfolk.role.ambient.JobSiteBeat;
import com.newhaven.hearthfolk.role.farmer.SeasonBridge;
import com.newhaven.hearthfolk.village.DayClock;
import com.newhaven.hearthfolk.village.Village;
import com.newhaven.hearthfolk.village.VillageRegistry;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Drives the Lumberjack's WORK behaviors (spec §4.3) on a throttled server tick,
 * mixin-free and without touching {@code makeBrain} — the same pattern as the
 * {@link com.newhaven.hearthfolk.role.fisher.FisherDriver}. Per Lumberjack it
 * runs one daily leash survey ({@link LocateGrove}), snapshots the world into a
 * {@link LumberjackSnapshot}, asks the pure {@link LumberjackPlan} what to do,
 * and executes: {@code PLANT_ROUND} advances a {@link PlantSaplingRounds},
 * {@code GROVE_TRIP} advances a {@link GroveTrip}, {@code DEPOSIT} banks carried
 * wood, {@code JOBSITE_BEAT} runs the environment-contract floor at the fletching
 * table, and every other action releases both stances so the held axe/log/seed
 * returns to an empty hand.
 *
 * <p>Honest awake production only (lane brief §3): deposits made here bank exactly
 * the logs the real fell trip put in inventory. The asleep, closed-form half of
 * the split rides the shared wake reconcile in {@code TheaterDriver} via {@link
 * LumberWork#resolveAsleepDays}, gated on the same surveyed tree count.
 */
@EventBusSubscriber(modid = HearthfolkMod.MOD_ID)
public final class LumberjackDriver {

    /** Evaluate every second (20 ticks) — responsive without per-tick cost. */
    static final int INTERVAL_TICKS = 20;
    /** §3.6 hibernation bubble: custom behavior only runs this near a player. */
    static final int WAKE_RADIUS = 128;

    /** Saplings a Lumberjack plants per day, normal seasons (spec §4.3.2 cap 2–3). */
    static final int PLANT_CAP = 3;
    /** Spring doubles the sapling cap (§4.3.3 planting-heavy). */
    static final int PLANT_CAP_SPRING = 6;

    /** The environment-contract floor beat: fletching-table craft, axe in hand (behaviors note §2). */
    private static final AmbientBeatRow FALLBACK_BEAT = new AmbientBeatRow(
            "minecraft:fletcher", "minecraft:crit", "minecraft:item.axe.strip",
            140, Optional.of("minecraft:iron_axe"), Optional.empty());

    private static final Map<UUID, LumberjackState> ACTIVE = new HashMap<>();

    private LumberjackDriver() {}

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
        DayClock.Band band = DayClock.bandAt(level.getDayTime());
        long toTick = level.getGameTime();
        long fromTick = toTick - INTERVAL_TICKS;
        boolean dirty = false;
        for (Village village : registry.all()) {
            if (!hasNearbyPlayer(level, village)) {
                continue; // hibernating: no audience, no theater (§3.6)
            }
            Season season = SeasonBridge.current(level);
            AABB leash = new AABB(village.center()).inflate(village.radius());
            for (Villager villager : level.getEntitiesOfClass(Villager.class, leash)) {
                if (!villager.getData(HearthfolkAttachments.ROLE_STATE)
                        .isInstalled(RoleInstaller.LUMBERJACK, RoleInstaller.LUMBERJACK_VERSION)) {
                    continue;
                }
                dirty |= tickLumberjack(level, village, villager, season, currentDay, band, fromTick, toTick);
            }
        }
        if (dirty) {
            registry.setDirty();
        }
    }

    private static boolean tickLumberjack(ServerLevel level, Village village, Villager villager,
                                          Season season, long currentDay, DayClock.Band band,
                                          long fromTick, long toTick) {
        LumberjackState state = ACTIVE.computeIfAbsent(villager.getUUID(), u -> new LumberjackState());
        state.rollDay(currentDay);
        state.refreshSurvey(level, village, currentDay);

        int plantCap = plantCap(season);
        boolean canPlant = state.survey.canPlant() && state.plantedToday < plantCap;
        boolean canFell = state.survey.fellTarget().isPresent() && !state.felledToday;
        LumberjackSnapshot snapshot = new LumberjackSnapshot(
                season, band, LumberWork.carriedWood(villager), LumberWork.DEPOSIT_THRESHOLD, canPlant, canFell);

        switch (LumberjackPlan.next(snapshot)) {
            case PLANT_ROUND -> {
                state.releaseTrip(villager);
                return runPlantRound(level, village, villager, state, plantCap);
            }
            case GROVE_TRIP -> {
                state.releaseRound(villager);
                return runGroveTrip(level, village, villager, state);
            }
            case DEPOSIT -> {
                state.releaseAll(villager);
                return LumberWork.deposit(villager, village) > 0;
            }
            case JOBSITE_BEAT -> {
                state.releaseAll(villager);
                JobSiteBeat.tick(villager, level, FALLBACK_BEAT, fromTick, toTick, band, season);
            }
            // GO_MEET, REST: hand the villager back to vanilla scheduling.
            default -> state.releaseAll(villager);
        }
        return false;
    }

    private static boolean runPlantRound(ServerLevel level, Village village, Villager villager,
                                         LumberjackState state, int plantCap) {
        if (state.round.isComplete()) {
            int remaining = plantCap - state.plantedToday;
            if (remaining <= 0) {
                return false;
            }
            state.round.begin(LocateGrove.plantSpots(level, village, remaining), DynamicTrees.primarySpecies());
        }
        boolean placed = state.round.tick(level, villager);
        if (placed) {
            state.plantedToday++;
        }
        return placed;
    }

    private static boolean runGroveTrip(ServerLevel level, Village village, Villager villager,
                                        LumberjackState state) {
        if (state.trip.isIdle()) {
            Optional<BlockPos> target = state.survey.fellTarget();
            if (target.isEmpty()) {
                return false;
            }
            state.trip.begin(target.get(), village.center());
        }
        boolean felled = state.trip.tick(level, villager);
        if (state.trip.felled() || state.trip.isComplete()) {
            // One tree per day: the trip is spent the moment a tree comes down,
            // and an aborted trip (vanished target) still costs the day —
            // honestly zero. Guards against a second fell if a deposit interrupts
            // the return leg (§4.3.2 one-tree restraint).
            state.felledToday = true;
        }
        return felled;
    }

    /**
     * Clean interruption on chunk-unload and death (spec §4.3.2): drop the state
     * and release both stances so a saved/removed Lumberjack never keeps an
     * orphaned axe, log, or seed in hand.
     */
    @SubscribeEvent
    public static void onEntityLeave(EntityLeaveLevelEvent event) {
        if (event.getEntity() instanceof Villager villager) {
            LumberjackState state = ACTIVE.remove(villager.getUUID());
            if (state != null) {
                state.releaseAll(villager);
            }
        }
    }

    private static int plantCap(Season season) {
        return switch (season) {
            case WINTER -> 0;              // DT dormancy — no planting (§4.3.3)
            case SPRING -> PLANT_CAP_SPRING;
            default -> PLANT_CAP;
        };
    }

    private static boolean hasNearbyPlayer(ServerLevel level, Village village) {
        BlockPos c = village.center();
        return level.hasNearbyAlivePlayer(c.getX() + 0.5, c.getY() + 0.5, c.getZ() + 0.5, WAKE_RADIUS);
    }

    /** Per-Lumberjack live state: the daily survey, day counters, and the two stances. */
    private static final class LumberjackState {
        private LocateGrove.GroveSurvey survey = new LocateGrove.GroveSurvey(Optional.empty(), false, 0);
        private long surveyDay = Long.MIN_VALUE;
        private long counterDay = Long.MIN_VALUE;
        private int plantedToday;
        private boolean felledToday;
        private final GroveTrip trip = new GroveTrip();
        private final PlantSaplingRounds round = new PlantSaplingRounds();

        void rollDay(long currentDay) {
            if (currentDay != counterDay) {
                counterDay = currentDay;
                plantedToday = 0;
                felledToday = false;
                trip.reset(); // yesterday's trip is over — start today idle
            }
        }

        void refreshSurvey(ServerLevel level, Village village, long currentDay) {
            if (currentDay != surveyDay) {
                survey = LocateGrove.find(level, village);
                surveyDay = currentDay;
            }
        }

        void releaseTrip(Villager villager) {
            trip.release(villager);
        }

        void releaseRound(Villager villager) {
            round.release(villager);
        }

        void releaseAll(Villager villager) {
            trip.release(villager);
            round.release(villager);
        }
    }
}
