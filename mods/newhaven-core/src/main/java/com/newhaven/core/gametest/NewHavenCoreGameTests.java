package com.newhaven.core.gametest;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.newhaven.core.AnimalOwnershipEvents;
import com.newhaven.core.BirdScoutGoal;
import com.newhaven.core.ClaimedLandIllagerEvents;
import com.newhaven.core.CatchupEvents;
import com.newhaven.core.NaturalDeathEvents;
import com.newhaven.core.NewHavenCoreAttachments;
import com.newhaven.core.NewHavenCoreConfig;
import com.newhaven.core.NewHavenCoreMod;
import com.newhaven.core.NightWolfPackEvents;
import com.newhaven.core.RepopCalibrationCommands;
import com.newhaven.core.OpacBridge;
import com.newhaven.core.StructureClaimGuard;
import com.newhaven.core.WildlifeRepopulation;
import com.newhaven.core.quests.QuestFirst;
import com.newhaven.core.quests.QuestFirstsLedger;
import com.newhaven.core.quests.QuestFirstsSavedData;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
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
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.animal.Cod;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.monster.Pillager;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.phys.Vec3;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;
import java.util.Set;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.GameType;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityMountEvent;
import net.neoforged.neoforge.event.entity.living.BabyEntitySpawnEvent;
import net.neoforged.neoforge.event.entity.living.MobSpawnEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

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
     * Continuous density enforcement trims a WILD overpopulation down to the cap while sparing owned
     * animals — the guarantee that "overtake density" never deletes a player's herd. Four wild cows plus
     * one named cow share a chunk; thinning CREATURE to a cap of 2 must leave exactly 2 wild (4 - 2
     * removed) and keep the named one, so 3 cows remain. A second pass at the cap is a no-op.
     */
    @GameTest(template = "arena")
    public void thinToCapTrimsWildExcessSparesOwned(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos here = new BlockPos(3, 2, 3);
        ChunkPos chunk = new ChunkPos(helper.absolutePos(here));
        for (int i = 0; i < 4; i++) {
            addPlainCow(helper, here);
        }
        Cow named = addPlainCow(helper, here);
        named.setCustomName(Component.literal("Bessie"));

        int removed = RepopCalibrationCommands.thinToCap(level, chunk, MobCategory.CREATURE, 2);
        helper.assertValueEqual(removed, 2, "thinning 4 wild + 1 owned to cap 2 removes 2 wild");
        helper.assertFalse(named.isRemoved(), "enforcement must never remove an owned (named) animal");
        helper.assertValueEqual(WildlifeRepopulation.countLandCreatures(level, chunk), 3,
                "2 wild survivors + the spared named cow remain");

        helper.assertValueEqual(RepopCalibrationCommands.thinToCap(level, chunk, MobCategory.CREATURE, 2), 0,
                "a chunk already at cap is not thinned again");
        helper.succeed();
    }

    /**
     * The invisible ownership claim: any direct interaction stamps the durable {@code ANIMAL_CLAIMED}
     * marker, and {@code isWild} then reads the animal as owned so {@code clearwild} spares it — closing
     * the fed-but-never-named-herd gap the live heuristics miss. The op-only {@code unclaim} releases it
     * back to wild. All at one position so radius 0 covers exactly this cow.
     */
    @GameTest(template = "arena")
    public void interactionClaimSparesWildAnimalFromClearWild(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos here = new BlockPos(3, 2, 3);
        ChunkPos chunk = new ChunkPos(helper.absolutePos(here));
        Cow cow = addPlainCow(helper, here);
        helper.assertTrue(RepopCalibrationCommands.isWild(cow), "an untouched cow starts wild");

        // Fire the real listener with a right-click interaction — the invisible auto-claim signal.
        ServerPlayer player = fakePlayer(helper, "claimer");
        AnimalOwnershipEvents.onEntityInteract(
                new PlayerInteractEvent.EntityInteract(player, InteractionHand.MAIN_HAND, cow));
        helper.assertTrue(cow.getData(NewHavenCoreAttachments.ANIMAL_CLAIMED),
                "interacting with a land animal durably claims it");
        helper.assertFalse(RepopCalibrationCommands.isWild(cow), "a claimed cow is no longer wild");

        // clearwild must now spare it, though it is unnamed, untamed, and non-persistent.
        RepopCalibrationCommands.clearWild(level, chunk, 0);
        helper.assertFalse(cow.isRemoved(), "clearwild must spare a claimed cow");

        // Op-only unclaim releases it back to wild so a later purge can bite again.
        RepopCalibrationCommands.setClaimed(level, chunk, 0, false);
        helper.assertTrue(RepopCalibrationCommands.isWild(cow), "unclaim returns the cow to wild");
        helper.succeed();
    }

    /**
     * A calf born of a bred pair inherits the claim, so a herd that grows on its own stays protected
     * without the player re-touching every animal — the birth half of the invisible auto-claim.
     */
    @GameTest(template = "arena")
    public void bredOffspringInheritsClaim(GameTestHelper helper) {
        BlockPos here = new BlockPos(3, 2, 3);
        Cow child = addPlainCow(helper, here);
        helper.assertFalse(child.getData(NewHavenCoreAttachments.ANIMAL_CLAIMED),
                "a calf is unclaimed until birth fires");

        AnimalOwnershipEvents.onBabySpawn(
                new BabyEntitySpawnEvent(addPlainCow(helper, here), addPlainCow(helper, here), child));
        helper.assertTrue(child.getData(NewHavenCoreAttachments.ANIMAL_CLAIMED),
                "a baby born of a bred pair inherits the claim");
        helper.assertFalse(RepopCalibrationCommands.isWild(child), "the inherited claim protects the calf");
        helper.succeed();
    }

    /**
     * The opt-in version-bump reset wipes with the exact {@code clearWild} predicate (OPAC-claimed
     * chunks are excluded a level up, in onChunkLoad): a plain wild animal is removed immediately,
     * while an engaged (player-touched) animal and a clearly-owned (named) one are spared outright.
     * All spawn at one position so radius 0 covers exactly them.
     */
    @GameTest(template = "arena")
    public void resetPurgeSparesOwnedAndEngagedRemovesWild(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos here = new BlockPos(3, 2, 3);
        ChunkPos chunk = new ChunkPos(helper.absolutePos(here));

        Cow wild = addPlainCow(helper, here);
        Cow engaged = engagedCow(helper, here);
        Cow owned = namedCow(helper, here, "Bessie");
        RepopCalibrationCommands.clearWild(level, chunk, 0);
        helper.assertTrue(wild.isRemoved(), "the reset purges a plain wild animal immediately");
        helper.assertFalse(engaged.isRemoved(), "the reset spares an engaged (player-touched) animal");
        helper.assertFalse(owned.isRemoved(), "the reset spares a clearly-owned animal");
        helper.succeed();
    }

    /** The real OPAC bridge must still recognize ordinary unclaimed terrain after the upgrade. */
    @GameTest(template = "arena")
    public void opacBridgeReportsUnclaimedTerrain(GameTestHelper helper) {
        helper.assertTrue(OpacBridge.isLoaded(), "the pinned OPAC is loaded in the GameTest");
        helper.assertFalse(
                OpacBridge.isChunkClaimed(helper.getLevel(),
                        new ChunkPos(helper.absolutePos(new BlockPos(3, 2, 3)))),
                "ordinary test terrain reports unclaimed");
        helper.succeed();
    }

    /**
     * The claimed-land illager gate keys on both entity type and spawn path: an illager arriving by a
     * world-spawn route (natural / structure / patrol) is a gate candidate, but the same illager placed
     * deliberately (spawn egg, command) is not, and a non-illager never is. This is the type/path half
     * of the rule; the claim lookup is the other half (exercised by the OPAC bridge test above).
     */
    @GameTest(template = "arena")
    public void illagerGateTargetsOnlyWorldSpawnedIllagers(GameTestHelper helper) {
        Pillager pillager = helper.spawn(EntityType.PILLAGER, new BlockPos(3, 2, 3));
        Cow cow = helper.spawn(EntityType.COW, new BlockPos(5, 2, 3));

        helper.assertTrue(
                ClaimedLandIllagerEvents.isGatedWorldSpawn(pillager, MobSpawnType.NATURAL),
                "a naturally-spawned pillager (the outpost path) is a gate candidate");
        helper.assertTrue(
                ClaimedLandIllagerEvents.isGatedWorldSpawn(pillager, MobSpawnType.PATROL),
                "a patrol pillager is a gate candidate");
        helper.assertFalse(
                ClaimedLandIllagerEvents.isGatedWorldSpawn(pillager, MobSpawnType.SPAWN_EGG),
                "a deliberately placed pillager (spawn egg) is never gated");
        helper.assertFalse(
                ClaimedLandIllagerEvents.isGatedWorldSpawn(cow, MobSpawnType.NATURAL),
                "a non-illager is never gated, however it spawned");
        helper.succeed();
    }

    /**
     * The structure claim guard's blocklist parse drops malformed ids and keeps valid ones, and the
     * shipped default embodies the design line: shared/progression structures (monument, stronghold)
     * are blocked, but a pillager outpost stays claimable so a player can still homestead one.
     */
    @GameTest(template = "arena")
    public void structureClaimBlocklistParsesAndDrawsTheLine(GameTestHelper helper) {
        Set<ResourceLocation> parsed = StructureClaimGuard.parseBlocklist(
                List.of("minecraft:monument", "not a valid id", "betterdeserttemples:desert_temple"));
        helper.assertTrue(parsed.contains(ResourceLocation.parse("minecraft:monument")),
                "a well-formed id is kept");
        helper.assertTrue(parsed.contains(ResourceLocation.parse("betterdeserttemples:desert_temple")),
                "a modded id is kept");
        helper.assertValueEqual(parsed.size(), 2, "the malformed id is dropped, not parsed");

        Set<ResourceLocation> shipped =
                StructureClaimGuard.parseBlocklist(NewHavenCoreConfig.STRUCTURE_CLAIM_BLOCKLIST.get());
        helper.assertTrue(shipped.contains(ResourceLocation.parse("minecraft:stronghold")),
                "the shipped default blocks the stronghold (end-portal lockout is the sharp case)");
        helper.assertTrue(shipped.contains(ResourceLocation.parse("minecraft:monument")),
                "the shipped default blocks the ocean monument");
        helper.assertFalse(shipped.contains(ResourceLocation.parse("minecraft:pillager_outpost")),
                "outposts stay claimable — homesteading one is the whole point");
        helper.succeed();
    }

    /**
     * The guard runs cleanly against a real server level: with no blocked structure at the test chunk it
     * allows the claim (returns false) rather than throwing, exercising the resolve-level / load-chunk /
     * scan-structures path. The next test exercises the real OPAC mixin with a structure reference.
     */
    @GameTest(template = "arena")
    public void structureClaimGuardAllowsChunkWithNoBlockedStructure(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ChunkPos chunk = new ChunkPos(helper.absolutePos(new BlockPos(3, 2, 3)));
        boolean blocked = StructureClaimGuard.isClaimBlocked(
                level.getServer(), level.dimension().location(), chunk.x, chunk.z);
        helper.assertFalse(blocked, "an ordinary chunk with no blocked structure is freely claimable");
        helper.succeed();
    }

    /** The actual OPAC call must guard the target, not the distant claim origin, and leave saved claims alone. */
    @GameTest(template = "arena")
    public void opacUpgradePreservesClaimsAndGuardsTargetChunk(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        var chunk = level.getChunkAt(helper.absolutePos(new BlockPos(3, 2, 3)));
        ChunkPos pos = chunk.getPos();
        var dimension = level.dimension().location();
        var structure = level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE)
                .get(ResourceLocation.withDefaultNamespace("monument"));
        var originalReferences = new java.util.HashMap<>(chunk.getAllReferences());
        var references = new java.util.HashMap<>(originalReferences);
        references.put(structure, new it.unimi.dsi.fastutil.longs.LongOpenHashSet(new long[] {pos.toLong()}));
        var claims = xaero.pac.common.server.ServerData.from(level.getServer()).getServerClaimsManager();
        UUID owner = xaero.pac.common.server.player.config.PlayerConfig.SERVER_CLAIM_UUID;
        helper.assertTrue(claims.get(dimension, pos.x, pos.z) == null, "test chunk starts unclaimed");
        chunk.setAllReferences(references);
        try {
            helper.assertTrue(StructureClaimGuard.isClaimBlocked(level.getServer(), dimension, pos.x, pos.z),
                    "fixture must expose a protected monument reference");
            var result = claims.tryToClaimHelper(dimension, owner, -1, pos.x + 100, pos.z + 100,
                    pos.x, pos.z, false, true, true, Integer.MAX_VALUE,
                    xaero.pac.common.claims.action.api.ClaimingAction.CLAIM);
            helper.assertTrue(result.getResultType() == xaero.pac.common.claims.result.api.ClaimResult.Type.NO_SERVER_PERMISSION,
                    "0.31.6 mixin must reject the target even when the origin is elsewhere");
            helper.assertTrue(claims.get(dimension, pos.x, pos.z) == null, "rejection must not create a claim");
            // Disk loading uses claim directly; it must remain allowed in a protected structure.
            claims.claim(dimension, owner, -1, pos.x, pos.z, false);
            helper.assertTrue(claims.get(dimension, pos.x, pos.z) != null, "existing saved claims remain loadable");
            helper.assertTrue(OpacBridge.isChunkClaimed(level, pos), "wildlife reset still recognizes claimed land");
            var unforce = claims.tryToClaimHelper(dimension, owner, -1, pos.x + 100, pos.z + 100,
                    pos.x, pos.z, false, true, true, Integer.MAX_VALUE,
                    xaero.pac.common.claims.action.api.ClaimingAction.UNFORCELOAD);
            helper.assertTrue(unforce.getResultType() != xaero.pac.common.claims.result.api.ClaimResult.Type.NO_SERVER_PERMISSION,
                    "guard must not obstruct non-claim actions on existing claims");
        } finally {
            claims.unclaim(dimension, pos.x, pos.z);
            chunk.setAllReferences(originalReferences);
        }
        helper.succeed();
    }

    /**
     * The seed pass itself is add-only: {@link WildlifeRepopulation#repopulate} only tops a chunk up to
     * the density target and never removes anything, so an existing wild cow both blocks a top-up and
     * survives it. (The chunk-load flow clears wild fauna before calling this on a qualifying visit; that
     * clear is exercised by the clearWild/reset tests above, not here.)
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
    // ------------------------------------------------------------------ water pass

    /**
     * The water seed pass places a marked, category-countable fish in a real pool. The registered
     * static rule (sea-level depth band) can never pass at the arena's Y, so it is force-passed via
     * the same NeoForge placement hook the land test uses — everything else (water column descent,
     * position validity, obstruction, finalize) runs for real.
     */
    @GameTest(template = "arena")
    public void waterSeedPlacesMarkedFishInPool(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        layWaterPool(helper, new BlockPos(4, 1, 4));
        BlockPos absolute = helper.absolutePos(new BlockPos(4, 1, 4));
        ChunkPos chunk = new ChunkPos(absolute);
        int before = WildlifeRepopulation.countCategory(level, chunk, MobCategory.WATER_AMBIENT);

        Object force = new Object() {
            @SubscribeEvent
            public void passCod(MobSpawnEvent.SpawnPlacementCheck event) {
                if (event.getEntityType() == EntityType.COD
                        && event.getSpawnType() == net.minecraft.world.entity.MobSpawnType.CHUNK_GENERATION) {
                    event.setResult(MobSpawnEvent.SpawnPlacementCheck.Result.SUCCEED);
                }
            }
        };
        NeoForge.EVENT_BUS.register(force);
        try {
            helper.assertTrue(WildlifeRepopulation.trySpawnWaterAt(
                            level, chunk, EntityType.COD, absolute.getX(), absolute.getZ()),
                    "the water pass must place a cod in a valid pool column");
        } finally {
            NeoForge.EVENT_BUS.unregister(force);
        }

        helper.assertValueEqual(
                WildlifeRepopulation.countCategory(level, chunk, MobCategory.WATER_AMBIENT), before + 1,
                "the seeded fish must count in the WATER_AMBIENT census");
        List<Cod> cods = level.getEntitiesOfClass(Cod.class,
                new net.minecraft.world.phys.AABB(absolute).inflate(4.0));
        helper.assertFalse(cods.isEmpty(), "the seeded cod must exist near the pool");
        helper.assertTrue(cods.stream().anyMatch(c -> c.getData(NewHavenCoreAttachments.REPOP_SEEDED)),
                "the seeded cod must carry the REPOP_SEEDED marker");
        helper.succeed();
    }

    /** The despawn veto engages for marked fish and stays out of the way for unmarked ones. */
    @GameTest(template = "arena")
    public void seededFishNeverNaturallyDespawns(GameTestHelper helper) {
        Cod seeded = addPlainCod(helper, new BlockPos(2, 2, 2));
        seeded.setData(NewHavenCoreAttachments.REPOP_SEEDED, true);
        Cod plain = addPlainCod(helper, new BlockPos(3, 2, 3));

        helper.assertTrue(net.neoforged.neoforge.event.EventHooks.checkMobDespawn(seeded),
                "a seeded fish's despawn check must be decided by the veto (DENY), not vanilla logic");
        helper.assertFalse(seeded.isRemoved(), "the vetoed seeded fish must not be removed");
        helper.assertFalse(net.neoforged.neoforge.event.EventHooks.checkMobDespawn(plain),
                "an unmarked fish must fall through to vanilla despawn logic (DEFAULT)");
        helper.succeed();
    }

    /**
     * The seeded marker is not ownership: clearWildWater removes seeded fish (the marker only
     * suppresses natural despawn), while a player-released bucketed fish is spared.
     */
    @GameTest(template = "arena")
    public void clearWildStillPurgesSeededFish(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Cod seeded = addPlainCod(helper, new BlockPos(2, 2, 2));
        seeded.setData(NewHavenCoreAttachments.REPOP_SEEDED, true);
        Cod bucketed = addPlainCod(helper, new BlockPos(3, 2, 3));
        bucketed.setFromBucket(true);

        ChunkPos chunk = new ChunkPos(helper.absolutePos(new BlockPos(2, 2, 2)));
        RepopCalibrationCommands.clearWildWater(level, chunk, 0);

        helper.assertTrue(seeded.isRemoved(), "a seeded (wild) fish must be removed by clearWildWater");
        helper.assertFalse(bucketed.isRemoved(), "a bucketed (player-released) fish must be spared");
        helper.succeed();
    }

    /** Guard the invariant that seeding never uses PersistenceRequired or reads as owned. */
    @GameTest(template = "arena")
    public void seededMarkerIsNotOwnership(GameTestHelper helper) {
        Cod seeded = addPlainCod(helper, new BlockPos(2, 2, 2));
        seeded.setData(NewHavenCoreAttachments.REPOP_SEEDED, true);
        helper.assertFalse(seeded.isPersistenceRequired(),
                "seeding must not set PersistenceRequired");
        helper.assertFalse(RepopCalibrationCommands.isHardOwned(seeded),
                "a seeded fish must not read as hard-owned");
        helper.assertTrue(RepopCalibrationCommands.isWild(seeded),
                "a seeded fish must remain wild (purgeable)");
        seeded.discard();
        helper.succeed();
    }

    // ------------------------------------------------------------------ night wolf pack

    /**
     * A pack wolf spawns already angry at the player, marked for the dawn cull, and never owned. Pack
     * size and distance are shrunk to fit the 9x9 arena (the cluster mechanics mirror the land family
     * loop already covered above); the per-wolf semantics are what this guards.
     */
    @GameTest(template = "arena")
    public void wolfSpawnsAngryAtPlayer(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = helper.absolutePos(new BlockPos(4, 1, 4));
        layAnimalPlatform(level, ground, Blocks.GRASS_BLOCK.defaultBlockState());
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                for (int dy = 4; dy <= 8; dy++) { // punch through the framework's arena barrier lid
                    level.setBlockAndUpdate(ground.offset(dx, dy, dz), Blocks.AIR.defaultBlockState());
                }
            }
        }
        ServerPlayer player = fakePlayer(helper, "hiker");
        BlockPos center = helper.absolutePos(new BlockPos(4, 2, 4));
        player.moveTo(center.getX() + 0.5, center.getY(), center.getZ() + 0.5, 0.0F, 0.0F);

        int oldMin = NewHavenCoreConfig.WOLF_ENCOUNTER_MIN_DISTANCE.get();
        int oldMax = NewHavenCoreConfig.WOLF_ENCOUNTER_MAX_DISTANCE.get();
        int oldPackMin = NewHavenCoreConfig.WOLF_ENCOUNTER_PACK_MIN.get();
        int oldPackMax = NewHavenCoreConfig.WOLF_ENCOUNTER_PACK_MAX.get();
        int placed;
        try {
            NewHavenCoreConfig.WOLF_ENCOUNTER_MIN_DISTANCE.set(1);
            NewHavenCoreConfig.WOLF_ENCOUNTER_MAX_DISTANCE.set(2);
            NewHavenCoreConfig.WOLF_ENCOUNTER_PACK_MIN.set(1);
            NewHavenCoreConfig.WOLF_ENCOUNTER_PACK_MAX.set(1);
            placed = NightWolfPackEvents.spawnPack(level, player);
        } finally {
            NewHavenCoreConfig.WOLF_ENCOUNTER_MIN_DISTANCE.set(oldMin);
            NewHavenCoreConfig.WOLF_ENCOUNTER_MAX_DISTANCE.set(oldMax);
            NewHavenCoreConfig.WOLF_ENCOUNTER_PACK_MIN.set(oldPackMin);
            NewHavenCoreConfig.WOLF_ENCOUNTER_PACK_MAX.set(oldPackMax);
        }

        helper.assertValueEqual(placed, 1, "the shrunk pack must place exactly one wolf");
        List<Wolf> wolves = level.getEntitiesOfClass(Wolf.class,
                new net.minecraft.world.phys.AABB(center).inflate(6.0),
                w -> w.getData(NewHavenCoreAttachments.WOLF_ENCOUNTER));
        helper.assertValueEqual(wolves.size(), 1, "exactly one marked pack wolf must exist");
        Wolf wolf = wolves.get(0);
        helper.assertTrue(wolf.isAngryAt(player), "the pack wolf must spawn angry at the player");
        helper.assertTrue(player.getUUID().equals(wolf.getPersistentAngerTarget()),
                "the anger target must be the encountered player");
        helper.assertFalse(wolf.isPersistenceRequired(), "pack wolves must not be persistent");
        helper.assertFalse(wolf.getData(NewHavenCoreAttachments.ANIMAL_CLAIMED),
                "pack wolves must not carry the player-claim marker");
        wolf.discard();
        helper.succeed();
    }

    /** The dawn cull removes unengaged marked wolves and keeps one a player has made theirs. */
    @GameTest(template = "arena")
    public void wolfPackDawnCullSparesClaimedWolves(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Wolf wild = addMarkedWolf(helper, new BlockPos(2, 2, 2));
        Wolf kept = addMarkedWolf(helper, new BlockPos(4, 2, 4));
        kept.setCustomName(Component.literal("Moon"));

        NightWolfPackEvents.cullAtDawn(level);

        helper.assertTrue(wild.isRemoved(), "an unengaged pack wolf must fade at dawn");
        helper.assertFalse(kept.isRemoved(), "a named (player-claimed) pack wolf must be kept");
        kept.discard();
        helper.succeed();
    }

    /**
     * A 5x5, three-deep water pool with a genuinely open column above: the test framework caps
     * each arena with a barrier lid, which would otherwise be what the heightmap-based water
     * surface search finds first.
     */
    private static void layWaterPool(GameTestHelper helper, BlockPos rel) {
        ServerLevel level = helper.getLevel();
        BlockPos base = helper.absolutePos(rel);
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                level.setBlockAndUpdate(base.offset(dx, -1, dz), Blocks.STONE.defaultBlockState());
                for (int dy = 0; dy <= 2; dy++) {
                    level.setBlockAndUpdate(base.offset(dx, dy, dz), Blocks.WATER.defaultBlockState());
                }
                for (int dy = 3; dy <= 8; dy++) {
                    level.setBlockAndUpdate(base.offset(dx, dy, dz), Blocks.AIR.defaultBlockState());
                }
            }
        }
    }

    /**
     * The scout's sensor sees only hostiles it has line of sight to. With open air a monster in range is
     * detected and a passive animal is ignored; drop a wall between the sensor and the monster and it goes
     * unseen — the bounded-radius + line-of-sight gate that keeps the scout from being a through-wall
     * tracker. Driven with a vanilla Wolf as the sensor (any Mob works) so it needs no Naturalist mob.
     */
    @GameTest(template = "arena")
    public void birdScoutSeesOnlyVisibleHostiles(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = helper.absolutePos(new BlockPos(2, 1, 4));
        layAnimalPlatform(level, ground, Blocks.GRASS_BLOCK.defaultBlockState());

        Mob sensor = spawnAt(helper, EntityType.WOLF, new BlockPos(2, 2, 2));
        Zombie threat = spawnAt(helper, EntityType.ZOMBIE, new BlockPos(2, 2, 6));
        Cow bystander = spawnAt(helper, EntityType.COW, new BlockPos(0, 2, 4));

        List<Mob> open = BirdScoutGoal.visibleThreats(sensor, 24.0);
        helper.assertTrue(open.contains(threat), "an in-range hostile with line of sight is detected");
        helper.assertFalse(open.contains(bystander), "a passive animal is never a threat");
        helper.assertValueEqual(open.size(), 1, "only the one visible hostile is reported");

        // Drop a solid wall between the sensor and the hostile.
        for (int dx = 1; dx <= 3; dx++) {
            for (int dy = 2; dy <= 4; dy++) {
                level.setBlockAndUpdate(helper.absolutePos(new BlockPos(dx, dy, 4)),
                        Blocks.STONE.defaultBlockState());
            }
        }

        helper.assertFalse(BirdScoutGoal.visibleThreats(sensor, 24.0).contains(threat),
                "a hostile behind a wall is not seen (no through-wall tracking)");
        sensor.discard();
        threat.discard();
        bystander.discard();
        helper.succeed();
    }

    /**
     * Threat detection is a true radius, not the query cube: a hostile that sits inside the scan AABB but
     * beyond the radial range is not reported, while one within the radius is.
     */
    @GameTest(template = "arena")
    public void birdScoutThreatsAreBoundedByTrueRadius(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        layAnimalPlatform(level, helper.absolutePos(new BlockPos(2, 1, 4)), Blocks.GRASS_BLOCK.defaultBlockState());
        Mob sensor = spawnAt(helper, EntityType.WOLF, new BlockPos(2, 2, 3));
        Zombie near = spawnAt(helper, EntityType.ZOMBIE, new BlockPos(2, 2, 4));   // ~1 block away
        Zombie farInBox = spawnAt(helper, EntityType.ZOMBIE, new BlockPos(4, 2, 4)); // in the cube, past r=2

        List<Mob> found = BirdScoutGoal.visibleThreats(sensor, 2.0);
        helper.assertTrue(found.contains(near), "a threat within the radius is detected");
        helper.assertFalse(found.contains(farInBox),
                "a threat inside the query AABB but beyond the radius is excluded");

        sensor.discard();
        near.discard();
        farInBox.discard();
        helper.succeed();
    }

    /** While scouting, keepOffOwner un-perches a bird riding the owner so it ranges ahead. */
    @GameTest(template = "arena")
    public void birdScoutKeepsScoutOffOwnersHead(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        layAnimalPlatform(level, helper.absolutePos(new BlockPos(2, 1, 2)), Blocks.GRASS_BLOCK.defaultBlockState());
        ServerPlayer owner = fakePlayer(helper, "keeper");
        BlockPos at = helper.absolutePos(new BlockPos(2, 2, 2));
        owner.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0.0F, 0.0F);

        Mob bird = spawnAt(helper, EntityType.WOLF, new BlockPos(2, 2, 2)); // stand-in sensor
        helper.assertTrue(bird.startRiding(owner, true) && bird.isPassenger(),
                "precondition: the bird is riding the owner (Naturalist head perch)");

        helper.assertTrue(BirdScoutGoal.keepOffOwner(bird, owner), "keepOffOwner reports it un-perched");
        helper.assertFalse(bird.isPassenger(), "the bird no longer rides the owner");

        bird.discard();
        helper.succeed();
    }

    /** Add a fresh entity at a relative arena position without GameTestHelper.spawn's persistence flag. */
    private static <T extends net.minecraft.world.entity.Entity> T spawnAt(
            GameTestHelper helper, EntityType<T> type, BlockPos rel) {
        T entity = type.create(helper.getLevel());
        BlockPos abs = helper.absolutePos(rel);
        entity.moveTo(abs.getX() + 0.5, abs.getY(), abs.getZ() + 0.5, 0.0F, 0.0F);
        helper.getLevel().addFreshEntity(entity);
        return entity;
    }

    private static Wolf addMarkedWolf(GameTestHelper helper, BlockPos rel) {
        ServerLevel level = helper.getLevel();
        Wolf wolf = EntityType.WOLF.create(level);
        BlockPos abs = helper.absolutePos(rel);
        wolf.moveTo(abs.getX() + 0.5, abs.getY(), abs.getZ() + 0.5, 0.0F, 0.0F);
        wolf.setData(NewHavenCoreAttachments.WOLF_ENCOUNTER, true);
        level.addFreshEntity(wolf);
        return wolf;
    }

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

    /** A cow added without GameTestHelper.spawn's persistence flag — i.e. genuinely wild. */
    private static Cow addPlainCow(GameTestHelper helper, BlockPos rel) {
        ServerLevel level = helper.getLevel();
        Cow cow = EntityType.COW.create(level);
        BlockPos abs = helper.absolutePos(rel);
        cow.moveTo(abs.getX() + 0.5, abs.getY(), abs.getZ() + 0.5, 0.0F, 0.0F);
        level.addFreshEntity(cow);
        return cow;
    }

    /** A wild cow carrying the engaged (player-touched) auto-claim marker. */
    private static Cow engagedCow(GameTestHelper helper, BlockPos rel) {
        Cow cow = addPlainCow(helper, rel);
        cow.setData(NewHavenCoreAttachments.ANIMAL_CLAIMED, true);
        return cow;
    }

    /** A named cow — a clearly-owned (hard-owned) animal a reset must never remove. */
    private static Cow namedCow(GameTestHelper helper, BlockPos rel, String name) {
        Cow cow = addPlainCow(helper, rel);
        cow.setCustomName(Component.literal(name));
        return cow;
    }

    /**
     * Quest server-firsts survive the real SavedData NBT adapter. A witnessed player first, a witnessed
     * UNKNOWN first, and a migrated pre-records marker all round-trip through {@code save}/{@code load}
     * (CompoundTag) intact — identity, team, and calendar stamp preserved, dateless markers left dateless.
     * The atomic-claim/JSON logic is unit-tested (QuestFirstsLedgerTest); this exercises the CompoundTag
     * path that only exists inside a live server.
     */
    @GameTest(template = "arena")
    public void questFirstsSurviveSaveLoad(GameTestHelper helper) {
        var registries = helper.getLevel().registryAccess();

        QuestFirstsSavedData data = new QuestFirstsSavedData();
        QuestFirst.Stamp stamp = new QuestFirst.Stamp("LATE_SPRING", 1, 36);
        UUID player = UUID.fromString("00000000-0000-0000-0000-000000000001");
        UUID team = UUID.fromString("00000000-0000-0000-0000-0000000000aa");
        data.ledger().claim(QuestFirst.player(
                "1A2B", player, "Ada", Optional.of(team), Optional.of("Homestead"), stamp));
        data.ledger().claim(QuestFirst.unknown(
                "3C4D", Optional.empty(), Optional.empty(), stamp));
        data.ledger().markPreRecords("5E6F");

        CompoundTag saved = data.save(new CompoundTag(), registries);
        QuestFirstsLedger reloaded = QuestFirstsSavedData.load(saved, registries).ledger();

        helper.assertTrue(reloaded.size() == 3, "all three records survive the round trip");
        QuestFirst back = reloaded.get("1A2B").orElseThrow();
        helper.assertTrue(back.actor() == QuestFirst.Actor.PLAYER, "player first stays a player first");
        helper.assertTrue(back.playerName().equals(Optional.of("Ada")), "completion-time name preserved");
        helper.assertTrue(back.teamId().equals(Optional.of(team)), "team identity preserved");
        helper.assertTrue(back.stamp().equals(Optional.of(stamp)), "calendar stamp preserved");
        helper.assertTrue(reloaded.get("3C4D").orElseThrow().actor() == QuestFirst.Actor.UNKNOWN,
                "unknown-actor first stays unknown");
        helper.assertTrue(reloaded.get("5E6F").orElseThrow().actor() == QuestFirst.Actor.PRE_RECORDS,
                "pre-records marker stays dateless");
        helper.succeed();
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
