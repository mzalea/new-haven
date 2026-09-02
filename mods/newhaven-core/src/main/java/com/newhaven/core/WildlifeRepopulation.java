package com.newhaven.core;

import com.mojang.logging.LogUtils;
import com.newhaven.core.wildlife.CrowdCap;
import com.newhaven.core.wildlife.WildlifeRulesetBridge;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.entity.living.MobDespawnEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import org.slf4j.Logger;

/**
 * Lazy wildlife repopulation for a pre-generated world. Chunky pregen skips the one-time worldgen
 * animal spawn, so land animals (the {@code CREATURE} category — sheep, cow, deer, bears) are nearly
 * absent, while bugs ({@code AMBIENT}) self-populate post-gen. On a chunk's first real player visit,
 * or after a sufficiently long unloaded gap, this clears the chunk's stray wild fauna and reseeds one
 * biome-appropriate encounter, so a qualifying visit reads as one coherent scene rather than a pile of
 * accumulated leftovers. The clear spares exactly what the purge machinery spares (owned + player-engaged
 * animals, and OPAC-claimed chunks — see below); everything the reseed adds is budget-bounded.
 *
 * <p><b>Water pass.</b> {@code WATER_AMBIENT} fish do respawn naturally, but they also natural-despawn
 * the moment no player is near, so open water reads dead (prod census 2026-08-25: ~1% of the fish cap
 * in use where players boat; zero dolphins). On the same qualifying visits, a chunk whose surface is
 * water may seed a clustered shoal of the biome's {@code WATER_AMBIENT} fish and occasionally a
 * {@code WATER_CREATURE} pod. Seeded water mobs carry {@code REPOP_SEEDED}, which vetoes natural
 * despawn ({@link #onMobDespawn}) — but is NOT ownership: they stay {@code isWild()}, so clearwild,
 * thinning, and the clean reseed still remove them, and the per-chunk water budgets bound accumulation.
 *
 * <p><b>Opt-in reset.</b> Setting {@code reset_version} above 0 arms a one-shot-per-chunk wipe for
 * re-evaluating a new ruleset: on the first visit after the bump to an UNCLAIMED chunk (see
 * {@link OpacBridge}), its wild land animals are cleared ({@link RepopCalibrationCommands#clearWild} —
 * exactly the manual command's predicate) and the chunk re-seeds. A bump re-evaluates the whole world,
 * so every unclaimed chunk is wiped the next time a player is near it, with no recency gate; the only
 * survivors are the two deliberate exceptions — OPAC-claimed land, and animals a player has directly
 * interacted with (the durable auto-claim marker from {@link AnimalOwnershipEvents}, plus the live
 * clearly-owned signals in {@link RepopCalibrationCommands#isHardOwned}). It shares the ordinary
 * reseed's clear predicate; its extra role is to force that clear on the next visit to already-seeded
 * chunks (not just rewild-due ones) when a new ruleset is armed. Inert unless armed.
 *
 * <p>The singleton attempt uses the biome's runtime weighted creature list and creature probability,
 * but deliberately ignores each entry's min/max pack sizes. It retains normal spawn-placement,
 * entity spawn-rule, and obstruction checks. A biome with an empty creature list simply gets nothing.
 *
 * <p>A serialized {@code CHUNK_REPOP_VERSION} (see {@link NewHavenCoreAttachments}) gates the
 * one-time first-visit seed: a chunk gets one attempt when its stored version is behind the config,
 * then stamps it (bump the config version to re-arm the world). Only a real player visit counts — a
 * Chunky pregen or force-load (nobody online, or no player within view distance) never consumes the
 * visit, since pregen runs only while the world is empty. The serialized {@code CHUNK_REPOP_SEEN}
 * clock permits one clear-and-reseed retry after {@code rewild_after_days} unloaded days. After the
 * clear, the surviving spared {@code CREATURE} mobs count toward the density cap, so an owned herd
 * still bounds how much the reseed adds. The clear spares exactly the purge exclusions — clearly-owned
 * animals ({@link RepopCalibrationCommands#isHardOwned}: persistent, named, leashed, ridden, tamed,
 * saddled), ENGAGED player-touched animals, and OPAC-claimed chunks — so a recently-seen but untouched
 * wild animal is NOT safe and is replaced by the reseed. Overworld only; server-side; config-gated.
 */
public final class WildlifeRepopulation {

    private static final Logger LOGGER = LogUtils.getLogger();

    /**
     * Farm livestock kept scarce in the wild so the frontier reads as wild fauna and ambience, not
     * free-range herds — you raise these at home. Defined as a mod tag so it is tunable per pack:
     * {@code data/newhaven_core/tags/entity_type/farm_animals.json}.
     */
    private static final TagKey<EntityType<?>> FARM_ANIMALS = TagKey.create(
            Registries.ENTITY_TYPE, ResourceLocation.fromNamespaceAndPath(NewHavenCoreMod.MOD_ID, "farm_animals"));

    private WildlifeRepopulation() {}

    @SubscribeEvent
    public static void onChunkLoad(ChunkEvent.Load event) {
        if (!NewHavenCoreConfig.REPOP_ENABLED.get()) {
            return;
        }
        int rulesetVersion = NewHavenCoreConfig.REPOP_VERSION.get();
        if (rulesetVersion <= 0) {
            return; // inert
        }
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getChunk() instanceof LevelChunk chunk)) {
            return;
        }
        if (level.dimension() != Level.OVERWORLD) {
            return; // surface biomes + their creature lists are what we seed
        }

        // A Chunky pregen (or any force-load) must NOT consume the first visit. Pregen runs only while
        // the world is empty — Lane 1 auto-pauses Chunky the instant anyone joins — so "nobody online"
        // means this load is not a visit. Cheap early-out before we schedule anything during heavy pregen.
        if (level.players().isEmpty()) {
            return;
        }

        // Defer: biome + entity views are reliable next tick, and spawning off the load callback is safe.
        ChunkPos cpos = chunk.getPos();
        level.getServer().execute(() -> {
            if (!level.hasChunk(cpos.x, cpos.z)) {
                return;
            }
            // Confirm a real visit: only a chunk within a player's view distance was loaded because a
            // player is there. A distant force-loaded chunk (players online but none near) is not a
            // visit, so leave it unstamped and eligible for a later real visit.
            if (!playerWithinView(level, cpos)) {
                return;
            }
            LevelChunk loaded = level.getChunk(cpos.x, cpos.z);
            long now = level.getDayTime();
            long lastSeen = loaded.getData(NewHavenCoreAttachments.CHUNK_REPOP_SEEN);
            boolean firstVisit = loaded.getData(NewHavenCoreAttachments.CHUNK_REPOP_VERSION) < rulesetVersion;
            boolean rewildDue = !firstVisit && isRewildDue(
                    lastSeen, now, NewHavenCoreConfig.REPOP_REWILD_DAYS.get());

            // Opt-in auto-reset: on the first visit after a reset_version bump, an UNCLAIMED chunk is
            // wiped of its wild land animals (owned + engaged + OPAC-claimed always spared — the same
            // predicate as the manual /repopcal clearwild) and re-seeded below under the current ruleset.
            // There is no recency gate: a bump re-evaluates the whole world, so any unclaimed chunk is
            // wiped the next time a player is near it, regardless of how recently it was last visited. The
            // per-chunk version stamp makes it one-shot, so a chunk is wiped once per bump and not again.
            // With reset_version 0 (default) this never fires and the automatic path stays add-only.
            boolean resetSeed = false;
            int resetVersion = NewHavenCoreConfig.REPOP_RESET_VERSION.get();
            if (resetVersion > 0
                    && loaded.getData(NewHavenCoreAttachments.CHUNK_RESET_VERSION) < resetVersion
                    && !OpacBridge.isChunkClaimed(level, cpos)) {
                RepopCalibrationCommands.clearWild(level, cpos, 0);
                RepopCalibrationCommands.clearWildWater(level, cpos, 0);
                loaded.setData(NewHavenCoreAttachments.CHUNK_RESET_VERSION, resetVersion);
                resetSeed = true;
            }

            // Every real return resets the absence clock. Stamp before rolling so failed placement and
            // no-spawn rolls cannot be retried by repeatedly reloading the chunk.
            loaded.setData(NewHavenCoreAttachments.CHUNK_REPOP_SEEN, now);

            // Continuous density enforcement (opt-in): runs on EVERY real visit, before the seeding gate
            // below — so a chunk vanilla has over-populated since its last visit is trimmed back to the
            // ruleset caps on approach, not just on the once-per-bump reseed. Unclaimed chunks only; wild,
            // unengaged excess only. This is the lever that makes the version the authority over density.
            if (NewHavenCoreConfig.REPOP_ENFORCE_ENABLED.get() && !OpacBridge.isChunkClaimed(level, cpos)) {
                enforceDensity(level, cpos);
            }

            // Crowd cap despawn-side (grinder defuser): dissolve herded hostile piles on visit. Rides the
            // spawn-authority arm, not enforcement, so a single flag governs both crowd seams. Unclaimed
            // chunks only; the spawn gate above (WildlifeSpawnAuthority) caps the source, this the pile.
            if (NewHavenCoreConfig.REPOP_SPAWN_AUTHORITY_ENABLED.get() && !OpacBridge.isChunkClaimed(level, cpos)) {
                thinHostileCrowds(level, cpos);
            }

            if (!firstVisit && !rewildDue && !resetSeed) {
                return;
            }
            if (firstVisit) {
                loaded.setData(NewHavenCoreAttachments.CHUNK_REPOP_VERSION, rulesetVersion);
            }

            // Clean repopulation: replace the chunk's stray wild fauna rather than piling a new encounter
            // on top of it, so a qualifying visit reseeds to one coherent, budget-bounded scene. Clear its
            // WILD land + water animals first, then reseed below. The prod-safety exclusions are exactly the
            // ones the purge machinery already honours: clearWild/clearWildWater spare owned and
            // player-engaged animals (isWild), and an OPAC-claimed chunk is never touched. A resetSeed visit
            // already ran this clear (with its own version stamp), so skip the repeat.
            if (!resetSeed && !OpacBridge.isChunkClaimed(level, cpos)) {
                RepopCalibrationCommands.clearWild(level, cpos, 0);
                RepopCalibrationCommands.clearWildWater(level, cpos, 0);
            }

            repopulate(level, cpos);
            if (NewHavenCoreConfig.REPOP_WATER_ENABLED.get()) {
                repopulateWater(level, cpos, NewHavenCoreConfig.REPOP_WATER_SPAWN_CHANCE.get());
            }
        });
    }

    /**
     * Thin herded hostile piles in the chunk to the local crowd cap in force for its (centre-sampled)
     * biome — the despawn half of {@link WildlifeSpawnAuthority}'s grinder defuser. Ungoverned biome or
     * no crowd cap → nothing to do. Caller guarantees the chunk is unclaimed and authority is armed.
     */
    private static void thinHostileCrowds(ServerLevel level, ChunkPos cpos) {
        Holder<Biome> biome = level.getBiome(
                new BlockPos(cpos.getMiddleBlockX(), level.getSeaLevel(), cpos.getMiddleBlockZ()));
        String biomeId = WildlifeRulesetBridge.biomeId(biome);
        if (biomeId == null) {
            return;
        }
        CrowdCap cap = WildlifeSpawnAuthority.effectiveCrowdCap(biomeId);
        if (cap != null) {
            RepopCalibrationCommands.thinCrowd(level, cpos, cap.radius(), cap.max());
        }
    }

    /**
     * Cap each self-populating category in the chunk to its ruleset ceiling, trimming only WILD excess
     * (see {@link RepopCalibrationCommands#thinToCap}). Caller guarantees the chunk is unclaimed and
     * enforcement is enabled. This runs on ordinary visits, so it is the counterweight to vanilla's own
     * spawning: whatever the mob-cap piled on since the last visit is clipped back to the ruleset.
     */
    private static void enforceDensity(ServerLevel level, ChunkPos cpos) {
        RepopCalibrationCommands.thinToCap(level, cpos, MobCategory.CREATURE,
                NewHavenCoreConfig.REPOP_ENFORCE_CAP_CREATURE.get());
        RepopCalibrationCommands.thinToCap(level, cpos, MobCategory.AMBIENT,
                NewHavenCoreConfig.REPOP_ENFORCE_CAP_AMBIENT.get());
        RepopCalibrationCommands.thinToCap(level, cpos, MobCategory.WATER_AMBIENT,
                NewHavenCoreConfig.REPOP_ENFORCE_CAP_WATER_AMBIENT.get());
        RepopCalibrationCommands.thinToCap(level, cpos, MobCategory.WATER_CREATURE,
                NewHavenCoreConfig.REPOP_ENFORCE_CAP_WATER_CREATURE.get());
    }

    /**
     * Seeded water mobs never natural-despawn — that is the whole point of seeding them (vanilla water
     * life evaporates when no player is near). Deliberately keyed on the attachment alone, not config,
     * so already-seeded fish stay protected even if the water pass is later disabled. Every purge path
     * uses {@code discard()}, which never runs despawn checks, so this veto cannot shield a mob from
     * clearwild, thinning, or the reset.
     */
    @SubscribeEvent
    public static void onMobDespawn(MobDespawnEvent event) {
        if (event.getEntity().getData(NewHavenCoreAttachments.REPOP_SEEDED)) {
            event.setResult(MobDespawnEvent.Result.DENY);
        }
    }

    /** Stamp the beginning of the unloaded interval so recovery measures absence, not chunk age. */
    @SubscribeEvent
    public static void onChunkUnload(ChunkEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level
                && event.getChunk() instanceof LevelChunk chunk
                && level.dimension() == Level.OVERWORLD) {
            chunk.setData(NewHavenCoreAttachments.CHUNK_REPOP_SEEN, level.getDayTime());
        }
    }

    public static boolean isRewildDue(long lastSeen, long now, int afterDays) {
        return lastSeen != NewHavenCoreAttachments.UNSTAMPED
                && now >= lastSeen
                && now - lastSeen >= afterDays * 24_000L;
    }

    /** A player within view distance of the chunk — i.e. this chunk loaded because they are there. */
    private static boolean playerWithinView(ServerLevel level, ChunkPos cpos) {
        int range = level.getServer().getPlayerList().getViewDistance() + 1;
        for (ServerPlayer player : level.players()) {
            ChunkPos pc = player.chunkPosition();
            if (Math.abs(pc.x - cpos.x) <= range && Math.abs(pc.z - cpos.z) <= range) {
                return true;
            }
        }
        return false;
    }

    private static void repopulate(ServerLevel level, ChunkPos cpos) {
        repopulate(level, cpos, NewHavenCoreConfig.REPOP_SPAWN_CHANCE.get());
    }

    /**
     * The add-only encounter seed pass, with the cozy-sparse chance explicit so the
     * {@code /repopcal seed} calibration command can sweep candidate values without touching config.
     * Most visits that pass the roll add a lone animal; some add a parent with a single young or a
     * small family of 2-3, clustered so it reads as one scene you stumble on. Never removes or mutates
     * existing mobs, and the whole encounter is clamped to the chunk's creature budget. Returns whether
     * the pass reached the biome roll (budget and chance roll both allow it).
     */
    public static boolean repopulate(ServerLevel level, ChunkPos cpos, double chance) {
        RandomSource random = level.getRandom();

        if (random.nextDouble() >= chance) {
            return false;
        }
        int room = NewHavenCoreConfig.REPOP_TARGET_PER_CHUNK.get() - countLandCreatures(level, cpos);
        if (room <= 0) {
            return false;
        }

        BlockPos center = level.getHeightmapPos(Heightmap.Types.WORLD_SURFACE,
                new BlockPos(cpos.getMiddleBlockX(), 0, cpos.getMiddleBlockZ()));
        Holder<Biome> biome = level.getBiome(center);
        MobSpawnSettings settings = biome.value().getMobSettings();
        if (random.nextFloat() >= WildlifeRulesetBridge.creatureProbability(biome, settings)) {
            return true;
        }
        MobSpawnSettings.SpawnerData spawn = pickCreature(biome, settings, random);
        if (spawn == null) {
            return true;
        }

        Encounter encounter = rollEncounter(random);

        Mob founder = spawnMemberInChunk(level, cpos, spawn.type, random);
        if (founder == null) {
            return true; // no valid ground this visit; the chunk is still stamped, so it stays sparse
        }
        int placed = 1;
        BlockPos anchor = founder.blockPosition();

        if (encounter.withYoung() && placed < room
                && spawnMemberNear(level, cpos, spawn.type, anchor, random, true) != null) {
            placed++;
        }
        while (placed < Math.min(encounter.size(), room)
                && spawnMemberNear(level, cpos, spawn.type, anchor, random, false) != null) {
            placed++;
        }
        return true;
    }

    /**
     * The water analog of {@link #repopulate}: in a chunk whose surface is water, seed one clustered
     * {@code WATER_AMBIENT} shoal (3-6 of one biome-weighted species) and, on a further rare roll, a
     * small {@code WATER_CREATURE} pod. Both are clamped to their per-chunk budgets — the bound that
     * keeps no-despawn seeded mobs from accumulating. There is no water creature-probability in vanilla
     * biome data, so {@code chance} is the entire gate. Returns whether the pass ran (water chunk and
     * chance roll passed).
     */
    public static boolean repopulateWater(ServerLevel level, ChunkPos cpos, double chance) {
        RandomSource random = level.getRandom();
        if (random.nextDouble() >= chance) {
            return false;
        }

        int midX = cpos.getMiddleBlockX();
        int midZ = cpos.getMiddleBlockZ();
        int surfaceY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, midX, midZ);
        BlockPos surface = new BlockPos(midX, surfaceY - 1, midZ);
        if (!level.getFluidState(surface).is(FluidTags.WATER)) {
            return false; // not a water chunk
        }
        Holder<Biome> biome = level.getBiome(surface);
        MobSpawnSettings settings = biome.value().getMobSettings();

        int room = NewHavenCoreConfig.REPOP_TARGET_WATER_AMBIENT.get()
                - countCategory(level, cpos, MobCategory.WATER_AMBIENT);
        if (room > 0) {
            var picked = WildlifeRulesetBridge.mobs(biome, MobCategory.WATER_AMBIENT, settings).getRandom(random);
            if (picked.isPresent()) {
                spawnWaterCluster(level, cpos, picked.get().type,
                        Math.min(3 + random.nextInt(4), room), random);
            }
        }

        // Rare landmark encounter on top of the shoal: a dolphin pod, squid, whatever the OCEAN offers.
        // Oceans only: the WATER_CREATURE list in a river is otters, and seeding a no-despawn otter pod
        // in every few river chunks accumulates into otter rafts (the shoal above already gives rivers
        // their fish). This pod is for the sea's landmark animals, so gate it to ocean biomes.
        if (biome.is(BiomeTags.IS_OCEAN) && random.nextFloat() < 0.25f) {
            int creatureRoom = NewHavenCoreConfig.REPOP_TARGET_WATER_CREATURE.get()
                    - countCategory(level, cpos, MobCategory.WATER_CREATURE);
            if (creatureRoom > 0) {
                var picked = WildlifeRulesetBridge.mobs(biome, MobCategory.WATER_CREATURE, settings).getRandom(random);
                if (picked.isPresent()) {
                    EntityType<?> type = picked.get().type;
                    int pod = type == EntityType.DOLPHIN ? 2 + random.nextInt(2) : 1 + random.nextInt(2);
                    spawnWaterCluster(level, cpos, type, Math.min(pod, creatureRoom), random);
                }
            }
        }
        return true;
    }

    /** Founder anywhere valid in the chunk's water, the rest clustered within a few blocks of it. */
    private static int spawnWaterCluster(ServerLevel level, ChunkPos cpos, EntityType<?> type,
            int count, RandomSource random) {
        Mob founder = null;
        for (int attempt = 0; founder == null && attempt < 4; attempt++) {
            int x = cpos.getMinBlockX() + random.nextInt(16);
            int z = cpos.getMinBlockZ() + random.nextInt(16);
            founder = spawnWaterMemberAt(level, cpos, type, x, z);
        }
        if (founder == null) {
            return 0;
        }
        int placed = 1;
        BlockPos anchor = founder.blockPosition();
        while (placed < count) {
            Mob member = null;
            for (int attempt = 0; member == null && attempt < 6; attempt++) {
                int x = Mth.clamp(anchor.getX() + random.nextInt(7) - 3,
                        cpos.getMinBlockX(), cpos.getMaxBlockX());
                int z = Mth.clamp(anchor.getZ() + random.nextInt(7) - 3,
                        cpos.getMinBlockZ(), cpos.getMaxBlockZ());
                member = spawnWaterMemberAt(level, cpos, type, x, z);
            }
            if (member == null) {
                break;
            }
            placed++;
        }
        return placed;
    }

    /** Water-pass placement flow for one member, exposed for the integration GameTest. */
    public static boolean trySpawnWaterAt(ServerLevel level, ChunkPos cpos, EntityType<?> type, int x, int z) {
        return spawnWaterMemberAt(level, cpos, type, x, z) != null;
    }

    /**
     * Place one seeded water mob at (x,z), a few blocks down into the water column. Runs the same
     * registered spawn flow as the land path (placement type, obstruction, spawn rules, both NeoForge
     * hooks) — the vanilla surface-water rule constrains depth to the sea-level band for us. The one
     * difference from land is position finding: the {@code IN_WATER} placement type has no
     * {@code adjustSpawnPosition}, and the heightmap tops out at the air above the surface, so we step
     * into the column ourselves. Marks the mob {@code REPOP_SEEDED} (no natural despawn, still wild).
     */
    private static Mob spawnWaterMemberAt(ServerLevel level, ChunkPos cpos, EntityType<?> type, int x, int z) {
        RandomSource random = level.getRandom();
        BlockPos pos = getWaterSpawnPos(level, x, z, random);
        if (pos == null || !type.canSummon() || !SpawnPlacements.isSpawnPositionOk(type, level, pos)) {
            return null;
        }

        float width = type.getWidth();
        double spawnX = Mth.clamp(x, cpos.getMinBlockX() + width, cpos.getMinBlockX() + 16.0 - width);
        double spawnZ = Mth.clamp(z, cpos.getMinBlockZ() + width, cpos.getMinBlockZ() + 16.0 - width);
        BlockPos spawnPos = BlockPos.containing(spawnX, pos.getY(), spawnZ);
        if (!level.noCollision(type.getSpawnAABB(spawnX, pos.getY(), spawnZ))
                || !SpawnPlacements.checkSpawnRules(
                        type, level, MobSpawnType.CHUNK_GENERATION, spawnPos, random)) {
            return null;
        }

        Entity entity;
        try {
            entity = type.create(level);
        } catch (Exception exception) {
            LOGGER.warn("Failed to create water wildlife mob {}", EntityType.getKey(type), exception);
            return null;
        }
        if (!(entity instanceof Mob mob)) {
            return null;
        }

        mob.moveTo(spawnX, pos.getY(), spawnZ, random.nextFloat() * 360.0F, 0.0F);
        if (!EventHooks.checkSpawnPosition(mob, level, MobSpawnType.CHUNK_GENERATION)) {
            return null;
        }
        EventHooks.finalizeMobSpawn(
                mob, level, level.getCurrentDifficultyAt(mob.blockPosition()), MobSpawnType.CHUNK_GENERATION, null);
        mob.setData(NewHavenCoreAttachments.REPOP_SEEDED, true);
        level.addFreshEntityWithPassengers(mob);
        return mob;
    }

    /**
     * A spawn position 2-7 blocks down into the water column at (x,z), or null when the column's
     * surface isn't water (or is too shallow for the descent). The registered spawn rules then apply
     * their own depth band on top.
     */
    private static BlockPos getWaterSpawnPos(ServerLevel level, int x, int z, RandomSource random) {
        int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
        BlockPos surface = new BlockPos(x, top, z);
        if (!level.getFluidState(surface).is(FluidTags.WATER)) {
            return null;
        }
        int depth = 2 + random.nextInt(6);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, top, z);
        for (int i = 0; i < depth; i++) {
            if (!level.getFluidState(pos.move(Direction.DOWN)).is(FluidTags.WATER)) {
                pos.move(Direction.UP);
                break;
            }
        }
        return level.getFluidState(pos).is(FluidTags.WATER) ? pos.immutable() : null;
    }

    /** A rolled encounter: how many animals, and whether one of them is a young. */
    private record Encounter(int size, boolean withYoung) {}

    /**
     * Roll an encounter archetype from the configured weights: mostly a lone animal, sometimes a parent
     * with a single young, occasionally a small family of 2-3. Realistic-but-sparse and tunable; a young
     * only appears where the species supports it (an {@link AgeableMob}).
     */
    private static Encounter rollEncounter(RandomSource random) {
        int solo = NewHavenCoreConfig.REPOP_ARCHETYPE_SOLO_WEIGHT.get();
        int parent = NewHavenCoreConfig.REPOP_ARCHETYPE_PARENT_WEIGHT.get();
        int family = NewHavenCoreConfig.REPOP_ARCHETYPE_FAMILY_WEIGHT.get();
        int total = solo + parent + family;
        if (total <= 0) {
            return new Encounter(1, false);
        }
        int roll = random.nextInt(total);
        if (roll < solo) {
            return new Encounter(1, false);
        }
        if (roll < solo + parent) {
            return new Encounter(2, true); // one adult + one young
        }
        return new Encounter(2 + random.nextInt(2), false); // 2-3 adults
    }

    /**
     * Pick a biome {@code CREATURE}, biased away from farm livestock. Most vanilla biomes weight
     * cow/pig/sheep/chicken heavily, which would drown out the ~90 wilder fauna the pack ships; a rolled
     * farm animal is kept only with {@code farm_encounter_chance}, otherwise we re-roll toward the
     * biome's wilder residents (falling back to the last farm pick so a genuinely farm-only biome still
     * populates). Returns null only when the biome has no creature list.
     */
    private static MobSpawnSettings.SpawnerData pickCreature(Holder<Biome> biome, MobSpawnSettings settings,
                                                             RandomSource random) {
        var pool = WildlifeRulesetBridge.mobs(biome, MobCategory.CREATURE, settings);
        MobSpawnSettings.SpawnerData fallback = null;
        for (int i = 0; i < 6; i++) {
            var selected = pool.getRandom(random);
            if (selected.isEmpty()) {
                return fallback;
            }
            MobSpawnSettings.SpawnerData candidate = selected.get();
            if (!candidate.type.is(FARM_ANIMALS)
                    || random.nextFloat() < NewHavenCoreConfig.REPOP_FARM_ENCOUNTER_CHANCE.get()) {
                return candidate;
            }
            fallback = candidate;
        }
        return fallback;
    }

    /** Place the founding adult somewhere valid in the chunk (up to 4 tries). */
    private static Mob spawnMemberInChunk(ServerLevel level, ChunkPos cpos, EntityType<?> type, RandomSource random) {
        for (int attempt = 0; attempt < 4; attempt++) {
            int x = cpos.getMinBlockX() + random.nextInt(16);
            int z = cpos.getMinBlockZ() + random.nextInt(16);
            Mob mob = spawnMemberAt(level, cpos, type, x, z, false);
            if (mob != null) {
                return mob;
            }
        }
        return null;
    }

    /** Place one more member within a few blocks of {@code anchor}, kept inside the chunk (up to 6 tries). */
    private static Mob spawnMemberNear(ServerLevel level, ChunkPos cpos, EntityType<?> type,
            BlockPos anchor, RandomSource random, boolean young) {
        for (int attempt = 0; attempt < 6; attempt++) {
            int x = Mth.clamp(anchor.getX() + random.nextInt(7) - 3, cpos.getMinBlockX(), cpos.getMaxBlockX());
            int z = Mth.clamp(anchor.getZ() + random.nextInt(7) - 3, cpos.getMinBlockZ(), cpos.getMaxBlockZ());
            Mob mob = spawnMemberAt(level, cpos, type, x, z, young);
            if (mob != null) {
                return mob;
            }
        }
        return null;
    }

    /** Chunk-generation placement flow for one adult, exposed for the integration GameTest. */
    public static boolean trySpawnAt(ServerLevel level, ChunkPos cpos, EntityType<?> type, int x, int z) {
        return spawnMemberAt(level, cpos, type, x, z, false) != null;
    }

    /**
     * Place one encounter member at (x,z), optionally as a young. Runs the full registered spawn flow
     * (placement type, obstruction, spawn rules, both NeoForge hooks). Returns the spawned mob, or null
     * if the spot is rejected or the type cannot spawn here. A young becomes a baby only where the
     * species is an {@link AgeableMob}; every other member is forced to adult so the archetype reads
     * true (overriding finalizeMobSpawn's small random baby chance).
     */
    private static Mob spawnMemberAt(ServerLevel level, ChunkPos cpos, EntityType<?> type, int x, int z, boolean young) {
        RandomSource random = level.getRandom();
        BlockPos pos = getTopNonCollidingPos(level, type, x, z);
        if (!type.canSummon() || !SpawnPlacements.isSpawnPositionOk(type, level, pos)) {
            return null;
        }

        float width = type.getWidth();
        double spawnX = Mth.clamp(x, cpos.getMinBlockX() + width, cpos.getMinBlockX() + 16.0 - width);
        double spawnZ = Mth.clamp(z, cpos.getMinBlockZ() + width, cpos.getMinBlockZ() + 16.0 - width);
        BlockPos spawnPos = BlockPos.containing(spawnX, pos.getY(), spawnZ);
        if (!level.noCollision(type.getSpawnAABB(spawnX, pos.getY(), spawnZ))
                || !SpawnPlacements.checkSpawnRules(
                        type, level, MobSpawnType.CHUNK_GENERATION, spawnPos, random)) {
            return null;
        }

        Entity entity;
        try {
            entity = type.create(level);
        } catch (Exception exception) {
            LOGGER.warn("Failed to create wildlife recovery mob {}", EntityType.getKey(type), exception);
            return null;
        }
        if (!(entity instanceof Mob mob)) {
            return null;
        }

        mob.moveTo(spawnX, pos.getY(), spawnZ, random.nextFloat() * 360.0F, 0.0F);
        if (!EventHooks.checkSpawnPosition(mob, level, MobSpawnType.CHUNK_GENERATION)) {
            return null;
        }
        EventHooks.finalizeMobSpawn(
                mob, level, level.getCurrentDifficultyAt(mob.blockPosition()), MobSpawnType.CHUNK_GENERATION, null);
        if (mob instanceof AgeableMob ageable) {
            ageable.setAge(young ? -24000 : 0);
        }
        level.addFreshEntityWithPassengers(mob);
        return mob;
    }

    private static BlockPos getTopNonCollidingPos(ServerLevel level, EntityType<?> type, int x, int z) {
        int y = level.getHeight(SpawnPlacements.getHeightmapType(type), x, z);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, y, z);
        if (level.dimensionType().hasCeiling()) {
            do {
                pos.move(Direction.DOWN);
            } while (!level.getBlockState(pos).isAir());
            do {
                pos.move(Direction.DOWN);
            } while (level.getBlockState(pos).isAir() && pos.getY() > level.getMinBuildHeight());
        }
        return SpawnPlacements.getPlacementType(type).adjustSpawnPosition(level, pos.immutable());
    }

    /**
     * Discard the chunk's WILD members of a self-populating category beyond {@code cap}; owned animals
     * (tamed/named/leashed/…) are spared by {@link RepopCalibrationCommands#isWild}. A cap of 0 clears
     * the category outright. Idempotent — a chunk already at or under the cap is untouched. Returns the
     * number removed. {@code discard()} removes with no death/drops, matching natural despawn.
     */
    public static int thinWildToCap(ServerLevel level, ChunkPos cpos, MobCategory category, int cap) {
        List<Mob> wild = level.getEntitiesOfClass(Mob.class, chunkBox(level, cpos),
                m -> m.getType().getCategory() == category && RepopCalibrationCommands.isWild(m));
        if (wild.size() <= cap) {
            return 0;
        }
        int removed = 0;
        for (int i = cap; i < wild.size(); i++) {
            wild.get(i).discard();
            removed++;
        }
        return removed;
    }

    /** All land animals (CREATURE) in the chunk, regardless of owner — the census/report count. */
    public static int countLandCreatures(ServerLevel level, ChunkPos cpos) {
        return countCategory(level, cpos, MobCategory.CREATURE);
    }

    /** All mobs of one spawn category in the chunk, regardless of owner. */
    public static int countCategory(ServerLevel level, ChunkPos cpos, MobCategory category) {
        return level.getEntitiesOfClass(Mob.class, chunkBox(level, cpos),
                m -> m.getType().getCategory() == category).size();
    }

    /** Land animals a player plausibly owns, retained for op-only calibration reports. */
    public static int countOwnedCreatures(ServerLevel level, ChunkPos cpos) {
        return level.getEntitiesOfClass(Mob.class, chunkBox(level, cpos),
                m -> m.getType().getCategory() == MobCategory.CREATURE && !RepopCalibrationCommands.isWild(m)).size();
    }

    private static AABB chunkBox(ServerLevel level, ChunkPos cpos) {
        return new AABB(
                cpos.getMinBlockX(), level.getMinBuildHeight(), cpos.getMinBlockZ(),
                cpos.getMaxBlockX() + 1, level.getMaxBuildHeight(), cpos.getMaxBlockZ() + 1);
    }
}
