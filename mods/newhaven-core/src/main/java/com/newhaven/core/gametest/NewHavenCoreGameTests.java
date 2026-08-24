package com.newhaven.core.gametest;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.newhaven.core.CatchupEvents;
import com.newhaven.core.NaturalDeathEvents;
import com.newhaven.core.NewHavenCoreAttachments;
import com.newhaven.core.NewHavenCoreConfig;
import com.newhaven.core.NewHavenCoreMod;
import com.newhaven.core.RepopCalibrationCommands;
import com.newhaven.core.SafeAnimalVoyageEvents;
import com.newhaven.core.ThrasherBoatHuntGoal;
import com.newhaven.core.WildlifeRepopulation;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.neoforged.fml.loading.FMLPaths;
import net.minecraft.world.InteractionHand;
import net.minecraft.network.chat.Component;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSources;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.animal.Cod;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import com.talhanation.smallships.world.entity.ship.Ship;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.phys.Vec3;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.GameType;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityMountEvent;
import net.neoforged.neoforge.event.entity.living.MobSpawnEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import tschipp.carryon.common.carry.CarryOnData;
import tschipp.carryon.common.carry.CarryOnDataManager;
import java.util.UUID;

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

    /** Loaded and unloaded pacing share Tempo's shipped two-week completion point. */
    @GameTest(template = "arena")
    public void animalCatchupMatchesShippedTempoPacing(GameTestHelper helper) {
        Cow calf = helper.spawn(EntityType.COW, new BlockPos(3, 2, 3));
        calf.setAge(-24_000);
        CatchupEvents.ageForGap(calf, 504_202, 0.0476, 0.0119);
        helper.assertFalse(calf.isBaby(), "two weeks of server ticks should grow the calf up");

        Cow parent = helper.spawn(EntityType.COW, new BlockPos(5, 2, 3));
        parent.setAge(6_000);
        CatchupEvents.ageForGap(parent, 504_202, 0.0476, 0.0119);
        helper.assertValueEqual(parent.getAge(), 0, "the same gap should clear the breeding cooldown");
        helper.succeed();
    }

    /** A breeding cooldown (positive age) drains toward breed-ready over a gap, never past 0. */
    @GameTest(template = "arena")
    public void cooldownCatchupClears(GameTestHelper helper) {
        Cow cow = helper.spawn(EntityType.COW, new BlockPos(3, 2, 3));
        cow.setAge(1000); // mid post-breed cooldown
        CatchupEvents.ageForGap(cow, 4000, 0.1, 0.7); // cooldown step 2800 > 1000 → clears to 0
        helper.assertValueEqual(cow.getAge(), 0, "cooldown should clear to breed-ready, never negative");
        helper.succeed();
    }

    /** A legacy dayTime stamp migrates without being interpreted as a gameTime clock. */
    @GameTest(template = "arena")
    public void animalClockMigrationAndRollbackAreSafe(GameTestHelper helper) {
        Cow oldSave = helper.spawn(EntityType.COW, new BlockPos(3, 2, 3));
        oldSave.setAge(-1000);
        oldSave.setData(NewHavenCoreAttachments.ENTITY_LAST_SEEN, 1L);
        oldSave.setData(NewHavenCoreAttachments.ANIMAL_LAST_GAME_TIME, NewHavenCoreAttachments.UNSTAMPED);
        CatchupEvents.catchUpAnimal(oldSave, 10_000L, 1.0, 1.0);
        helper.assertValueEqual(oldSave.getAge(), -1000, "legacy dayTime must not cause phantom catch-up");
        helper.assertTrue(oldSave.getData(NewHavenCoreAttachments.ANIMAL_LAST_GAME_TIME) == 10_000L,
                "an old save should receive the new gameTime stamp");

        oldSave.setData(NewHavenCoreAttachments.ANIMAL_LAST_GAME_TIME, 20_000L);
        CatchupEvents.catchUpAnimal(oldSave, 19_000L, 1.0, 1.0);
        helper.assertValueEqual(oldSave.getAge(), -1000, "a clock rollback must not age the animal");
        helper.assertTrue(oldSave.getData(NewHavenCoreAttachments.ANIMAL_LAST_GAME_TIME) == 19_000L,
                "a rollback should rebase the stamp so future gaps can recover");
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
     * Fish drop their item only when a player harvests them: a player kill drops, while a predator/mob
     * kill or a natural death leaves no fish item. The rule targets {@link net.minecraft.world.entity.animal.AbstractFish}
     * (vanilla + modded fish) and must never touch land animals.
     */
    @GameTest(template = "arena")
    public void fishDropOnlyFromPlayerKills(GameTestHelper helper) {
        Cod fish = helper.spawn(EntityType.COD, new BlockPos(3, 2, 3));
        Cow land = helper.spawn(EntityType.COW, new BlockPos(5, 2, 3));
        DamageSources sources = helper.getLevel().damageSources();

        helper.assertFalse(
                NaturalDeathEvents.shouldSuppressFishDrops(fish, sources.playerAttack(helper.makeMockPlayer(GameType.SURVIVAL))),
                "a player kill harvests the fish — its item must drop");
        helper.assertTrue(
                NaturalDeathEvents.shouldSuppressFishDrops(fish, sources.mobAttack(land)),
                "a predator/mob kill eats the fish — no dropped item");
        helper.assertTrue(
                NaturalDeathEvents.shouldSuppressFishDrops(fish, sources.drown()),
                "a natural death leaves no fish item");
        helper.assertFalse(
                NaturalDeathEvents.shouldSuppressFishDrops(land, sources.mobAttack(land)),
                "the fish rule must never touch a land animal");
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
        while (WildlifeRepopulation.countLandCreatures(level, chunk) < NewHavenCoreConfig.REPOP_TARGET_PER_CHUNK.get()) {
            helper.spawn(EntityType.COW, here);
        }
        helper.assertFalse(WildlifeRepopulation.repopulate(level, chunk, 1.0),
                "CREATURE mobs filling the chunk budget must block a top-up");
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
        int before = WildlifeRepopulation.countLandCreatures(level, chunk);

        WildlifeRepopulation.repopulate(level, chunk, 1.0);
        helper.assertFalse(wild.isRemoved(), "automatic recovery must never remove an existing wild cow");
        helper.assertTrue(WildlifeRepopulation.countLandCreatures(level, chunk) >= before,
                "recovery is add-only — it never reduces the chunk's existing creatures");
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
        // A player-led cow is the only wild passive mob the #124 boat-boarding gate
        // admits, and the only way a transported animal legitimately rides in prod.
        Player rider = helper.makeMockPlayer(GameType.SURVIVAL);
        passenger.setLeashedTo(rider, false);
        helper.assertTrue(passenger.startRiding(boat), "the player-led cow must enter the test boat");
        passenger.dropLeash(true, false);

        while (WildlifeRepopulation.countLandCreatures(level, chunk) < NewHavenCoreConfig.REPOP_TARGET_PER_CHUNK.get()) {
            addPlainCow(helper, here);
        }
        helper.assertFalse(WildlifeRepopulation.repopulate(level, chunk, 1.0),
                "a vehicle passenger counts toward the budget; a full chunk blocks a top-up");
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

        // A wide, uniform platform with cleared air above: trySpawnAt resolves its own spawn position
        // (getHeight + a chunk-interior Mth.clamp), which can land a block or two off the exact test
        // spot depending on where this arena sits relative to a chunk boundary. Making the whole area
        // one material means that resolved position always reads the material under test — the earlier
        // "center stone, grass neighbours" setup flaked when the resolved spot landed on a neighbour.
        layAnimalPlatform(level, ground, Blocks.STONE.defaultBlockState());
        helper.assertFalse(WildlifeRepopulation.trySpawnAt(
                        level, chunk, EntityType.COW, absolute.getX(), absolute.getZ()),
                "a cow must fail its registered ANIMALS_SPAWNABLE_ON terrain predicate on stone");

        layAnimalPlatform(level, ground, Blocks.GRASS_BLOCK.defaultBlockState());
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

    @GameTest(template = "arena")
    public void rejectsUnsolicitedAndHostileBoatMounts(GameTestHelper helper) {
        Boat boat = helper.spawn(EntityType.BOAT, new BlockPos(3, 2, 3));
        Cow cow = helper.spawn(EntityType.COW, new BlockPos(3, 2, 4));
        Zombie zombie = helper.spawn(EntityType.ZOMBIE, new BlockPos(3, 2, 5));
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);

        helper.assertFalse(cow.startRiding(boat), "an unled passive mob must not auto-board");
        zombie.setLeashedTo(player, false);
        helper.assertFalse(zombie.startRiding(boat), "a hostile mob must not board even when player-led");
        helper.succeed();
    }

    @GameTest(template = "arena")
    public void permitsPlayerLedPassiveBoatMount(GameTestHelper helper) {
        Boat boat = helper.spawn(EntityType.BOAT, new BlockPos(3, 2, 3));
        Cow cow = helper.spawn(EntityType.COW, new BlockPos(3, 2, 4));
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);

        cow.setLeashedTo(player, false);
        helper.assertTrue(cow.startRiding(boat), "a passive mob led by a player may board");
        helper.assertValueEqual(cow.getVehicle(), boat, "the led cow should occupy the boat");
        helper.succeed();
    }

    @GameTest(template = "arena")
    public void restoresPersistedSmallShipPassenger(GameTestHelper helper) {
        Boat ship = addSmallShip(helper, new BlockPos(3, 2, 3));
        Cow cow = helper.spawn(EntityType.COW, new BlockPos(3, 2, 4));
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        cow.setLeashedTo(player, false);
        helper.assertTrue(cow.startRiding(ship), "a player-led cow should board before the vessel is saved");
        cow.dropLeash(true, false);

        CompoundTag savedShip = new CompoundTag();
        helper.assertTrue(ship.save(savedShip), "the Small Ship and its passenger should serialize");
        Entity restored = EntityType.loadEntityRecursive(savedShip, helper.getLevel(), entity -> entity);

        helper.assertTrue(restored instanceof Boat, "the saved Small Ship should deserialize");
        helper.assertValueEqual(restored.getPassengers().size(), 1, "the saved passenger should remain seated");
        helper.assertTrue(restored.getFirstPassenger() instanceof Cow, "the restored passenger should be the cow");
        helper.succeed();
    }

    @GameTest(template = "arena")
    public void rejectsHostilePersistedBoatPassenger(GameTestHelper helper) {
        Boat boat = helper.spawn(EntityType.BOAT, new BlockPos(3, 2, 3));
        Zombie zombie = helper.spawn(EntityType.ZOMBIE, new BlockPos(3, 2, 4));
        CompoundTag savedBoat = new CompoundTag();
        CompoundTag savedZombie = new CompoundTag();
        helper.assertTrue(boat.save(savedBoat), "the test boat should serialize");
        helper.assertTrue(zombie.saveAsPassenger(savedZombie), "the test zombie should serialize");
        ListTag passengers = new ListTag();
        passengers.add(savedZombie);
        savedBoat.put("Passengers", passengers);

        Entity restored = EntityType.loadEntityRecursive(savedBoat, helper.getLevel(), entity -> entity);

        helper.assertTrue(restored instanceof Boat, "the saved boat should deserialize");
        helper.assertTrue(restored.getPassengers().isEmpty(), "a hostile saved passenger must not be restored");
        helper.succeed();
    }

    @GameTest(template = "arena")
    public void carryOnPlacementSeatsOnlyTheAnimal(GameTestHelper helper) {
        Boat boat = helper.spawn(EntityType.BOAT, new BlockPos(3, 2, 3));
        ServerPlayer player = fakePlayer(helper, "carry-success");
        Cow carried = EntityType.COW.create(helper.getLevel());
        CarryOnData carry = CarryOnDataManager.getCarryData(player);
        carry.setEntity(carried);
        CarryOnDataManager.setCarryData(player, carry);

        helper.assertTrue(
                SafeAnimalVoyageEvents.placeCarriedPassenger(player, boat),
                "Carry On placement should fill an available boat seat");
        helper.assertFalse(player.isPassenger(), "placing an animal must never seat the player");
        helper.assertValueEqual(boat.getPassengers().size(), 1, "only the carried animal should be seated");
        helper.assertFalse(
                CarryOnDataManager.getCarryData(player).isCarrying(),
                "successful placement should clear Carry On state");
        helper.succeed();
    }

    @GameTest(template = "arena")
    public void carryOnPlacementSupportsPinnedSmallShips(GameTestHelper helper) {
        Boat ship = addSmallShip(helper, new BlockPos(3, 2, 3));
        ServerPlayer player = fakePlayer(helper, "carry-small-ship");
        Cow carried = EntityType.COW.create(helper.getLevel());
        CarryOnData carry = CarryOnDataManager.getCarryData(player);
        carry.setEntity(carried);
        CarryOnDataManager.setCarryData(player, carry);

        helper.assertTrue(
                SafeAnimalVoyageEvents.placeCarriedPassenger(player, ship),
                "Carry On placement should use a Small Ship's available passenger seat");
        helper.assertFalse(player.isPassenger(), "Small Ship placement must not seat the player");
        helper.assertValueEqual(ship.getPassengers().size(), 1, "the cog should contain the carried animal");
        helper.succeed();
    }

    @GameTest(template = "arena")
    public void loginReseatOntoSmallShipIsBlocked(GameTestHelper helper) {
        Boat ship = addSmallShip(helper, new BlockPos(3, 2, 3));
        Boat vanillaBoat = helper.spawn(EntityType.BOAT, new BlockPos(6, 2, 3));
        ServerPlayer player = fakePlayer(helper, "login-reseat");

        // Drive the mount handler directly and check the veto, so the test does not depend on a fake
        // player actually seating on a boat (unreliable in the arena). tickCount 0 = the load-time
        // re-seat that stalls the server; it must be vetoed for a Small Ship so the player loads beside
        // it. A vanilla boat, and an in-game boarding (tickCount > 0), must pass through untouched.
        player.tickCount = 0;
        EntityMountEvent smallShipLogin = new EntityMountEvent(player, ship, player.level(), true);
        SafeAnimalVoyageEvents.onEntityMount(smallShipLogin);
        helper.assertTrue(smallShipLogin.isCanceled(),
                "a login-time re-seat onto a Small Ship must be canceled");

        EntityMountEvent vanillaLogin = new EntityMountEvent(player, vanillaBoat, player.level(), true);
        SafeAnimalVoyageEvents.onEntityMount(vanillaLogin);
        helper.assertFalse(vanillaLogin.isCanceled(),
                "a vanilla boat re-seat must be unaffected by the Small Ship guard");

        player.tickCount = 20;
        EntityMountEvent smallShipBoard = new EntityMountEvent(player, ship, player.level(), true);
        SafeAnimalVoyageEvents.onEntityMount(smallShipBoard);
        helper.assertFalse(smallShipBoard.isCanceled(),
                "deliberate in-game boarding of a Small Ship must not be canceled");
        helper.succeed();
    }

    @GameTest(template = "arena")
    public void vetoedLoginReseatParksTheShip(GameTestHelper helper) {
        Boat boat = addSmallShip(helper, new BlockPos(3, 2, 3));
        Ship ship = (Ship) boat;
        // A ship saved mid-sail (an ungraceful crash): moving, sail up.
        ship.setSpeed(3.0F);
        ship.setRotSpeed(1.0F);
        ship.getEntityData().set(Ship.SAIL_STATE, (byte) 3);
        boat.setDeltaMovement(new Vec3(0.4, 0.0, 0.4));

        ServerPlayer player = fakePlayer(helper, "park-reseat");
        player.tickCount = 0;
        EntityMountEvent reseat = new EntityMountEvent(player, boat, player.level(), true);
        SafeAnimalVoyageEvents.onEntityMount(reseat);

        helper.assertTrue(reseat.isCanceled(), "the login re-seat must be vetoed");
        helper.assertTrue(ship.getSpeed() == 0.0F, "the ship must be stopped (speed 0) so it cannot drift");
        helper.assertValueEqual((int) ship.getEntityData().get(Ship.SAIL_STATE), 0, "the sail must be dropped");
        helper.assertTrue(boat.getDeltaMovement().lengthSqr() < 1.0E-6, "the ship's momentum must be zeroed");
        helper.succeed();
    }

    @GameTest(template = "arena")
    public void fullBoatFailureKeepsCarryStateAtomic(GameTestHelper helper) {
        Boat boat = helper.spawn(EntityType.BOAT, new BlockPos(3, 2, 3));
        Player firstPassenger = helper.makeMockPlayer(GameType.SURVIVAL);
        Player secondPassenger = helper.makeMockPlayer(GameType.SURVIVAL);
        helper.assertTrue(firstPassenger.startRiding(boat), "first vanilla boat seat should be available");
        helper.assertTrue(secondPassenger.startRiding(boat), "second vanilla boat seat should be available");

        ServerPlayer carrier = fakePlayer(helper, "carry-full");
        Cow carried = EntityType.COW.create(helper.getLevel());
        CarryOnData carry = CarryOnDataManager.getCarryData(carrier);
        carry.setEntity(carried);
        CarryOnDataManager.setCarryData(carrier, carry);

        helper.assertFalse(
                SafeAnimalVoyageEvents.placeCarriedPassenger(carrier, boat),
                "a full boat must reject Carry On placement");
        helper.assertValueEqual(boat.getPassengers().size(), 2, "capacity failure must not disturb passengers");
        helper.assertTrue(
                CarryOnDataManager.getCarryData(carrier).isCarrying(CarryOnData.CarryType.ENTITY),
                "capacity failure must preserve the carried animal");
        helper.assertFalse(carrier.isPassenger(), "capacity failure must not seat the carrier");
        helper.succeed();
    }

    @GameTest(template = "arena")
    public void passengerRemovalRequiresCrouching(GameTestHelper helper) {
        Boat boat = helper.spawn(EntityType.BOAT, new BlockPos(3, 2, 3));
        Cow cow = helper.spawn(EntityType.COW, new BlockPos(3, 2, 4));
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        cow.setLeashedTo(player, false);
        helper.assertTrue(cow.startRiding(boat), "test passenger should board while led");
        cow.dropLeash(true, false);

        PlayerInteractEvent.EntityInteract ordinary =
                new PlayerInteractEvent.EntityInteract(player, InteractionHand.MAIN_HAND, cow);
        SafeAnimalVoyageEvents.onEntityInteract(ordinary);
        helper.assertTrue(ordinary.isCanceled(), "ordinary passenger interaction should be consumed");
        helper.assertTrue(cow.isPassenger(), "ordinary right-click must not eject a passenger");

        player.setShiftKeyDown(true);
        PlayerInteractEvent.EntityInteract deliberate =
                new PlayerInteractEvent.EntityInteract(player, InteractionHand.MAIN_HAND, cow);
        SafeAnimalVoyageEvents.onEntityInteract(deliberate);
        helper.assertFalse(cow.isPassenger(), "crouch + right-click should remove the passenger");
        helper.succeed();
    }

    @GameTest(template = "arena")
    public void thrasherHuntExcludesPinnedSmallShips(GameTestHelper helper) {
        Boat vanillaBoat = helper.spawn(EntityType.BOAT, new BlockPos(3, 2, 3));
        Boat ship = addSmallShip(helper, new BlockPos(3, 2, 5));

        helper.assertTrue(ThrasherBoatHuntGoal.isHuntableBoat(vanillaBoat), "vanilla boats remain huntable");
        helper.assertFalse(
                ThrasherBoatHuntGoal.isHuntableBoat(ship),
                "Small Ships must be excluded from thrasher ejection");
        helper.succeed();
    }

    /**
     * The event channel end to end from a player's keypress: a mock player runs /feedback through the
     * REAL command dispatcher, and it writes the expected typed envelope to events.jsonl. This covers
     * the one hop the pure {@code PackEventsTest} can't — the live command → outbox-file write,
     * including Brigadier registration, the player-only gate, and per-player attribution.
     */
    @GameTest(template = "arena")
    public void feedbackCommandWritesTypedEnvelopeToOutbox(GameTestHelper helper) {
        // PackEvents is package-private, so its OUTBOX_FILE constant is duplicated here on purpose.
        Path outbox = FMLPaths.GAMEDIR.get().resolve("events.jsonl");
        try {
            Files.deleteIfExists(outbox); // this test owns the file; start from a clean slate
        } catch (IOException e) {
            helper.fail("could not reset the outbox: " + e.getMessage());
            return;
        }

        // A FakePlayer is a real ServerPlayer (so /feedback's getPlayerOrException + per-player
        // attribution work) whose connection discards packets — unlike a mock network player, it never
        // trips another mod's login payload (e.g. CarryOn's sync_scripts) during setup.
        ServerPlayer player = fakePlayer(helper, "feedback");
        CommandSourceStack source = player.createCommandSourceStack();
        Commands commands = helper.getLevel().getServer().getCommands();
        commands.performPrefixedCommand(source, "feedback the boat is too slow");

        List<String> lines;
        try {
            lines = Files.readAllLines(outbox);
        } catch (IOException e) {
            helper.fail("outbox was not written: " + e.getMessage());
            return;
        }
        helper.assertTrue(lines.size() == 1, "one command should write one line, got " + lines.size());

        JsonObject fb = JsonParser.parseString(lines.get(0)).getAsJsonObject();
        helper.assertTrue("feedback".equals(fb.get("type").getAsString()),
                "the line must be a feedback event, got " + fb.get("type").getAsString());
        helper.assertTrue("the boat is too slow".equals(fb.get("payload").getAsJsonObject().get("text").getAsString()),
                "feedback text must round-trip through the envelope");
        helper.assertTrue(player.getGameProfile().getName().equals(fb.get("name").getAsString()),
                "feedback must be attributed to the player's name");
        helper.assertTrue(player.getUUID().toString().equals(fb.get("uuid").getAsString()),
                "feedback must carry the player's uuid");
        helper.assertFalse(fb.get("id").getAsString().isEmpty(),
                "feedback must carry a non-empty event id for idempotency");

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

    private static ServerPlayer fakePlayer(GameTestHelper helper, String name) {
        return FakePlayerFactory.get(
                helper.getLevel(), new GameProfile(UUID.randomUUID(), "[nh-" + name + "]"));
    }

    private static Boat addSmallShip(GameTestHelper helper, BlockPos rel) {
        Entity entity = BuiltInRegistries.ENTITY_TYPE
                .get(ResourceLocation.fromNamespaceAndPath("smallships", "cog"))
                .create(helper.getLevel());
        helper.assertTrue(entity instanceof Boat, "pinned Small Ships cog should extend vanilla Boat");
        Boat ship = (Boat) entity;
        BlockPos abs = helper.absolutePos(rel);
        ship.moveTo(abs.getX() + 0.5, abs.getY(), abs.getZ() + 0.5, 0.0F, 0.0F);
        helper.getLevel().addFreshEntity(ship);
        return ship;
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

    /**
     * Lay a wide (5x5) surface of {@code surface} at {@code ground} with three blocks of air cleared
     * above, so a spawn attempt resolves onto uniform, fully-controlled terrain no matter where the
     * arena sits relative to a chunk boundary. Deterministic replacement for the earlier single-block
     * setup whose resolved spawn position could land on a differently-typed neighbour.
     */
    private static void layAnimalPlatform(ServerLevel level, BlockPos ground, BlockState surface) {
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                level.setBlockAndUpdate(ground.offset(dx, 0, dz), surface);
                for (int dy = 1; dy <= 3; dy++) {
                    level.setBlockAndUpdate(ground.offset(dx, dy, dz), Blocks.AIR.defaultBlockState());
                }
            }
        }
    }
}
