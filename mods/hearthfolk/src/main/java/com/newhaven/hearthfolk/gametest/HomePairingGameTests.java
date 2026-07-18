package com.newhaven.hearthfolk.gametest;

import com.newhaven.hearthfolk.HearthfolkMod;
import com.newhaven.hearthfolk.resident.BedPairingPass;
import com.newhaven.hearthfolk.resident.Resident;
import com.newhaven.hearthfolk.resident.ResidentCensus;
import com.newhaven.hearthfolk.role.RoleInstaller;
import com.newhaven.hearthfolk.village.Village;
import com.newhaven.hearthfolk.village.VillageRegistry;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BedPart;

import net.neoforged.neoforge.gametest.GameTestHolder;

/**
 * The home-pairing contract end to end (residents design §5): the mason
 * sleeps by his workshop. The nightly pass moves a resident's bed claim to
 * the free bed nearest his job site — roster, brain memory, and POI tickets
 * all move together — while ambient claims are never evicted, no free beds
 * degrades cleanly, and the pairing survives the census respawn.
 *
 * <p>These tests call {@link BedPairingPass#run} directly (the driver's
 * census-adjacent gate is time-of-day plumbing, not logic), matching the
 * {@link ResidentGameTests} pattern.
 */
@GameTestHolder(HearthfolkMod.MOD_ID)
public class HomePairingGameTests {

    private static final BlockPos JOB = new BlockPos(1, 1, 1);
    private static final BlockPos NEAR_BED = new BlockPos(1, 1, 3);
    private static final BlockPos FAR_BED = new BlockPos(7, 1, 7);

    /** A roled farmer with a job-site claim, so enrollment captures it. */
    private static Villager farmerWithJob(GameTestHelper helper) {
        Villager villager = helper.spawnWithNoFreeWill(EntityType.VILLAGER, new BlockPos(4, 1, 4));
        villager.setVillagerData(villager.getVillagerData()
                .setProfession(VillagerProfession.FARMER));
        villager.getBrain().setMemory(MemoryModuleType.JOB_SITE,
                GlobalPos.of(helper.getLevel().dimension(), helper.absolutePos(JOB)));
        return villager;
    }

    /** Place a bed head (the home POI); returns its absolute position. */
    private static BlockPos placeBed(GameTestHelper helper, BlockPos rel) {
        helper.setBlock(rel, Blocks.RED_BED.defaultBlockState()
                .setValue(BedBlock.PART, BedPart.HEAD));
        return helper.absolutePos(rel);
    }

    /** Claim a bed the vanilla way: brain memory plus the POI ticket. */
    private static void claimBed(GameTestHelper helper, Villager villager, BlockPos bedAbs) {
        villager.getBrain().setMemory(MemoryModuleType.HOME,
                GlobalPos.of(helper.getLevel().dimension(), bedAbs));
        helper.getLevel().getPoiManager().take(
                type -> true, (type, pos) -> pos.equals(bedAbs), bedAbs, 1);
    }

    /**
     * Cross-arena bleed guard: the pass scans free home POIs across the whole
     * village leash (radius 48), which reaches into neighboring test arenas.
     * Ticket every free bed that is not one of this test's, so the free pool
     * is exactly what the scenario placed. Tests run synchronously within one
     * tick, so the quarantine holds for the whole test body.
     */
    private static void quarantineForeignBeds(ServerLevel level, Village village,
                                              Set<BlockPos> allowed) {
        List<BlockPos> foreign = level.getPoiManager()
                .getInRange(type -> type.is(PoiTypes.HOME), village.center(),
                        village.radius(), PoiManager.Occupancy.HAS_SPACE)
                .map(poi -> poi.getPos().immutable())
                .filter(pos -> !allowed.contains(pos))
                .toList();
        for (BlockPos pos : foreign) {
            level.getPoiManager().take(type -> true, (type, p) -> p.equals(pos), pos, 1);
        }
    }

    private static boolean poiOccupied(ServerLevel level, BlockPos bedAbs) {
        return level.getPoiManager()
                .getInRange(type -> true, bedAbs, 1, PoiManager.Occupancy.IS_OCCUPIED)
                .anyMatch(poi -> poi.getPos().equals(bedAbs));
    }

    private static Resident soleResident(GameTestHelper helper, Village village) {
        helper.assertValueEqual(village.roster().count(), 1, "roster size");
        return village.roster().all().get(0);
    }

    /**
     * The headline story: a resident claimed a bed across the village from his
     * job; the pass moves him to the free bed beside it — roster, brain, and
     * both POI tickets agree afterwards.
     */
    @GameTest(template = "arena")
    public void residentRePairsToTheBedNearestHisJob(GameTestHelper helper) {
        VillageRegistry.get(helper.getLevel()).reset();
        ServerLevel level = helper.getLevel();
        Villager farmer = farmerWithJob(helper);
        BlockPos farAbs = placeBed(helper, FAR_BED);
        BlockPos nearAbs = placeBed(helper, NEAR_BED);
        claimBed(helper, farmer, farAbs);
        RoleInstaller.install(level, farmer);
        Village village = VillageRegistry.get(level)
                .findContaining(farmer.blockPosition()).orElseThrow();
        helper.assertTrue(soleResident(helper, village).bedPos()
                        .filter(farAbs::equals).isPresent(),
                "enrollment did not capture the far bed");
        quarantineForeignBeds(level, village, Set.of(nearAbs));

        helper.assertValueEqual(BedPairingPass.run(level, village), 1, "re-paired residents");

        helper.assertTrue(soleResident(helper, village).bedPos()
                        .filter(nearAbs::equals).isPresent(),
                "roster bed did not move to the bed nearest the job");
        helper.assertTrue(farmer.getBrain().getMemory(MemoryModuleType.HOME)
                        .map(GlobalPos::pos).filter(nearAbs::equals).isPresent(),
                "brain home memory did not move with the claim");
        helper.assertTrue(poiOccupied(level, nearAbs), "new bed's POI ticket not taken");
        helper.assertTrue(!poiOccupied(level, farAbs), "old bed's POI ticket not released");

        helper.assertValueEqual(BedPairingPass.run(level, village), 0,
                "the pass must be a fixed point — re-running plans nothing");
        helper.succeed();
    }

    /**
     * Never evict (design §5): the only bed nearer the job belongs to an
     * ambient villager, so the pass is a clean skip — the resident keeps his
     * far bed and the ambient keeps his claim.
     */
    @GameTest(template = "arena")
    public void ambientClaimedBedIsNeverEvicted(GameTestHelper helper) {
        VillageRegistry.get(helper.getLevel()).reset();
        ServerLevel level = helper.getLevel();
        Villager farmer = farmerWithJob(helper);
        BlockPos farAbs = placeBed(helper, FAR_BED);
        BlockPos nearAbs = placeBed(helper, NEAR_BED);
        claimBed(helper, farmer, farAbs);
        RoleInstaller.install(level, farmer);
        Village village = VillageRegistry.get(level)
                .findContaining(farmer.blockPosition()).orElseThrow();

        Villager ambient = helper.spawnWithNoFreeWill(EntityType.VILLAGER, new BlockPos(2, 1, 6));
        claimBed(helper, ambient, nearAbs);
        quarantineForeignBeds(level, village, Set.of());

        helper.assertValueEqual(BedPairingPass.run(level, village), 0,
                "no free beds must be a clean skip");
        helper.assertTrue(soleResident(helper, village).bedPos()
                        .filter(farAbs::equals).isPresent(),
                "resident's bed changed despite no free beds");
        helper.assertTrue(poiOccupied(level, nearAbs), "ambient villager lost his bed ticket");
        helper.assertTrue(ambient.getBrain().getMemory(MemoryModuleType.HOME)
                        .map(GlobalPos::pos).filter(nearAbs::equals).isPresent(),
                "ambient villager's home memory was touched");
        helper.succeed();
    }

    /** A bedless resident claims the nearest free bed — better than nothing, always. */
    @GameTest(template = "arena")
    public void bedlessResidentClaimsTheNearestFreeBed(GameTestHelper helper) {
        VillageRegistry.get(helper.getLevel()).reset();
        ServerLevel level = helper.getLevel();
        Villager farmer = farmerWithJob(helper);
        BlockPos farAbs = placeBed(helper, FAR_BED);
        BlockPos nearAbs = placeBed(helper, NEAR_BED);
        RoleInstaller.install(level, farmer);
        Village village = VillageRegistry.get(level)
                .findContaining(farmer.blockPosition()).orElseThrow();
        helper.assertTrue(soleResident(helper, village).bedPos().isEmpty(),
                "test needs a bedless enrollment");
        quarantineForeignBeds(level, village, Set.of(nearAbs, farAbs));

        helper.assertValueEqual(BedPairingPass.run(level, village), 1, "re-paired residents");
        helper.assertTrue(soleResident(helper, village).bedPos()
                        .filter(nearAbs::equals).isPresent(),
                "bedless resident did not claim the nearest free bed");
        helper.assertTrue(poiOccupied(level, nearAbs), "claimed bed's POI ticket not taken");
        helper.assertTrue(!poiOccupied(level, farAbs), "the farther free bed was ticketed too");
        helper.succeed();
    }

    /**
     * The bed is killed out from under him: with the home POI gone the
     * resident counts as bedless, so the pass re-pairs him onto whatever free
     * bed remains instead of comparing distances against a phantom.
     */
    @GameTest(template = "arena")
    public void destroyedBedRePairsToTheRemainingFreeBed(GameTestHelper helper) {
        VillageRegistry.get(helper.getLevel()).reset();
        ServerLevel level = helper.getLevel();
        Villager farmer = farmerWithJob(helper);
        BlockPos farAbs = placeBed(helper, FAR_BED);
        BlockPos nearAbs = placeBed(helper, NEAR_BED);
        claimBed(helper, farmer, nearAbs);
        RoleInstaller.install(level, farmer);
        Village village = VillageRegistry.get(level)
                .findContaining(farmer.blockPosition()).orElseThrow();
        quarantineForeignBeds(level, village, Set.of(farAbs));

        helper.setBlock(NEAR_BED, Blocks.AIR.defaultBlockState());

        helper.assertValueEqual(BedPairingPass.run(level, village), 1, "re-paired residents");
        helper.assertTrue(soleResident(helper, village).bedPos()
                        .filter(farAbs::equals).isPresent(),
                "resident with a destroyed bed did not re-pair to the remaining bed");
        helper.assertTrue(farmer.getBrain().getMemory(MemoryModuleType.HOME)
                        .map(GlobalPos::pos).filter(farAbs::equals).isPresent(),
                "brain home memory did not move off the destroyed bed");
        helper.assertTrue(poiOccupied(level, farAbs), "new bed's POI ticket not taken");
        helper.succeed();
    }

    /**
     * The pairing survives the census/respawn (design §3 + §5): a re-paired
     * resident who dies comes back at the bed the pass chose, not the one he
     * was enrolled with.
     */
    @GameTest(template = "arena")
    public void pairingSurvivesCensusRespawn(GameTestHelper helper) {
        VillageRegistry.get(helper.getLevel()).reset();
        ServerLevel level = helper.getLevel();
        Villager farmer = farmerWithJob(helper);
        placeBed(helper, FAR_BED);
        BlockPos farAbs = helper.absolutePos(FAR_BED);
        BlockPos nearAbs = placeBed(helper, NEAR_BED);
        claimBed(helper, farmer, farAbs);
        RoleInstaller.install(level, farmer);
        Village village = VillageRegistry.get(level)
                .findContaining(farmer.blockPosition()).orElseThrow();
        quarantineForeignBeds(level, village, Set.of(nearAbs));
        helper.assertValueEqual(BedPairingPass.run(level, village), 1, "re-paired residents");

        farmer.hurt(level.damageSources().genericKill(), Float.MAX_VALUE);
        helper.assertTrue(ResidentCensus.run(level, village) > 0, "census took no action");

        Resident recast = soleResident(helper, village);
        helper.assertValueEqual(recast.generation(), 2, "generation after respawn");
        helper.assertTrue(recast.bedPos().filter(nearAbs::equals).isPresent(),
                "respawn lost the paired bed");
        Villager fresh = level.getEntity(recast.entityUuid()) instanceof Villager v ? v : null;
        helper.assertTrue(fresh != null && fresh.isAlive(), "no fresh entity for the recast role");
        helper.assertValueEqual(fresh.blockPosition(), nearAbs.above(),
                "respawn happened at the wrong bed");
        helper.assertTrue(fresh.getBrain().getMemory(MemoryModuleType.HOME)
                        .map(GlobalPos::pos).filter(nearAbs::equals).isPresent(),
                "respawned resident did not re-claim the paired bed");
        helper.succeed();
    }
}
