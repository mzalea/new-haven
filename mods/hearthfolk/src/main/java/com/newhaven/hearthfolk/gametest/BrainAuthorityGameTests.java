package com.newhaven.hearthfolk.gametest;

import com.newhaven.hearthfolk.HearthfolkAttachments;
import com.newhaven.hearthfolk.HearthfolkMod;
import com.newhaven.hearthfolk.brain.BrainAuthority;
import com.newhaven.hearthfolk.brain.HearthfolkBrains;
import com.newhaven.hearthfolk.brain.RoleSchedule;
import com.newhaven.hearthfolk.resident.Resident;
import com.newhaven.hearthfolk.resident.ResidentCensus;
import com.newhaven.hearthfolk.role.RoleInstaller;
import com.newhaven.hearthfolk.village.Village;
import com.newhaven.hearthfolk.village.VillageRegistry;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.entity.schedule.Schedule;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.neoforged.neoforge.gametest.GameTestHolder;

/**
 * The brain-authority contract end to end (residents design Lane C): a roled
 * villager runs OUR day — the registered role schedule owns every tick vanilla
 * would hand to WORK/IDLE, panic runs home along the bed → bell → village
 * center chain, the schedule survives every brain rebuild (census heal,
 * respawn, vanilla refresh), and the ambient tier keeps its vanilla brain.
 *
 * <p>The live tests never touch the level's day time (it is shared across
 * arenas), so they assert slot-independent invariants and arrivals rather than
 * pinning one slot. They use the Fisher — his day package mutates no blocks,
 * so a strolling test villager can never contaminate a neighboring arena the
 * way a farmer's {@code HarvestFarmland} would. The panic threat is a frozen
 * husk (a zombie would burn under a daytime test clock) placed BETWEEN the
 * villager and home: vanilla's away-from flee runs the opposite direction, so
 * arriving home is our override's signature, not luck.
 *
 * <p>Each live test runs in its own {@code batch}: batches execute
 * sequentially, so a free-will villager strolling out of his arena can never
 * be counted by a concurrent test's village-radius survey (population and
 * installed-farmer counts reach 48 blocks, several arenas over), and this
 * class's {@code VillageRegistry.reset()} can never wipe a village another
 * live test is mid-walk toward.
 */
@GameTestHolder(HearthfolkMod.MOD_ID)
public class BrainAuthorityGameTests {

    /**
     * The shared arena template's andesite floor sits at rel y=1 (empirically:
     * rel y=0 is an air gap under it), so everything that stands, walks, or is
     * placed ON the floor lives at rel y=2. A villager spawned at rel y=1 clips
     * into the gap below the floor and suffocates mid-walk.
     */
    private static final int FLOOR = 2;

    private static final BlockPos SPAWN = new BlockPos(2, FLOOR, 4);
    private static final BlockPos THREAT = new BlockPos(4, FLOOR, 4);
    private static final BlockPos HOME = new BlockPos(7, FLOOR, 4);
    /** {@code PanicHomeward.ARRIVED_DIST_SQ}: inside it the override stands down. */
    private static final int ARRIVED_DIST_SQ = 9;

    private static Villager installedRoled(GameTestHelper helper, BlockPos rel,
                                           VillagerProfession profession, boolean freeWill) {
        Villager villager = freeWill
                ? helper.spawn(EntityType.VILLAGER, rel)
                : helper.spawnWithNoFreeWill(EntityType.VILLAGER, rel);
        villager.setVillagerData(villager.getVillagerData().setProfession(profession));
        // Mirror production's programmatic profession-change path (census/heal):
        // setVillagerData does not refresh the brain server-side, so a
        // free-willed villager would run stale profession-NONE packages that
        // strip the role before install's authority can hold. refreshBrain
        // rebuilds the brain for the new profession first.
        villager.refreshBrain(helper.getLevel());
        RoleInstaller.install(helper.getLevel(), villager);
        return villager;
    }

    private static BlockPos placeBed(GameTestHelper helper, Villager villager, BlockPos rel) {
        helper.setBlock(rel, Blocks.RED_BED.defaultBlockState()
                .setValue(BedBlock.PART, BedPart.HEAD));
        BlockPos bedAbs = helper.absolutePos(rel);
        villager.getBrain().setMemory(MemoryModuleType.HOME,
                GlobalPos.of(helper.getLevel().dimension(), bedAbs));
        helper.getLevel().getPoiManager().take(
                type -> true, (type, pos) -> pos.equals(bedAbs), bedAbs, 1);
        return bedAbs;
    }

    /**
     * A real claimed workstation POI. Vanilla's CORE package validates the
     * job-site memory ({@code ValidateNearbyPoi}) and, finding it absent,
     * {@code ResetProfession} strips the profession to NONE and rebuilds the
     * brain — which would wipe the role schedule and the panic override every
     * tick. Production residents always hold a census-claimed job site, so this
     * keeps the free-willed test villager the established professional he is.
     */
    private static void placeJobSite(GameTestHelper helper, Villager villager,
                                     VillagerProfession profession, BlockPos rel) {
        helper.setBlock(rel, (profession == VillagerProfession.FISHERMAN
                ? Blocks.BARREL : Blocks.COMPOSTER).defaultBlockState());
        BlockPos abs = helper.absolutePos(rel);
        villager.getBrain().setMemory(MemoryModuleType.JOB_SITE,
                GlobalPos.of(helper.getLevel().dimension(), abs));
        helper.getLevel().getPoiManager().take(
                type -> true, (type, pos) -> pos.equals(abs), abs, 1);
    }

    /** A real bell block: the MEET package's ValidateNearbyPoi must not erase it. */
    private static BlockPos placeBell(GameTestHelper helper, Villager villager, BlockPos rel) {
        helper.setBlock(rel, Blocks.BELL.defaultBlockState());
        BlockPos bellAbs = helper.absolutePos(rel);
        villager.getBrain().setMemory(MemoryModuleType.MEETING_POINT,
                GlobalPos.of(helper.getLevel().dimension(), bellAbs));
        return bellAbs;
    }

    /** The panic stimulus: a frozen husk the hostiles sensor will see. */
    private static void spawnThreat(GameTestHelper helper, BlockPos rel) {
        Mob husk = helper.spawnWithNoFreeWill(EntityType.HUSK, rel);
        husk.setPersistenceRequired();
    }

    private static Activity activityFor(RoleSchedule.Slot slot) {
        return switch (slot) {
            case DAY -> HearthfolkBrains.DAY.get();
            case MEET -> Activity.MEET;
            case REST -> Activity.REST;
        };
    }

    /** Succeed when the villager has panicked all the way into home's stand-down zone. */
    private static void succeedOnPanicArrival(GameTestHelper helper, Villager villager,
                                              BlockPos destination) {
        AtomicBoolean panicked = new AtomicBoolean();
        helper.succeedWhen(() -> {
            if (villager.getBrain().isActive(Activity.PANIC)) {
                panicked.set(true);
            }
            helper.assertTrue(panicked.get(), "villager has not panicked yet");
            helper.assertTrue(
                    villager.blockPosition().distSqr(destination) <= ARRIVED_DIST_SQ,
                    "panicking villager is at " + villager.blockPosition()
                            + ", not home at " + destination
                            + " [panicNow=" + villager.getBrain().isActive(Activity.PANIC)
                            + " active=" + villager.getBrain().getActiveNonCoreActivity()
                            + " walk=" + villager.getBrain()
                                    .getMemory(MemoryModuleType.WALK_TARGET)
                                    .map(w -> w.getTarget().currentBlockPosition().toString())
                                    .orElse("-")
                            + " home=" + villager.getBrain()
                                    .getMemory(MemoryModuleType.HOME).map(Object::toString).orElse("-")
                            + " meet=" + villager.getBrain()
                                    .getMemory(MemoryModuleType.MEETING_POINT)
                                    .map(Object::toString).orElse("-")
                            + " hostile=" + villager.getBrain()
                                    .hasMemoryValue(MemoryModuleType.NEAREST_HOSTILE) + "]");
        });
    }

    /**
     * The registered schedules ARE the pure day table, tick for tick: every
     * tick vanilla's schedule would hand to WORK or IDLE maps to our DAY
     * activity instead — the whole work band is ours by construction, which is
     * what "a beat is never preempted by vanilla wander/socialize" rests on.
     */
    @GameTest(template = "arena")
    public void registeredSchedulesMatchTheDayTableEveryTick(GameTestHelper helper) {
        for (String role : RoleSchedule.WORKING_ROLES) {
            Schedule schedule = HearthfolkBrains.scheduleFor(role);
            helper.assertTrue(schedule != null, role + ": no registered schedule");
            for (int t = 0; t < 24000; t++) {
                Activity expected = activityFor(RoleSchedule.slotAt(role, t));
                if (schedule.getActivityAt(t) != expected) {
                    helper.fail(role + " tick " + t + ": schedule says "
                            + schedule.getActivityAt(t) + ", table says " + expected);
                }
            }
        }
        helper.succeed();
    }

    /** Role install swaps the brain onto the role's schedule (Lane C headline). */
    @GameTest(template = "arena")
    public void roleInstallPutsTheVillagerOnOurSchedule(GameTestHelper helper) {
        VillageRegistry.get(helper.getLevel()).reset();
        Villager farmer = installedRoled(helper, SPAWN, VillagerProfession.FARMER, false);
        helper.assertTrue(BrainAuthority.hasAuthority(farmer),
                "installed farmer is not on the hearthfolk schedule");
        helper.assertTrue(farmer.getBrain().getSchedule()
                        == HearthfolkBrains.scheduleFor("farmer"),
                "brain schedule is not the farmer day schedule");
        helper.succeed();
    }

    /**
     * A beat runs uninterrupted through a full band: over 100 live ticks with
     * full AI, vanilla WORK and IDLE never activate — those two packages are
     * where vanilla's own wander/socialize/work behaviors live, so keeping them
     * off the villager is exactly "no vanilla preemption." Our schedule only
     * ever selects DAY / MEET / REST, so WORK and IDLE are unreachable by
     * construction; this proves it holds under a real ticking brain rather than
     * on paper. It doubles as the free-willed regression guard for the
     * {@code ResetProfession} strip: a roled villager with a real claimed job
     * site keeps his profession and his schedule for the whole window (the bug
     * that wiped authority on the first tick left the schedule vanilla).
     *
     * <p>The beat's own walk target is deliberately not asserted here: the day
     * package's gap-filler stroll is absent-gated and legitimately refills the
     * walk target the instant a beat's target is consumed, so sampling the
     * memory cannot distinguish a real preemption from that correct refill. The
     * role beats that hold their own targets are covered in each role's tests;
     * what Lane C owns — vanilla activities never stealing the villager — is the
     * WORK/IDLE + authority invariant below.
     */
    @GameTest(template = "arena", timeoutTicks = 200, batch = "brainBeat")
    public void beatIsNeverPreemptedWhileTicking(GameTestHelper helper) {
        VillageRegistry.get(helper.getLevel()).reset();
        Villager fisher = installedRoled(helper, SPAWN, VillagerProfession.FISHERMAN, true);
        placeJobSite(helper, fisher, VillagerProfession.FISHERMAN, new BlockPos(2, FLOOR, 1));
        placeBed(helper, fisher, new BlockPos(1, FLOOR, 1));
        placeBell(helper, fisher, new BlockPos(1, FLOOR, 7));

        AtomicInteger cleanTicks = new AtomicInteger();
        AtomicReference<String> violation = new AtomicReference<>();
        helper.succeedWhen(() -> {
            if (violation.get() == null) {
                if (fisher.getBrain().isActive(Activity.WORK)) {
                    violation.set("vanilla WORK activated on a roled villager");
                } else if (fisher.getBrain().isActive(Activity.IDLE)) {
                    violation.set("vanilla IDLE activated on a roled villager");
                } else if (!BrainAuthority.hasAuthority(fisher)) {
                    violation.set("roled villager lost the hearthfolk schedule mid-band");
                }
            }
            if (violation.get() != null) {
                helper.fail(violation.get());
            }
            if (cleanTicks.incrementAndGet() < 100) {
                helper.fail("still watching: tick " + cleanTicks.get());
            }
        });
    }

    /**
     * Panic sends the resident home: the husk stands between him and his bed,
     * so vanilla's away-from flee would run the opposite direction — ending in
     * the bed's stand-down zone is the override's doing.
     */
    @GameTest(template = "arena", timeoutTicks = 200, batch = "brainPanicBed")
    public void panicRunsForTheBed(GameTestHelper helper) {
        VillageRegistry.get(helper.getLevel()).reset();
        Villager farmer = installedRoled(helper, SPAWN, VillagerProfession.FARMER, true);
        placeJobSite(helper, farmer, VillagerProfession.FARMER, new BlockPos(2, FLOOR, 1));
        BlockPos bedAbs = placeBed(helper, farmer, HOME);
        spawnThreat(helper, THREAT);
        succeedOnPanicArrival(helper, farmer, bedAbs);
    }

    /** No bed: the §1b chain falls back to the meeting point. */
    @GameTest(template = "arena", timeoutTicks = 200, batch = "brainPanicBell")
    public void panicFallsBackToTheMeetingPoint(GameTestHelper helper) {
        VillageRegistry.get(helper.getLevel()).reset();
        Villager farmer = installedRoled(helper, SPAWN, VillagerProfession.FARMER, true);
        placeJobSite(helper, farmer, VillagerProfession.FARMER, new BlockPos(2, FLOOR, 1));
        BlockPos bellAbs = placeBell(helper, farmer, HOME);
        spawnThreat(helper, THREAT);
        succeedOnPanicArrival(helper, farmer, bellAbs);
    }

    /** No bed, no bell: the chain ends at the rostered village center. */
    @GameTest(template = "arena", timeoutTicks = 200, batch = "brainPanicCenter")
    public void panicFallsBackToTheVillageCenter(GameTestHelper helper) {
        VillageRegistry.get(helper.getLevel()).reset();
        ServerLevel level = helper.getLevel();
        // Enroll at one corner (the village record centers there), then start
        // him across the arena with the husk in between.
        Villager farmer = installedRoled(helper, new BlockPos(1, FLOOR, 1),
                VillagerProfession.FARMER, true);
        placeJobSite(helper, farmer, VillagerProfession.FARMER, new BlockPos(2, FLOOR, 1));
        Village village = VillageRegistry.get(level)
                .findContaining(farmer.blockPosition()).orElseThrow();
        BlockPos center = village.center();
        BlockPos away = helper.absolutePos(new BlockPos(6, FLOOR, 6));
        farmer.moveTo(away.getX() + 0.5, away.getY(), away.getZ() + 0.5, 0f, 0f);
        spawnThreat(helper, THREAT);
        succeedOnPanicArrival(helper, farmer, center);
    }

    /**
     * The census respawn hands the recast entity a freshly rebuilt brain
     * <em>after</em> the role install — the schedule must be re-applied on top
     * (regression: without the post-refresh ensure, the recast ran vanilla).
     */
    @GameTest(template = "arena")
    public void censusRespawnRestoresTheSchedule(GameTestHelper helper) {
        VillageRegistry.get(helper.getLevel()).reset();
        ServerLevel level = helper.getLevel();
        Villager farmer = installedRoled(helper, SPAWN, VillagerProfession.FARMER, false);
        placeBed(helper, farmer, new BlockPos(1, FLOOR, 1));
        Village village = VillageRegistry.get(level)
                .findContaining(farmer.blockPosition()).orElseThrow();

        farmer.hurt(level.damageSources().genericKill(), Float.MAX_VALUE);
        helper.assertTrue(ResidentCensus.run(level, village) > 0, "census took no action");

        Resident recast = village.roster().all().get(0);
        Villager fresh = level.getEntity(recast.entityUuid()) instanceof Villager v ? v : null;
        helper.assertTrue(fresh != null && fresh.isAlive(), "no recast entity");
        helper.assertTrue(BrainAuthority.hasAuthority(fresh),
                "respawned resident did not get the schedule back");
        helper.succeed();
    }

    /**
     * A vanilla brain rebuild (profession change, age-up) wipes the schedule
     * with no event to catch; the census-heal/driver-sweep path re-applies it.
     */
    @GameTest(template = "arena")
    public void vanillaBrainRefreshIsHealedByEnsure(GameTestHelper helper) {
        VillageRegistry.get(helper.getLevel()).reset();
        ServerLevel level = helper.getLevel();
        Villager farmer = installedRoled(helper, SPAWN, VillagerProfession.FARMER, false);
        helper.assertTrue(BrainAuthority.hasAuthority(farmer), "install did not apply");

        farmer.refreshBrain(level);
        helper.assertTrue(!BrainAuthority.hasAuthority(farmer),
                "refreshBrain must reset the brain to vanilla (test premise)");

        BrainAuthority.ensure(level, farmer);
        helper.assertTrue(BrainAuthority.hasAuthority(farmer),
                "ensure did not re-apply the schedule after a vanilla refresh");
        helper.succeed();
    }

    /** Scope boundary: the ambient tier keeps its vanilla brain untouched. */
    @GameTest(template = "arena")
    public void ambientVillagerBrainIsUntouched(GameTestHelper helper) {
        VillageRegistry.get(helper.getLevel()).reset();
        ServerLevel level = helper.getLevel();
        Villager jobless = helper.spawnWithNoFreeWill(EntityType.VILLAGER, SPAWN);
        RoleInstaller.install(level, jobless);
        helper.assertTrue(jobless.getBrain().getSchedule() == Schedule.VILLAGER_DEFAULT,
                "ambient villager lost the vanilla schedule");

        Villager released = helper.spawnWithNoFreeWill(EntityType.VILLAGER, new BlockPos(2, FLOOR, 6));
        released.setVillagerData(released.getVillagerData()
                .setProfession(VillagerProfession.FARMER));
        released.setData(HearthfolkAttachments.ROLE_STATE,
                released.getData(HearthfolkAttachments.ROLE_STATE).strippedReleased());
        RoleInstaller.install(level, released);
        helper.assertTrue(released.getBrain().getSchedule() == Schedule.VILLAGER_DEFAULT,
                "released villager was re-scheduled");
        helper.succeed();
    }
}
