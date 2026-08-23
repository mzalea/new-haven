package com.newhaven.core.gametest;

import com.newhaven.core.CatchupEvents;
import com.newhaven.core.NaturalDeathEvents;
import com.newhaven.core.NewHavenCoreAttachments;
import com.newhaven.core.NewHavenCoreConfig;
import com.newhaven.core.NewHavenCoreMod;
import com.newhaven.core.RepopCalibrationCommands;
import com.newhaven.core.WildlifeRepopulation;
import net.minecraft.network.chat.Component;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSources;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.animal.Cod;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.GameType;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.MobSpawnEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;

/**
 * Integration gate for the catch-up mechanics — the two behaviors the pure {@code CatchupTest} can't
 * reach: crops replay their real {@code randomTick} forward, and baby / cooldown ages move via the
 * live helper on real entities.
 */
@GameTestHolder(NewHavenCoreMod.MOD_ID)
public class NewHavenCoreGameTests {

    /** A wheat crop replayed forward over a gap grows — proving randomTick replay works end to end. */
    @GameTest(template = "arena")
    public void cropReplayGrowsWheat(GameTestHelper helper) {
        BlockPos farmland = new BlockPos(2, 1, 2);
        BlockPos crop = new BlockPos(2, 2, 2);
        helper.setBlock(farmland, Blocks.FARMLAND);
        helper.setBlock(crop, Blocks.WHEAT);                // age 0
        helper.setBlock(new BlockPos(2, 5, 2), Blocks.GLOWSTONE); // guarantee light >= 9

        ServerLevel level = helper.getLevel();
        CatchupEvents.replayGrowth(level, helper.absolutePos(crop), 512);

        BlockState grown = helper.getBlockState(crop);
        int age = grown.getValue(CropBlock.AGE);
        helper.assertTrue(age >= 1, "wheat should have grown from replayed random ticks, age " + age);
        helper.succeed();
    }

    /**
     * Partial bonemeal: one bonemeal on age-0 wheat advances it by no more than the configured cap
     * (default 1). Vanilla's increase is always a random 2-5, so a delta at or below the cap proves the
     * {@link com.newhaven.core.mixin.CropBonemealMixin} clamp engaged — bonemeal is a nudge, not a skip.
     */
    @GameTest(template = "arena")
    public void bonemealAdvancesCropByCappedStages(GameTestHelper helper) {
        BlockPos farmland = new BlockPos(2, 1, 2);
        BlockPos crop = new BlockPos(2, 2, 2);
        helper.setBlock(farmland, Blocks.FARMLAND);
        helper.setBlock(crop, Blocks.WHEAT);                // age 0

        ServerLevel level = helper.getLevel();
        BlockPos abs = helper.absolutePos(crop);
        BlockState state = level.getBlockState(abs);
        CropBlock wheat = (CropBlock) state.getBlock();
        int before = state.getValue(CropBlock.AGE);
        wheat.performBonemeal(level, level.getRandom(), abs, state);

        int cap = NewHavenCoreConfig.BONEMEAL_CROP_STAGES_PER_USE.get();
        int delta = helper.getBlockState(crop).getValue(CropBlock.AGE) - before;
        helper.assertTrue(delta <= cap,
                "bonemeal must not advance a crop past the cap of " + cap + " stages, got " + delta);
        helper.assertTrue(delta >= 1 || cap == 0,
                "bonemeal should still advance at least one stage when the cap is >= 1, got " + delta);
        helper.succeed();
    }

    /** A large gap ages a calf up to an adult; a small gap leaves it a (older) baby. */
    @GameTest(template = "arena")
    public void babyCatchupAgesTowardAdult(GameTestHelper helper) {
        Cow bigGap = helper.spawn(EntityType.COW, new BlockPos(3, 2, 3));
        bigGap.setAge(-1000);
        CatchupEvents.ageForGap(bigGap, 4000, 0.7); // step 2800 > 1000 → clamps to adult
        helper.assertFalse(bigGap.isBaby(), "a long gap should grow the calf up, age " + bigGap.getAge());

        Cow smallGap = helper.spawn(EntityType.COW, new BlockPos(5, 2, 3));
        smallGap.setAge(-1000);
        CatchupEvents.ageForGap(smallGap, 500, 0.7); // step 350 → -650, still a baby but older
        helper.assertTrue(smallGap.isBaby(), "a short gap should still leave a baby");
        helper.assertTrue(smallGap.getAge() > -1000, "but it should have aged, age " + smallGap.getAge());
        helper.succeed();
    }

    /** A breeding cooldown (positive age) drains toward breed-ready over a gap, never past 0. */
    @GameTest(template = "arena")
    public void cooldownCatchupClears(GameTestHelper helper) {
        Cow cow = helper.spawn(EntityType.COW, new BlockPos(3, 2, 3));
        cow.setAge(1000); // mid post-breed cooldown
        CatchupEvents.ageForGap(cow, 4000, 0.7); // step 2800 > 1000 → clears to 0
        helper.assertValueEqual(cow.getAge(), 0, "cooldown should clear to breed-ready, never negative");
        helper.succeed();
    }

    /**
     * Drops-only-from-a-real-kill: an attacker-less death (suffocation) suppresses a mob's drops, while a
     * player-attributed death does not. Exercises the real {@link DamageSources} the game builds.
     */
    @GameTest(template = "arena")
    public void suppressesDropsOnlyForAttackerlessDeaths(GameTestHelper helper) {
        Cow cow = helper.spawn(EntityType.COW, new BlockPos(3, 2, 3));
        DamageSources sources = helper.getLevel().damageSources();

        helper.assertTrue(
                NaturalDeathEvents.shouldSuppressDrops(cow, sources.inWall()),
                "suffocation has no attacker — drops should be suppressed");
        helper.assertFalse(
                NaturalDeathEvents.shouldSuppressDrops(cow, sources.mobAttack(cow)),
                "a mob kill has an attacker — drops should be kept");
        helper.assertFalse(
                NaturalDeathEvents.shouldSuppressDrops(
                        helper.makeMockPlayer(GameType.SURVIVAL), sources.inWall()),
                "player victims are exempt — inventory drops must never be suppressed");
        helper.succeed();
    }

    /**
     * Repopulation density cap only counts LAND animals (CREATURE): a cow counts, a cod (WATER_CREATURE)
     * does not. This is the add-only safety — the cap that stops a chunk being piled onto must ignore the
     * self-populating water/ambient life the system deliberately leaves alone.
     */
    @GameTest(template = "arena")
    public void densityCapCountsAllLandAnimals(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos here = new BlockPos(3, 2, 3);
        ChunkPos chunk = new ChunkPos(helper.absolutePos(here));

        // Delta-based (robust to anything else already in the chunk): a cod adds nothing, a cow adds one.
        // Both spawn at `here` so they are guaranteed in `chunk` — spawning the cow at a different
        // relative position risks a neighbouring chunk when the arena straddles a chunk boundary.
        int base = WildlifeRepopulation.countLandCreatures(level, chunk);
        helper.spawn(EntityType.COD, here); // WATER_CREATURE — self-populating, must be ignored
        helper.assertValueEqual(WildlifeRepopulation.countLandCreatures(level, chunk), base,
                "a cod (WATER_CREATURE) must not count toward the land-animal density cap");
        helper.spawn(EntityType.COW, here); // CREATURE
        helper.assertValueEqual(WildlifeRepopulation.countLandCreatures(level, chunk), base + 1,
                "a cow (CREATURE) must count exactly once");
        helper.assertFalse(WildlifeRepopulation.repopulate(level, chunk, 1.0),
                "any CREATURE, regardless of ownership, must block a top-up at the default target of one");
        helper.succeed();
    }

    /**
     * The calibration reset ({@code /repopcal clearwild}) is the one destructive helper in the
     * repopulation kit, so its protection predicate must be provably safe: a plain wild cow is
     * removed, while a named or persistence-flagged one — anything a player plausibly owns — survives.
     * All three spawn at the SAME position so they share a chunk and radius 0 covers exactly them
     * (no cross-arena bleed).
     */
    @GameTest(template = "arena")
    public void clearWildSparesProtectedAnimals(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos here = new BlockPos(3, 2, 3);
        // helper.spawn marks mobs persistent (anti-despawn), which IS one of the protections —
        // so the wild + named cows are added directly, without that flag.
        Cow wild = addPlainCow(helper, here);
        Cow named = addPlainCow(helper, here);
        named.setCustomName(Component.literal("Bessie"));
        Cow persistent = helper.spawn(EntityType.COW, here); // persistence flag set by the helper

        helper.assertTrue(RepopCalibrationCommands.isWild(wild), "an untouched cow is wild");
        helper.assertFalse(RepopCalibrationCommands.isWild(named), "a named cow is protected");
        helper.assertFalse(RepopCalibrationCommands.isWild(persistent), "a persistent cow is protected");

        RepopCalibrationCommands.clearWild(level, new ChunkPos(helper.absolutePos(here)), 0);
        helper.assertTrue(wild.isRemoved(), "clearwild must remove the wild cow");
        helper.assertFalse(named.isRemoved(), "clearwild must spare the named cow");
        helper.assertFalse(persistent.isRemoved(), "clearwild must spare the persistent cow");
        helper.succeed();
    }

    /**
     * Automatic recovery is add-only. An existing wild cow reaches the sparse density target and
     * blocks a top-up, but is never removed or changed.
     */
    @GameTest(template = "arena")
    public void repopulateLeavesExistingWildUntouched(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos here = new BlockPos(3, 2, 3);
        ChunkPos chunk = new ChunkPos(helper.absolutePos(here));

        Cow wild = addPlainCow(helper, here);

        helper.assertFalse(WildlifeRepopulation.repopulate(level, chunk, 1.0),
                "an existing wild creature must block an add-only top-up");
        helper.assertFalse(wild.isRemoved(), "automatic recovery must never remove an existing wild cow");
        helper.succeed();
    }

    /**
     * A creature riding in a vehicle remains part of the chunk's census. It must survive and block
     * automatic top-up just like a free-standing animal.
     */
    @GameTest(template = "arena")
    public void vehiclePassengerSurvivesAndBlocksTopUp(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos here = new BlockPos(3, 2, 3);
        ChunkPos chunk = new ChunkPos(helper.absolutePos(here));

        BlockPos abs = helper.absolutePos(here);
        Boat boat = EntityType.BOAT.create(level);
        boat.moveTo(abs.getX() + 0.5, abs.getY(), abs.getZ() + 0.5);
        level.addFreshEntity(boat);
        Cow passenger = addPlainCow(helper, here);
        helper.assertTrue(passenger.startRiding(boat, true), "the cow must enter the test boat");

        helper.assertFalse(WildlifeRepopulation.repopulate(level, chunk, 1.0),
                "a vehicle passenger must count toward the density cap and block top-up");
        helper.assertFalse(passenger.isRemoved(), "automatic recovery must leave the passenger alive");
        helper.assertTrue(passenger.getVehicle() == boat, "automatic recovery must not detach the passenger");
        helper.succeed();
    }

    /**
     * Automatic recovery never invokes the retained calibration-only passive thinning helper. Existing
     * fish all survive, and even a successful land recovery can add no more than one creature.
     */
    @GameTest(template = "arena")
    public void repopulateDoesNotThinPassiveMobs(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos here = new BlockPos(3, 2, 3);
        ChunkPos chunk = new ChunkPos(helper.absolutePos(here));
        Cod[] wild = new Cod[6];
        for (int i = 0; i < 6; i++) {
            wild[i] = addPlainCod(helper, here);
        }
        int creaturesBefore = WildlifeRepopulation.countLandCreatures(level, chunk);
        WildlifeRepopulation.repopulate(level, chunk, 1.0);
        for (Cod cod : wild) {
            helper.assertFalse(cod.isRemoved(), "automatic recovery must not thin passive mobs");
        }
        int creaturesAfter = WildlifeRepopulation.countLandCreatures(level, chunk);
        helper.assertTrue(creaturesAfter <= creaturesBefore + 1,
                "one recovery attempt may add at most one CREATURE");
        helper.succeed();
    }

    /** The singleton uses registered terrain rules and both NeoForge spawn-position hooks. */
    @GameTest(template = "arena")
    public void singletonHonorsRegisteredPlacementRules(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos relative = new BlockPos(3, 2, 3);
        BlockPos absolute = helper.absolutePos(relative);
        ChunkPos chunk = new ChunkPos(absolute);
        int before = WildlifeRepopulation.countLandCreatures(level, chunk);
        BlockPos candidate = SpawnPlacements.getPlacementType(EntityType.COW).adjustSpawnPosition(
                level,
                new BlockPos(
                        absolute.getX(),
                        level.getHeight(SpawnPlacements.getHeightmapType(EntityType.COW),
                                absolute.getX(), absolute.getZ()),
                        absolute.getZ()));
        BlockPos ground = candidate.below();

        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                level.setBlockAndUpdate(ground.offset(dx, 0, dz), Blocks.GRASS_BLOCK.defaultBlockState());
                level.setBlockAndUpdate(candidate.offset(dx, 0, dz), Blocks.AIR.defaultBlockState());
                level.setBlockAndUpdate(candidate.offset(dx, 1, dz), Blocks.AIR.defaultBlockState());
            }
        }
        level.setBlockAndUpdate(ground, Blocks.STONE.defaultBlockState());
        helper.assertFalse(WildlifeRepopulation.trySpawnAt(
                        level, chunk, EntityType.COW, absolute.getX(), absolute.getZ()),
                "a cow must fail its registered ANIMALS_SPAWNABLE_ON terrain predicate on stone");

        level.setBlockAndUpdate(ground, Blocks.GRASS_BLOCK.defaultBlockState());
        helper.assertTrue(level.getRawBrightness(candidate, 0) > 8,
                "the valid control position must satisfy the registered animal light rule");
        boolean[] placementVetoEnabled = {true};
        MobSpawnEvent.PositionCheck.Result[] positionResult = {
            MobSpawnEvent.PositionCheck.Result.DEFAULT
        };
        Object veto = new Object() {
            @SubscribeEvent
            public void vetoCow(MobSpawnEvent.SpawnPlacementCheck event) {
                if (placementVetoEnabled[0]
                        && event.getEntityType() == EntityType.COW
                        && event.getSpawnType() == net.minecraft.world.entity.MobSpawnType.CHUNK_GENERATION) {
                    event.setResult(MobSpawnEvent.SpawnPlacementCheck.Result.FAIL);
                }
            }

            @SubscribeEvent
            public void vetoCow(MobSpawnEvent.PositionCheck event) {
                if (event.getEntity().getType() == EntityType.COW
                        && event.getSpawnType() == net.minecraft.world.entity.MobSpawnType.CHUNK_GENERATION) {
                    event.setResult(positionResult[0]);
                }
            }
        };
        NeoForge.EVENT_BUS.register(veto);
        try {
            helper.assertFalse(WildlifeRepopulation.trySpawnAt(
                            level, chunk, EntityType.COW, absolute.getX(), absolute.getZ()),
                    "a NeoForge spawn-placement veto must block singleton recovery");
            placementVetoEnabled[0] = false;
            positionResult[0] = MobSpawnEvent.PositionCheck.Result.FAIL;
            helper.assertFalse(WildlifeRepopulation.trySpawnAt(
                            level, chunk, EntityType.COW, absolute.getX(), absolute.getZ()),
                    "a NeoForge position veto must block singleton recovery");
            positionResult[0] = MobSpawnEvent.PositionCheck.Result.SUCCEED;
            helper.assertTrue(WildlifeRepopulation.trySpawnAt(
                            level, chunk, EntityType.COW, absolute.getX(), absolute.getZ()),
                    "valid bright grass with permitting hooks must add one cow");
        } finally {
            NeoForge.EVENT_BUS.unregister(veto);
        }
        helper.assertValueEqual(WildlifeRepopulation.countLandCreatures(level, chunk), before + 1,
                "the successful singleton attempt must add exactly one creature");
        helper.succeed();
    }

    /** Rewild recovery becomes due exactly at the configured elapsed-day boundary. */
    @GameTest(template = "arena")
    public void rewildElapsedTimeBoundary(GameTestHelper helper) {
        long seen = 123_456L;
        long interval = 6L * 24_000L;
        helper.assertFalse(WildlifeRepopulation.isRewildDue(
                        NewHavenCoreAttachments.UNSTAMPED, seen + interval, 6),
                "an uninitialized clock must not trigger recovery");
        helper.assertFalse(WildlifeRepopulation.isRewildDue(seen, seen + interval - 1, 6),
                "recovery must not trigger one tick before the elapsed boundary");
        helper.assertTrue(WildlifeRepopulation.isRewildDue(seen, seen + interval, 6),
                "recovery must trigger exactly at the elapsed boundary");
        helper.succeed();
    }

    /** A cod added without GameTestHelper.spawn's persistence flag — i.e. genuinely wild. */
    private static Cod addPlainCod(GameTestHelper helper, BlockPos rel) {
        ServerLevel level = helper.getLevel();
        Cod cod = EntityType.COD.create(level);
        BlockPos abs = helper.absolutePos(rel);
        cod.moveTo(abs.getX() + 0.5, abs.getY(), abs.getZ() + 0.5, 0.0F, 0.0F);
        level.addFreshEntity(cod);
        return cod;
    }

    /** A cow added without GameTestHelper.spawn's persistence flag — i.e. genuinely wild. */
    private static Cow addPlainCow(GameTestHelper helper, BlockPos rel) {
        ServerLevel level = helper.getLevel();
        Cow cow = EntityType.COW.create(level);
        BlockPos abs = helper.absolutePos(rel);
        cow.moveTo(abs.getX() + 0.5, abs.getY(), abs.getZ() + 0.5, 0.0F, 0.0F);
        level.addFreshEntity(cow);
        return cow;
    }
}
