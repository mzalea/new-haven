package com.newhaven.hearthfolk.gametest;

import com.newhaven.hearthfolk.HearthfolkAttachments;
import com.newhaven.hearthfolk.HearthfolkMod;
import com.newhaven.hearthfolk.VillagerRoleState;
import com.newhaven.hearthfolk.resident.Resident;
import com.newhaven.hearthfolk.resident.ResidentCensus;
import com.newhaven.hearthfolk.role.RoleInstaller;
import com.newhaven.hearthfolk.shop.VillageShop;
import com.newhaven.hearthfolk.village.Village;
import com.newhaven.hearthfolk.village.VillageRegistry;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.monster.ZombieVillager;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.npc.VillagerType;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.gametest.GameTestHolder;

/**
 * The persistent-cast contract end to end (residents design §1–§3): a roled
 * villager's death is an event the village recovers from by morning — the
 * census respawns him at his bed with profession, role, and claims preserved —
 * while the stolen-villager rule releases a hauled-away resident (offers
 * frozen) instead of duplicating him, and stale copies strip to ambient.
 *
 * <p>These tests call {@link ResidentCensus#run} directly (the driver's dawn
 * gate is time-of-day plumbing, not logic) and double as the design's two
 * verify-in-lane spikes: conversion tracking follows the entity across
 * zombify/cure regardless of UUID persistence, and the respawn path re-claims
 * the bed POI through {@link PoiManager#take}, asserted via occupancy.
 */
@GameTestHolder(HearthfolkMod.MOD_ID)
public class ResidentGameTests {

    private static final BlockPos BED = new BlockPos(2, 1, 2);

    private static Villager roledFarmer(GameTestHelper helper, int x, int y, int z) {
        Villager villager = helper.spawnWithNoFreeWill(EntityType.VILLAGER, new BlockPos(x, y, z));
        villager.setVillagerData(villager.getVillagerData()
                .setProfession(VillagerProfession.FARMER)
                // A non-default skin, so appearance carry-over is observable.
                .setType(VillagerType.DESERT));
        return villager;
    }

    /** Place a bed head (the home POI) and point the villager's brain at it. */
    private static BlockPos claimBed(GameTestHelper helper, Villager villager) {
        helper.setBlock(BED, Blocks.RED_BED.defaultBlockState().setValue(BedBlock.PART, BedPart.HEAD));
        BlockPos bedAbs = helper.absolutePos(BED);
        villager.getBrain().setMemory(MemoryModuleType.HOME,
                GlobalPos.of(helper.getLevel().dimension(), bedAbs));
        return bedAbs;
    }

    private static Resident soleResident(GameTestHelper helper, Village village) {
        helper.assertValueEqual(village.roster().count(), 1, "roster size");
        return village.roster().all().get(0);
    }

    /**
     * The headline story: kill a roled villager and the census brings him back
     * at his bed — fresh entity, same profession and role, bed re-claimed (POI
     * spike: the ticket is re-taken), generation bumped.
     */
    @GameTest(template = "arena")
    public void killedResidentRespawnsAtHisBedWithRoleAndClaims(GameTestHelper helper) {
        VillageRegistry.get(helper.getLevel()).reset();
        ServerLevel level = helper.getLevel();
        Villager farmer = roledFarmer(helper, 5, 1, 5);
        BlockPos bedAbs = claimBed(helper, farmer);
        RoleInstaller.install(level, farmer);
        Village village = VillageRegistry.get(level)
                .findContaining(farmer.blockPosition()).orElseThrow();

        Resident enrolled = soleResident(helper, village);
        helper.assertValueEqual(enrolled.generation(), 1, "generation at enrollment");
        helper.assertTrue(enrolled.bedPos().isPresent()
                        && enrolled.bedPos().get().equals(bedAbs),
                "enrollment did not capture the claimed bed");

        farmer.hurt(level.damageSources().genericKill(), Float.MAX_VALUE);
        helper.assertTrue(soleResident(helper, village).deceased(),
                "death event did not mark the resident deceased");

        helper.assertTrue(ResidentCensus.run(level, village) > 0, "census took no action");
        Resident recast = soleResident(helper, village);
        helper.assertValueEqual(recast.generation(), 2, "generation after respawn");
        helper.assertTrue(!recast.deceased(), "respawned resident still marked deceased");

        Villager fresh = level.getEntity(recast.entityUuid()) instanceof Villager v ? v : null;
        helper.assertTrue(fresh != null && fresh.isAlive(), "no fresh entity for the recast role");
        helper.assertValueEqual(fresh.blockPosition(), bedAbs.above(), "respawn position");
        helper.assertValueEqual(RoleInstaller.professionKey(fresh),
                enrolled.professionId(), "respawn profession");
        helper.assertValueEqual(fresh.getVillagerData().getType(), VillagerType.DESERT,
                "respawn must carry the enrolled appearance type");
        helper.assertTrue(fresh.getData(HearthfolkAttachments.ROLE_STATE)
                        .isInstalled(RoleInstaller.FARMER, RoleInstaller.FARMER_VERSION),
                "role not reinstalled on the respawned resident");
        helper.assertTrue(fresh.getBrain().getMemory(MemoryModuleType.HOME)
                        .map(GlobalPos::pos).filter(bedAbs::equals).isPresent(),
                "respawned resident did not re-claim the bed in his brain");
        // POI spike (design's verify-in-lane b): the respawn path re-took the
        // bed's POI ticket, so the home POI reads occupied.
        helper.assertTrue(level.getPoiManager()
                        .getInRange(type -> true, bedAbs, 1, PoiManager.Occupancy.IS_OCCUPIED)
                        .anyMatch(poi -> poi.getPos().equals(bedAbs)),
                "bed POI ticket was not re-taken on respawn");
        helper.succeed();
    }

    /**
     * Zombification is a wait, not a loss (design §3): the roster tracks the
     * conversion (the UUID spike's fallback — vanilla gives converted mobs a
     * fresh UUID, so the conversion event relinks), the census holds while the
     * zombie exists, and the cure hands the part back — never a double respawn.
     */
    @GameTest(template = "arena")
    public void zombifiedResidentWaitsAndCureReinstallsWithoutDoubleRespawn(GameTestHelper helper) {
        VillageRegistry.get(helper.getLevel()).reset();
        ServerLevel level = helper.getLevel();
        Villager farmer = roledFarmer(helper, 5, 1, 5);
        claimBed(helper, farmer);
        RoleInstaller.install(level, farmer);
        Village village = VillageRegistry.get(level)
                .findContaining(farmer.blockPosition()).orElseThrow();
        UUID originalUuid = farmer.getUUID();

        // Zombify exactly as Zombie#wasKilled does (bare Mob#convertTo fires no
        // event): the villager dies, converts, and the conversion event fires —
        // the roster's deceased mark is overwritten by the zombified track.
        farmer.hurt(level.damageSources().genericKill(), Float.MAX_VALUE);
        ZombieVillager zombie = farmer.convertTo(EntityType.ZOMBIE_VILLAGER, false);
        helper.assertTrue(zombie != null, "conversion produced no zombie villager");
        zombie.setVillagerData(farmer.getVillagerData());
        EventHooks.onLivingConvert(farmer, zombie);
        Resident zombified = soleResident(helper, village);
        helper.assertTrue(zombified.zombified(), "conversion event did not mark zombified");
        helper.assertValueEqual(zombified.entityUuid(), zombie.getUUID(),
                "roster does not track the zombie");

        // The zombie holds the part: the census must wait, not respawn over him.
        ResidentCensus.run(level, village);
        Resident waited = soleResident(helper, village);
        helper.assertValueEqual(waited.generation(), 1, "generation while zombified");
        helper.assertTrue(level.getEntitiesOfClass(Villager.class,
                        helper.getBounds(), Villager::isAlive).isEmpty(),
                "census respawned over a curable zombie");

        // Cure exactly as ZombieVillager#finishConversion does: convert back and
        // fire the conversion event (the real path is tick-gated behind a
        // conversion timer; this suite's tests are single-tick by contract).
        Villager cured = zombie.convertTo(EntityType.VILLAGER, false);
        helper.assertTrue(cured != null, "cure produced no villager");
        cured.setVillagerData(zombie.getVillagerData());
        EventHooks.onLivingConvert(zombie, cured);
        Resident back = soleResident(helper, village);
        helper.assertTrue(!back.zombified(), "cure did not clear the zombified mark");
        helper.assertValueEqual(back.entityUuid(), cured.getUUID(), "cure did not relink");
        helper.assertValueEqual(back.generation(), 1, "a cure is not a recasting");
        helper.assertTrue(!back.entityUuid().equals(originalUuid),
                "spike expectation: conversion round-trip changes the entity UUID");

        // The census heals the cured entity back to his sheet: profession
        // re-asserted (plain convertTo lost it), role reinstalled.
        ResidentCensus.run(level, village);
        helper.assertValueEqual(RoleInstaller.professionKey(cured),
                back.professionId(), "census did not re-assert the profession");
        helper.assertTrue(cured.getData(HearthfolkAttachments.ROLE_STATE)
                        .isInstalled(RoleInstaller.FARMER, RoleInstaller.FARMER_VERSION),
                "census did not reinstall the role after the cure");
        helper.assertValueEqual(village.roster().count(), 1,
                "cure round-trip duplicated the resident");
        helper.assertValueEqual(level.getEntitiesOfClass(Villager.class,
                helper.getBounds(), Villager::isAlive).size(), 1, "villager count after cure");
        helper.succeed();
    }

    /**
     * The stale-generation guard (design §3): a copy of a villager whose role
     * was already recast (boated away, then replaced) strips to ambient on
     * join — roles and claims live in the roster, never the entity, so nothing
     * duplicates.
     */
    @GameTest(template = "arena")
    public void staleGenerationDuplicateStripsToAmbient(GameTestHelper helper) {
        VillageRegistry.get(helper.getLevel()).reset();
        ServerLevel level = helper.getLevel();
        Villager original = roledFarmer(helper, 5, 1, 5);
        RoleInstaller.install(level, original);
        Village village = VillageRegistry.get(level)
                .findContaining(original.blockPosition()).orElseThrow();

        // The role gets recast while this copy is away.
        Resident enrolled = soleResident(helper, village);
        village.roster().put(enrolled.respawned(UUID.randomUUID()));

        // The stale copy chunk-loads: the join-time installer strips it.
        RoleInstaller.install(level, original);
        VillagerRoleState stripped = original.getData(HearthfolkAttachments.ROLE_STATE);
        helper.assertTrue(stripped.role().isEmpty(), "stale duplicate kept its role");
        helper.assertTrue(stripped.released(), "stale duplicate not latched released");
        helper.assertValueEqual(village.roster().count(), 1, "stale duplicate re-enrolled");
        helper.assertTrue(!soleResident(helper, village).entityUuid().equals(original.getUUID()),
                "roster points at the stale copy again");
        helper.succeed();
    }

    /**
     * The stolen-villager rule end to end (design §3): a resident parked far
     * beyond the release distance counts an absent streak, is released at the
     * threshold with his trade offers frozen as-is, and a replacement is
     * recast into the vacant role — the player keeps a working trader, the
     * village keeps its farmer.
     */
    @GameTest(template = "arena")
    public void farResidentIsReleasedWithOffersIntactAndReplaced(GameTestHelper helper) {
        VillageRegistry.get(helper.getLevel()).reset();
        ServerLevel level = helper.getLevel();
        Villager farmer = roledFarmer(helper, 5, 1, 5);
        BlockPos bedAbs = claimBed(helper, farmer);
        RoleInstaller.install(level, farmer);
        Village village = VillageRegistry.get(level)
                .findContaining(farmer.blockPosition()).orElseThrow();

        // Give him real offers from stocked stores — the thing that must freeze.
        village.depositToStores("minecraft:wheat", 12);
        VillageShop.refreshOffers(level, farmer);
        int offersBefore = farmer.getOffers().size();
        helper.assertTrue(offersBefore > 0, "test needs at least one live offer to freeze");

        // Hauled 600 blocks from the village center.
        BlockPos far = village.center().offset(600, 0, 0);
        farmer.teleportTo(far.getX() + 0.5, farmer.getY(), far.getZ() + 0.5);

        ResidentCensus.run(level, village);
        ResidentCensus.run(level, village);
        helper.assertValueEqual(soleResident(helper, village).absentStreak(), 2,
                "two far censuses must count two absents, not respawn");
        ResidentCensus.run(level, village); // third strike: release + recast

        Resident recast = soleResident(helper, village);
        helper.assertValueEqual(recast.generation(), 2, "release did not recast the role");
        helper.assertTrue(!recast.entityUuid().equals(farmer.getUUID()),
                "roster still points at the released villager");
        Villager replacement = level.getEntity(recast.entityUuid()) instanceof Villager v ? v : null;
        helper.assertTrue(replacement != null && replacement.isAlive(),
                "no replacement respawned into the vacant role");
        helper.assertValueEqual(replacement.blockPosition(), bedAbs.above(),
                "replacement not respawned at the bed");

        // The released villager: role stripped (directly if the census saw him
        // loaded, else by the stale-generation guard when he chunk-loads — the
        // install below is that join), offers untouched.
        RoleInstaller.install(level, farmer);
        VillagerRoleState released = farmer.getData(HearthfolkAttachments.ROLE_STATE);
        helper.assertTrue(released.role().isEmpty(), "released villager kept his role");
        helper.assertTrue(released.released(), "released villager not latched released");
        helper.assertValueEqual(farmer.getOffers().size(), offersBefore,
                "release must freeze offers as-is, not clear them");
        helper.assertValueEqual(village.roster().count(), 1,
                "release re-enrolled the released villager");
        helper.succeed();
    }

    /**
     * Village overlap/merge safety (stretch c): a resident whose position
     * resolves to a *different* village record than his home must not be
     * mistaken for a stale duplicate — identity is looked up across all
     * villages. And a known resident chunk-loading far from home must not
     * spawn a bogus village record around himself.
     */
    @GameTest(template = "arena")
    public void residentNearANeighborVillageIsNotStripped(GameTestHelper helper) {
        VillageRegistry.get(helper.getLevel()).reset();
        ServerLevel level = helper.getLevel();
        VillageRegistry registry = VillageRegistry.get(level);
        Villager farmer = roledFarmer(helper, 5, 1, 5);
        RoleInstaller.install(level, farmer);
        Village home = registry.findContaining(farmer.blockPosition()).orElseThrow();
        Resident enrolled = soleResident(helper, home);

        // A neighboring village record whose center is the villager's exact
        // position — the geometrically-nearest record is now NOT his home.
        long today = level.getDayTime() / 24000L;
        Village neighbor = registry.getOrCreateAround(
                farmer.blockPosition().offset(150, 0, 0),
                com.newhaven.hearthfolk.economy.LedgerConfig.DEFAULT, today);
        farmer.teleportTo(neighbor.center().getX() + 0.5, farmer.getY(),
                neighbor.center().getZ() + 0.5);

        RoleInstaller.install(level, farmer); // the chunk-load / join path
        VillagerRoleState state = farmer.getData(HearthfolkAttachments.ROLE_STATE);
        helper.assertTrue(!state.released(), "resident stripped beside a neighbor village");
        helper.assertTrue(state.residentId().filter(enrolled.residentId()::equals).isPresent(),
                "resident lost his roster identity beside a neighbor village");
        helper.assertValueEqual(home.roster().count(), 1, "home roster lost the resident");
        helper.assertValueEqual(neighbor.roster().count(), 0,
                "the neighbor village enrolled someone else's resident");
        helper.assertValueEqual(registry.count(), 2,
                "a known resident must not create a new village record");
        helper.succeed();
    }

    /** Ambient-tier villagers are crowd, not cast (design §1): death is permanent. */
    @GameTest(template = "arena")
    public void ambientVillagerDiesAndStaysDead(GameTestHelper helper) {
        VillageRegistry.get(helper.getLevel()).reset();
        ServerLevel level = helper.getLevel();
        // A roled farmer brings the village (and its roster) to life.
        Villager farmer = roledFarmer(helper, 5, 1, 5);
        RoleInstaller.install(level, farmer);
        Village village = VillageRegistry.get(level)
                .findContaining(farmer.blockPosition()).orElseThrow();

        Villager nitwit = helper.spawnWithNoFreeWill(EntityType.VILLAGER, new BlockPos(3, 1, 3));
        nitwit.setVillagerData(nitwit.getVillagerData().setProfession(VillagerProfession.NITWIT));
        RoleInstaller.install(level, nitwit);
        helper.assertValueEqual(village.roster().count(), 1, "ambient villager was enrolled");

        nitwit.hurt(level.damageSources().genericKill(), Float.MAX_VALUE);
        ResidentCensus.run(level, village);
        helper.assertValueEqual(village.roster().count(), 1, "roster changed on an ambient death");
        helper.assertValueEqual(level.getEntitiesOfClass(Villager.class,
                        helper.getBounds(), Villager::isAlive).size(), 1,
                "an ambient villager was respawned — only the cast comes back");
        helper.succeed();
    }
}
