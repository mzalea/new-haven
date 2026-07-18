package com.newhaven.hearthfolk.role.farmer;

import com.newhaven.hearthfolk.HearthfolkAttachments;
import com.newhaven.hearthfolk.HearthfolkMod;
import com.newhaven.hearthfolk.brain.BrainAuthority;
import com.newhaven.hearthfolk.economy.EnvironmentSurvey;
import com.newhaven.hearthfolk.economy.LedgerConfig;
import com.newhaven.hearthfolk.economy.Season;
import com.newhaven.hearthfolk.role.RoleInstaller;
import com.newhaven.hearthfolk.role.StockTables;
import com.newhaven.hearthfolk.role.butcher.ButcherTheater;
import com.newhaven.hearthfolk.role.butcher.ButcherWork;
import com.newhaven.hearthfolk.role.herbalist.HerbalistFlora;
import com.newhaven.hearthfolk.role.herbalist.HerbalistTheater;
import com.newhaven.hearthfolk.role.herbalist.HerbalistWork;
import com.newhaven.hearthfolk.resident.BedPairingPass;
import com.newhaven.hearthfolk.resident.ResidentCensus;
import com.newhaven.hearthfolk.role.lumberjack.LocateGrove;
import com.newhaven.hearthfolk.role.lumberjack.LumberWork;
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
 * this stays cheap. The visual walk/tend/fireside beats ride vanilla farmer AI
 * (the reused {@code HarvestFarmland} really harvests and replants); this driver
 * only moves conserved state, so it never fights vanilla navigation.
 *
 * <p>Fidelity switch (ruling 2026-07-10 §1): on wake, the unwatched gap is
 * fast-forwarded in closed form; while a village stays awake, day rollovers
 * settle without the production term because the deposit beat banks the crops
 * the farmer actually harvested. Awake production is exact, asleep production
 * is the expected value — both are fed by the same planted fields.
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
                // Hibernating: the ledger resolves this village abstractly on
                // its next wake. Drop the theater flag so that wake reconciles
                // the whole gap in closed form.
                village.setAwake(false);
                continue;
            }
            boolean waking = !village.isAwake();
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
                if (village.isAwake()) {
                    // Watched day rolled over: production was banked live by the
                    // deposit beat below — settle the rest of the day without the
                    // closed-form production term (ruling 2026-07-10 §1).
                    village.reconcileAwakeTo(currentDay, survey, LedgerConfig.DEFAULT,
                            StockTables.sells(RoleInstaller.FARMER.getPath()));
                } else {
                    // Waking from hibernation: fast-forward the unwatched gap in
                    // closed form (§3.6), then switch to theater fidelity.
                    long gapDays = currentDay - dayBefore;
                    village.reconcileTo(currentDay, survey, season, LedgerConfig.DEFAULT,
                            StockTables.sells(RoleInstaller.FARMER.getPath()));
                    village.setAwake(true);
                    // The Butcher's asleep days resolve the same stores-consuming
                    // conversion the awake hearth performs, closed-form (§5.1.2).
                    // Gated on a claimed smoker, matching the awake theater's gate.
                    if (gapDays > 0) {
                        int butchers = countWorkingButchers(level, village);
                        if (butchers > 0 && ButcherWork.resolveAsleepDays(
                                village, season, gapDays, butchers) > 0) {
                            dirty = true;
                        }
                        // The Herbalist's asleep days brew the same flora-gated
                        // yield the awake stand credits, closed-form (§5.3).
                        int herbalists = countWorkingHerbalists(level, village);
                        if (herbalists > 0) {
                            int flora = HerbalistFlora.surveyCapacity(level, village);
                            if (HerbalistWork.resolveAsleepDays(
                                    village, season, gapDays, herbalists, flora) > 0) {
                                dirty = true;
                            }
                        }
                        // The Lumberjack's asleep days resolve the same fell
                        // production closed-form (lane brief §3), gated on the
                        // surveyed real tree count — survey what exists, not what
                        // might (§4.3, mirror of the planted-crop predicate).
                        int lumberjacks = countWorkingLumberjacks(level, village);
                        if (lumberjacks > 0) {
                            int trees = LocateGrove.find(level, village).matureTrees();
                            if (LumberWork.resolveAsleepDays(
                                    village, trees, season, gapDays, lumberjacks) > 0) {
                                dirty = true;
                            }
                        }
                    }
                }
                if (village.economy().lastSimulatedDay() > dayBefore) {
                    dirty = true;
                }
            }

            // Resident census (residents design §3): the DAWN tick for awake
            // villages plus this wake-reconcile makes the roster true again —
            // events were the fast path, this is the truth. Once per ledger day.
            if ((waking || DayClock.bandAt(level.getDayTime()) == DayClock.Band.DAWN)
                    && village.lastCensusDay() < currentDay) {
                ResidentCensus.run(level, village);
                // Home pairing (design §5), census-adjacent: after the census
                // heals claims, prefer the free bed nearest each job site.
                BedPairingPass.run(level, village);
                village.setLastCensusDay(currentDay);
                dirty = true;
            }

            AABB leash = new AABB(village.center()).inflate(village.radius());
            for (Villager villager : level.getEntitiesOfClass(Villager.class, leash)) {
                // Brain authority heal (Lane C): a vanilla setVillagerData /
                // age-up refreshBrain wipes the role schedule with no event to
                // catch it; this sweep re-applies within a second while awake.
                // A schedule reference compare when already applied — cheap.
                BrainAuthority.ensure(level, villager);
                if (!villager.getData(HearthfolkAttachments.ROLE_STATE)
                        .isInstalled(RoleInstaller.FARMER, RoleInstaller.FARMER_VERSION)) {
                    continue; // only the Farmer runs the farm beat; other roles drive themselves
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

    /** Butchers in the leash with a claimed smoker — the asleep cook capacity. */
    private static int countWorkingButchers(ServerLevel level, Village village) {
        int count = 0;
        AABB leash = new AABB(village.center()).inflate(village.radius());
        for (Villager villager : level.getEntitiesOfClass(Villager.class, leash)) {
            if (villager.getData(HearthfolkAttachments.ROLE_STATE)
                    .isInstalled(RoleInstaller.BUTCHER, RoleInstaller.BUTCHER_VERSION)
                    && ButcherTheater.jobSite(level, villager).isPresent()) {
                count++;
            }
        }
        return count;
    }

    /** Herbalists in the leash with a claimed brewing stand — the asleep brew capacity. */
    private static int countWorkingHerbalists(ServerLevel level, Village village) {
        int count = 0;
        AABB leash = new AABB(village.center()).inflate(village.radius());
        for (Villager villager : level.getEntitiesOfClass(Villager.class, leash)) {
            if (villager.getData(HearthfolkAttachments.ROLE_STATE)
                    .isInstalled(RoleInstaller.HERBALIST, RoleInstaller.HERBALIST_VERSION)
                    && HerbalistTheater.jobSite(level, villager).isPresent()) {
                count++;
            }
        }
        return count;
    }

    /** Installed Lumberjacks in the leash — the asleep fell crew (spec §4.3). */
    private static int countWorkingLumberjacks(ServerLevel level, Village village) {
        int count = 0;
        AABB leash = new AABB(village.center()).inflate(village.radius());
        for (Villager villager : level.getEntitiesOfClass(Villager.class, leash)) {
            if (villager.getData(HearthfolkAttachments.ROLE_STATE)
                    .isInstalled(RoleInstaller.LUMBERJACK, RoleInstaller.LUMBERJACK_VERSION)) {
                count++;
            }
        }
        return count;
    }

    private static boolean hasNearbyPlayer(ServerLevel level, Village village) {
        BlockPos c = village.center();
        return level.hasNearbyAlivePlayer(c.getX() + 0.5, c.getY() + 0.5, c.getZ() + 0.5, WAKE_RADIUS);
    }
}
