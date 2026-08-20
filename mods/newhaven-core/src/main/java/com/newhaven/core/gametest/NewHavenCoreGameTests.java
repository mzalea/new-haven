package com.newhaven.core.gametest;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.newhaven.core.CatchupEvents;
import com.newhaven.core.NaturalDeathEvents;
import com.newhaven.core.NewHavenCoreConfig;
import com.newhaven.core.NewHavenCoreMod;
import com.newhaven.core.RepopCalibrationCommands;
import com.newhaven.core.WildlifeRepopulation;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.loading.FMLPaths;
import net.minecraft.world.damagesource.DamageSources;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.animal.Cod;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.level.ChunkPos;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.GameType;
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
    public void densityCapCountsLandAnimalsOnly(GameTestHelper helper) {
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
     * The first-visit pass is clean-and-replace: on a chunk it fires, it clears the WILD land animals
     * and reseeds — but anything a player owns is spared. Chance 1.0 forces the fire. A wild cow must
     * be gone afterwards; a named cow must survive.
     */
    @GameTest(template = "arena")
    public void repopulateReplacesWildSparesOwned(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos here = new BlockPos(3, 2, 3);
        ChunkPos chunk = new ChunkPos(helper.absolutePos(here));

        Cow wild = addPlainCow(helper, here);
        Cow named = addPlainCow(helper, here);
        named.setCustomName(Component.literal("Bessie"));

        helper.assertTrue(WildlifeRepopulation.repopulate(level, chunk, 1.0),
                "chance 1.0 with no owned herd must fire the clean-and-replace pass");
        helper.assertTrue(wild.isRemoved(), "the wild cow must be cleared by the replace pass");
        helper.assertFalse(named.isRemoved(), "the named (owned) cow must be spared");
        helper.succeed();
    }

    /**
     * The owned-density cap protects a settled chunk: once it already holds target-many owned animals
     * (a herd/farm), the pass leaves it entirely alone — no wipe, no reseed — even at chance 1.0.
     */
    @GameTest(template = "arena")
    public void repopulateSkipsSettledChunk(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos here = new BlockPos(3, 2, 3);
        ChunkPos chunk = new ChunkPos(helper.absolutePos(here));

        // Enough owned animals to reach the cap (default target 4) — named makes them owned, not wild.
        Cow[] herd = new Cow[4];
        for (int i = 0; i < herd.length; i++) {
            herd[i] = addPlainCow(helper, here);
            herd[i].setCustomName(Component.literal("Herd" + i));
        }

        helper.assertFalse(WildlifeRepopulation.repopulate(level, chunk, 1.0),
                "a chunk already at the owned-animal cap must not fire");
        for (Cow cow : herd) {
            helper.assertFalse(cow.isRemoved(), "a settled herd must be left untouched");
        }
        helper.succeed();
    }

    /**
     * Passive-category thinning trims a self-populating category's WILD members down to the cap while
     * sparing owned ones — the mirror of the land clean-and-replace, for the water/ambient over-
     * population (otter rafts, fish shoals). Six wild cod plus one named cod share a chunk; thinning
     * that category to a cap of 2 must discard exactly four wild fish, leave two wild survivors, and
     * never touch the named (owned) one.
     */
    @GameTest(template = "arena")
    public void thinWildToCapTrimsExcessSparesOwned(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos here = new BlockPos(3, 2, 3);
        ChunkPos chunk = new ChunkPos(helper.absolutePos(here));
        MobCategory category = EntityType.COD.getCategory();

        List<Cod> wild = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            wild.add(addPlainCod(helper, here));
        }
        Cod named = addPlainCod(helper, here);
        named.setCustomName(Component.literal("Nemo")); // owned — excluded from the wild set entirely

        int removed = WildlifeRepopulation.thinWildToCap(level, chunk, category, 2);
        helper.assertValueEqual(removed, 4, "six wild cod thinned to a cap of 2 must discard exactly four");
        helper.assertFalse(named.isRemoved(), "a named fish is owned and must be spared by thinning");
        long survivingWild = wild.stream().filter(cod -> !cod.isRemoved()).count();
        helper.assertValueEqual((int) survivingWild, 2, "exactly cap-many wild fish may survive");
        helper.succeed();
    }

    /**
     * The event channel end to end from a player's keypress: a mock player runs /feedback and /ping
     * through the REAL command dispatcher, and each writes the expected typed envelope to events.jsonl.
     * This covers the one hop the pure {@code PackEventsTest} can't — the live command → outbox-file
     * write, including Brigadier registration, the player-only gate, and per-player attribution.
     */
    @GameTest(template = "arena")
    public void eventCommandsWriteTypedEnvelopesToOutbox(GameTestHelper helper) {
        // PackEvents is package-private, so its OUTBOX_FILE constant is duplicated here on purpose.
        Path outbox = FMLPaths.GAMEDIR.get().resolve("events.jsonl");
        try {
            Files.deleteIfExists(outbox); // this test owns the file; start from a clean slate
        } catch (IOException e) {
            helper.fail("could not reset the outbox: " + e.getMessage());
            return;
        }

        // makeMockServerPlayerInLevel is deprecated-for-removal but is the only helper that yields a
        // real ServerPlayer (needed for a player command source); fine on the pinned 21.1.235.
        @SuppressWarnings("removal")
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        CommandSourceStack source = player.createCommandSourceStack();
        Commands commands = helper.getLevel().getServer().getCommands();
        commands.performPrefixedCommand(source, "feedback the boat is too slow");
        commands.performPrefixedCommand(source, "ping dock 3");

        java.util.List<String> lines;
        try {
            lines = Files.readAllLines(outbox);
        } catch (IOException e) {
            helper.fail("outbox was not written: " + e.getMessage());
            return;
        }
        helper.assertTrue(lines.size() == 2, "two commands should write two lines, got " + lines.size());

        JsonObject fb = JsonParser.parseString(lines.get(0)).getAsJsonObject();
        helper.assertTrue("feedback".equals(fb.get("type").getAsString()),
                "first line must be a feedback event, got " + fb.get("type").getAsString());
        helper.assertTrue("the boat is too slow".equals(fb.get("payload").getAsJsonObject().get("text").getAsString()),
                "feedback text must round-trip through the envelope");
        helper.assertTrue(player.getGameProfile().getName().equals(fb.get("name").getAsString()),
                "feedback must be attributed to the player's name");
        helper.assertTrue(player.getUUID().toString().equals(fb.get("uuid").getAsString()),
                "feedback must carry the player's uuid");

        JsonObject pg = JsonParser.parseString(lines.get(1)).getAsJsonObject();
        helper.assertTrue("ping".equals(pg.get("type").getAsString()),
                "second line must be a ping event, got " + pg.get("type").getAsString());
        helper.assertTrue("dock 3".equals(pg.get("payload").getAsJsonObject().get("note").getAsString()),
                "ping note must round-trip through the envelope");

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
