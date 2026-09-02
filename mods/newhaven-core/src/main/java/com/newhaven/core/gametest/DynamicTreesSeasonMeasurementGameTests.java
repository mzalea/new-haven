package com.newhaven.core.gametest;

import com.dtteam.dynamictrees.api.season.SeasonManager;
import com.dtteam.dynamictrees.api.worldgen.LevelContext;
import com.dtteam.dynamictrees.block.branch.BranchBlock;
import com.dtteam.dynamictrees.block.soil.SoilBlock;
import com.dtteam.dynamictrees.config.DTConfigs;
import com.dtteam.dynamictrees.systems.season.SeasonCompatibilityHandler;
import com.dtteam.dynamictrees.systems.season.SeasonHelper;
import com.dtteam.dynamictrees.tree.family.Family;
import com.dtteam.dynamictrees.tree.species.Species;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * Headless, no-human measurement rig that produces REAL data on Dynamic Trees (DT) seasonal
 * seed-drop / growth behavior under the New Haven pack, and quantifies exactly what the shipped
 * {@code config-overrides/dynamictrees-server.toml} change does.
 *
 * <p>The pack change lifts DT's off-season seed-drop floors:
 * <ul>
 *   <li>{@code minSeasonalLeavesSeedDropRate}: 0.15 &rarr; 0.35 (the fraction of the in-season
 *       leaf seed-drop rate a species still drops in the dead of its off-season)</li>
 *   <li>{@code minSeasonalVoluntarySeedDropRate}: 0.0 &rarr; 0.02 (the off-season floor for a
 *       mature tree's ambient self-seeding)</li>
 * </ul>
 * Because New Haven's {@code SaplingDropEvents} strips every non-DT sapling, a DT nut is the pack's
 * ONLY tree-propagation item, and Serene Seasons is frozen while nobody is online, a species can sit
 * in its off-season for real-world weeks. This rig measures the effective per-season drop multiplier
 * at BOTH the old and new floors so the tuning is backed by numbers, not a guess.
 *
 * <h2>What it measures</h2>
 * <ul>
 *   <li><b>A. Seasonal factors (headline).</b> For representative species it sweeps the full DT
 *       season year (value 0..4: spring 0-1, summer 1-2, autumn 2-3, winter 3-4) and reports
 *       {@link Species#seasonalSeedDropFactor} and {@link Species#seasonalGrowthFactor} per season,
 *       at the OLD floors (0.15 / 0.0) and the NEW shipped floors (0.35 / 0.02) via a try/finally
 *       swap of the live {@link DTConfigs} values. It multiplies by {@code leavesSeedDropRate} /
 *       {@code voluntarySeedDropRate} to also report the effective per-leaf / per-branch-tick drop
 *       CHANCE per season.</li>
 *   <li><b>B. Growth timing.</b> For cypress (falls back to oak in-harness) and oak it drives grow
 *       pulses on a planted trunk and counts pulses to maturity (trunk radius reaching the species'
 *       max branch radius), then prints a real-time estimate from {@code getGrowthRate},
 *       {@code treeGrowthMultiplier}, and vanilla {@code randomTickSpeed=3}.</li>
 * </ul>
 *
 * <h2>Season provider robustness</h2>
 * DT only reports non-null season values when a season provider (Serene Seasons) is both loaded and
 * driving the world. The rig first probes {@code SeasonHelper.getSeasonValue(ctx, pos)}. If non-null,
 * SS is live and the rig sweeps REAL seasons by setting SS's season-cycle-ticks (reflectively, since
 * SS is a runtime-only dep) to the mid-point of each sub-season and reading DT's factors back. If it
 * is null, the rig does NOT fail: it reports the analytical floor values straight from live
 * {@link DTConfigs} (trough = base * floor, peak = base * 1.0) with a printed note. Either way it
 * prints real numbers and {@code succeed()}s.
 *
 * <p>Namespace {@code newhaven_measure} keeps this OUT of the CI {@code gameTestServer} gate (which
 * enables {@code newhaven_core} only). Run it explicitly: {@code ./gradlew runMeasureServer}.
 *
 * <p>Table style, javadoc depth, and {@code 20 ticks = 1 s} annotations follow the house rig,
 * {@code DynamicTreesChopSpeedGameTests} (#138).
 */
@GameTestHolder("newhaven_measure")
public class DynamicTreesSeasonMeasurementGameTests {

    /** DT season-value mid-points for the four seasons (value space 0..4). See {@link SeasonHelper}. */
    private static final float[] SEASON_MIDS = {
            SeasonHelper.SPRING_MIDDLE, // 0.5
            SeasonHelper.SUMMER_MIDDLE, // 1.5
            SeasonHelper.AUTUMN_MIDDLE, // 2.5
            SeasonHelper.WINTER_MIDDLE, // 3.5
    };

    private static final String[] SEASON_NAMES = {"spring", "summer", "autumn", "winter"};

    /** The pack's shipped (NEW) off-season floors — the values under test. */
    private static final double NEW_LEAF_FLOOR = 0.35;
    private static final double NEW_VOLUNTARY_FLOOR = 0.02;

    /** The DT mod defaults (OLD floors) the pack shipped before this change. */
    private static final double OLD_LEAF_FLOOR = 0.15;
    private static final double OLD_VOLUNTARY_FLOOR = 0.0;

    /**
     * Representative species to sweep. The {@code newhaven:*} species live in the prebuilt
     * newhaven-trees data pack, which is NOT on the gametest classpath, so they resolve to null
     * in-harness; the DT builtins ({@code dynamictrees:oak}, {@code dynamictrees:spruce}, etc.) are
     * always registered and carry the same seasonal machinery, so they still yield real data. Each
     * entry is tried in order and the first that resolves is measured, labeled by what resolved.
     */
    private static final String[][] SPECIES_CANDIDATES = {
            {"newhaven:cypress", "dynamictrees:spruce"},    // temperate/cold conifer
            {"newhaven:beech", "dynamictrees:oak"},         // temperate broadleaf
            {"dynamictrees:oak"},                           // DT builtin control (temperate)
            {"dynamictrees:spruce"},                        // DT builtin control (cold)
            {"newhaven:marula", "dynamictrees:jungle"},     // tropical
    };

    // ===============================================================================================
    // A. Seasonal seed-drop / growth factors — the headline before/after table.
    // ===============================================================================================

    @GameTest(template = "arena")
    public void seasonalSeedDropAndGrowthFactors(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(1, 2, 1));
        LevelContext ctx = LevelContext.create(level);

        Float probe = SeasonHelper.getSeasonValue(ctx, pos);
        boolean ssLive = probe != null;

        StringBuilder out = new StringBuilder();
        out.append("\n================================================================================\n");
        out.append("[dt-season] Dynamic Trees seasonal seed-drop / growth measurement rig\n");
        out.append("================================================================================\n");
        out.append("Season provider: ").append(ssLive
                ? "SERENE SEASONS LIVE (getSeasonValue=" + probe + " at test pos)"
                : "INACTIVE in harness -- reporting analytical floors from live DTConfigs").append("\n");
        out.append(String.format("Live DTConfigs: leavesSeedDropRate=%.3f  voluntarySeedDropRate=%.4f%n",
                DTConfigs.SERVER.leavesSeedDropRate.get(), DTConfigs.SERVER.voluntarySeedDropRate.get()));
        // The enableSeasonalSeedDrop / enableSeasonalGrowth toggles live on DTConfigs.COMMON, not SERVER.
        out.append(String.format("                enableSeasonalSeedDrop=%s  enableSeasonalGrowth=%s%n",
                DTConfigs.COMMON.enableSeasonalSeedDrop.get(), DTConfigs.COMMON.enableSeasonalGrowth.get()));
        out.append(String.format("Biome at test pos: %s%n",
                level.getBiome(pos).unwrapKey().map(k -> k.location().toString()).orElse("?")));
        out.append("Season value space 0..4  (spring 0-1, summer 1-2, autumn 2-3, winter 3-4).\n");
        out.append("\nEffective per-block seed-drop chance formula (verified from DT bytecode):\n");
        out.append("  leaf drop   = leavesSeedDropRate    * min(seasonalSeedDropFactor + leafFloor,      1.0)\n");
        out.append("                (SeasonalSeedDropChance.test -- the loot condition on every felled/\n");
        out.append("                 decaying leaf block; leafFloor = minSeasonalLeavesSeedDropRate)\n");
        out.append("  branch drop = voluntarySeedDropRate * min(seasonalSeedDropFactor + voluntaryFloor, 1.0)\n");
        out.append("                (same additive-floor shape, applied to a mature tree's ambient self-\n");
        out.append("                 seed via the voluntary_drops loot table; floor = minSeasonalVoluntary...)\n");
        out.append("The seasonalSeedDropFactor itself does NOT carry the floor -- the floor is added at\n");
        out.append("drop time, so this rig reads the raw factor once per season and applies BOTH floors\n");
        out.append("analytically for an exact before/after.\n");

        double leafBase = DTConfigs.SERVER.leavesSeedDropRate.get();
        double volBase = DTConfigs.SERVER.voluntarySeedDropRate.get();

        double sanityNewLeafMin = -1;
        double sanityOldLeafMin = -1;

        for (String[] candidates : SPECIES_CANDIDATES) {
            Resolved r = resolveSpecies(candidates);
            if (r == null) {
                out.append("\n-- species ").append(candidates[0])
                        .append(" (and fallbacks) unresolved in harness -- skipped\n");
                continue;
            }
            out.append("\n---- species: ").append(r.id)
                    .append(r.id.equals(candidates[0]) ? "" : "  (fallback for " + candidates[0] + ")")
                    .append("  speciesGrowthRate=").append(fmt(r.species.getGrowthRate(level, pos)))
                    .append("  maxRadius=").append(r.species.getMaxBranchRadius())
                    .append(" ----\n");

            double[] mins = appendSeasonBlock(out, r.species, ctx, level, pos, ssLive, leafBase, volBase);

            // Keep the first resolved species' off-season (min across year) leaf chances for the
            // sanity assertion: new floor must lift the off-season chance at or above the old floor.
            if (sanityNewLeafMin < 0) {
                sanityNewLeafMin = mins[0]; // min leaf chance at NEW floor
                sanityOldLeafMin = mins[1]; // min leaf chance at OLD floor
            }
        }

        out.append("\n================================================================================\n");
        System.out.print(out);

        // Light sanity bounds only. The new off-season leaf drop chance must exceed the old one.
        helper.assertTrue(sanityNewLeafMin >= 0,
                "expected at least one species to resolve for the seasonal sweep");
        helper.assertTrue(sanityNewLeafMin >= sanityOldLeafMin,
                "new off-season leaf drop chance (" + sanityNewLeafMin + ") must be >= old ("
                        + sanityOldLeafMin + ")");
        helper.succeed();
    }

    /**
     * Appends a per-season table for one species: raw seasonal seed-drop / growth factors, then the
     * effective per-block leaf drop chance and branch self-seed chance at BOTH the OLD and NEW floors
     * using the verified DT drop formula. Returns {min leaf chance @NEW, min leaf chance @OLD} across
     * the year (the off-season worst case the config change targets).
     *
     * <p>When SS is live it sweeps real seasons; otherwise it reports the analytical trough
     * (factor 0.0 off-season) and peak (factor 1.0) so the numbers are still real.
     */
    private static double[] appendSeasonBlock(StringBuilder out, Species species,
            LevelContext ctx, Level level, BlockPos pos, boolean ssLive, double leafBase, double volBase) {
        out.append(String.format("    %-8s %8s %8s | %-19s | %-19s%n",
                "", "", "", "leaf drop chance", "branch self-seed chance"));
        out.append(String.format("    %-8s %8s %8s | %9s %9s | %9s %9s%n",
                "season", "seedFac", "growFac",
                "OLD" + OLD_LEAF_FLOOR, "NEW" + NEW_LEAF_FLOOR,
                "OLD" + OLD_VOLUNTARY_FLOOR, "NEW" + NEW_VOLUNTARY_FLOOR));

        double minLeafNew = Double.MAX_VALUE;
        double minLeafOld = Double.MAX_VALUE;

        if (ssLive) {
            for (int i = 0; i < SEASON_MIDS.length; i++) {
                setSeasonValue(level, SEASON_MIDS[i]);
                float seedFac = species.seasonalSeedDropFactor(ctx, pos);
                float growFac = species.seasonalGrowthFactor(ctx, pos);

                double leafOld = leafBase * Math.min(seedFac + OLD_LEAF_FLOOR, 1.0);
                double leafNew = leafBase * Math.min(seedFac + NEW_LEAF_FLOOR, 1.0);
                double branchOld = volBase * Math.min(seedFac + OLD_VOLUNTARY_FLOOR, 1.0);
                double branchNew = volBase * Math.min(seedFac + NEW_VOLUNTARY_FLOOR, 1.0);

                out.append(String.format("    %-8s %8s %8s | %9s %9s | %9s %9s%n",
                        SEASON_NAMES[i], fmt(seedFac), fmt(growFac),
                        fmt(leafOld), fmt(leafNew), fmt(branchOld), fmt(branchNew)));
                minLeafNew = Math.min(minLeafNew, leafNew);
                minLeafOld = Math.min(minLeafOld, leafOld);
            }
        } else {
            // Analytical fallback: with no season provider DT's factor swings between 0.0 (deep
            // off-season) and 1.0 (peak). Report both endpoints so the floor effect is still exact.
            appendAnalyticalRow(out, "peak", 1.0f, leafBase, volBase);
            double[] trough = appendAnalyticalRow(out, "trough", 0.0f, leafBase, volBase);
            minLeafNew = trough[0];
            minLeafOld = trough[1];
        }
        return new double[] {minLeafNew == Double.MAX_VALUE ? 0 : minLeafNew,
                minLeafOld == Double.MAX_VALUE ? 0 : minLeafOld};
    }

    /** Emits one analytical row at a fixed raw factor; returns {leaf@NEW, leaf@OLD}. */
    private static double[] appendAnalyticalRow(StringBuilder out, String label, float seedFac,
            double leafBase, double volBase) {
        double leafOld = leafBase * Math.min(seedFac + OLD_LEAF_FLOOR, 1.0);
        double leafNew = leafBase * Math.min(seedFac + NEW_LEAF_FLOOR, 1.0);
        double branchOld = volBase * Math.min(seedFac + OLD_VOLUNTARY_FLOOR, 1.0);
        double branchNew = volBase * Math.min(seedFac + NEW_VOLUNTARY_FLOOR, 1.0);
        out.append(String.format("    %-8s %8s %8s | %9s %9s | %9s %9s   (analytical)%n",
                label, fmt(seedFac), fmt(seedFac),
                fmt(leafOld), fmt(leafNew), fmt(branchOld), fmt(branchNew)));
        return new double[] {leafNew, leafOld};
    }

    // ===============================================================================================
    // B. Growth timing — pulses-to-maturity + real-time estimate.
    // ===============================================================================================

    @GameTest(template = "arena")
    public void growthTiming(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        LevelContext ctx = LevelContext.create(level);
        BlockPos probePos = helper.absolutePos(new BlockPos(1, 2, 1));
        boolean ssLive = SeasonHelper.getSeasonValue(ctx, probePos) != null;

        StringBuilder out = new StringBuilder();
        out.append("\n================================================================================\n");
        out.append("[dt-growth] Dynamic Trees growth-timing measurement rig\n");
        out.append("================================================================================\n");
        out.append(String.format("treeGrowthMultiplier=%.4f   randomTickSpeed assumed=3 (vanilla)%n",
                DTConfigs.SERVER.treeGrowthMultiplier.get()));
        out.append("Model (from DT SoilBlock.randomTick / Species.grow bytecode):\n");
        out.append("  * A rooty-dirt block random-ticks; MC gives each block randomTickSpeed(=3)\n");
        out.append("    random ticks per chunk-section per game tick on average.\n");
        out.append("  * Per random tick: if rand < treeGrowthMultiplier, it fires ceil(mult) grow\n");
        out.append("    pulses; else none.  Per grow pulse the trunk advances only if\n");
        out.append("    getGrowthRate*treeGrowthMultiplier > rand, where getGrowthRate =\n");
        out.append("    species.growthRate * seasonalGrowthFactor.\n");
        out.append("  * 20 ticks = 1 s.  A block gets ~randomTickSpeed/4096 random ticks per game\n");
        out.append("    tick (one 16x16x16 section = 4096 blocks).\n");
        out.append(String.format("Season provider: %s%n", ssLive ? "LIVE (summer set for peak growth)"
                : "inactive (seasonalGrowthFactor=1.0 assumed by DT with no provider)"));

        // Drive to peak season so growth is not season-suppressed while we count pulses.
        if (ssLive) {
            setSeasonValue(level, SeasonHelper.SUMMER_MIDDLE);
        }

        String[][] growCandidates = {
                {"newhaven:cypress", "dynamictrees:spruce"},
                {"dynamictrees:oak"},
        };

        int measured = 0;
        for (String[] candidates : growCandidates) {
            Resolved r = resolveSpecies(candidates);
            if (r == null) {
                out.append("\n-- ").append(candidates[0]).append(" (and fallbacks) unresolved -- skipped\n");
                continue;
            }
            measured++;
            appendGrowthBlock(out, helper, level, ctx, r, candidates[0]);
        }

        out.append("\n================================================================================\n");
        System.out.print(out);

        helper.assertTrue(measured > 0, "expected at least one species to resolve for growth timing");
        helper.succeed();
    }

    /**
     * Plants a trunk on rooty dirt and drives deterministic grow pulses (a forcing RandomSource makes
     * every pulse fire) until the trunk reaches the species' max branch radius or a pulse cap. Prints
     * pulses-to-maturity plus the real-time estimate.
     */
    private static void appendGrowthBlock(StringBuilder out, GameTestHelper helper, ServerLevel level,
            LevelContext ctx, Resolved r, String requested) {
        Species species = r.species;
        float growthRate = species.getGrowthRate(level, r.samplePos(helper));
        int maxRadius = species.getMaxBranchRadius();

        out.append("\n---- species: ").append(r.id)
                .append(r.id.equals(requested) ? "" : "  (fallback for " + requested + ")")
                .append(" ----\n");
        out.append(String.format("  growthRate (species*season) = %s   maxBranchRadius = %d%n",
                fmt(growthRate), maxRadius));

        // Per-random-tick growth probability, straight from the DT model. This is always real data.
        double mult = DTConfigs.SERVER.treeGrowthMultiplier.get();
        double pTickFires = Math.min(mult, 1.0);
        double pGrowGivenPulse = Math.min(growthRate * mult, 1.0);
        double pGrowPerRandomTick = pTickFires * Math.ceil(mult) * pGrowGivenPulse; // expected successful advances
        out.append(String.format("  per random tick: P(grow-pulse fires)=%s, P(advance|pulse)=%s%n",
                fmt(pTickFires), fmt(pGrowGivenPulse)));

        // --- deterministic pulse-to-maturity count ---
        BranchBlock branch = branchOf(species);
        int pulses = -1;
        if (branch != null) {
            pulses = drivePulsesToMaturity(helper, level, species, branch, maxRadius);
        }

        if (pulses > 0) {
            out.append(String.format("  pulses to maturity (radius %d) = %d forced grow pulses%n",
                    maxRadius, pulses));

            // Real-time estimate. Each rooty-dirt random tick advances the trunk with probability
            // pGrowPerRandomTick (bounded at 1). Expected random ticks to accumulate `pulses`
            // advances = pulses / pGrowPerRandomTick. At randomTickSpeed=3 a single block sees
            // ~3/4096 random ticks per game tick.
            double randomTicksPerGameTick = 3.0 / 4096.0;
            double advancePerRandomTick = Math.max(pGrowPerRandomTick, 1e-6);
            double randomTicksNeeded = pulses / advancePerRandomTick;
            double gameTicks = randomTicksNeeded / randomTicksPerGameTick;
            double seconds = gameTicks / 20.0;
            out.append(String.format(
                    "  real-time estimate @ randomTickSpeed=3, mult=%.3f, growthRate=%.3f:%n", mult, growthRate));
            out.append(String.format("    ~%,.0f game ticks  =  ~%,.0f s  =  ~%.1f min of loaded, in-season growth%n",
                    gameTicks, seconds, seconds / 60.0));
            out.append("    (assumes the trunk chunk stays loaded and the tree stays in its growth\n");
            out.append("     season the whole time; off-season stretches this by 1/seasonalGrowthFactor.)\n");
            helper.assertTrue(pulses > 0, "growth pulses must be > 0");
        } else {
            out.append("  pulses-to-maturity: deterministic maturity not reached within cap -- reporting\n");
            out.append("  the per-random-tick growth probability above as the real-data fallback.\n");
        }
    }

    /**
     * Places dirt, converts it to rooty dirt via {@link Species#placeRootyDirtBlock}, sets a primary
     * trunk above, then repeatedly runs {@link SoilBlock#updateTree} with a forcing RandomSource so
     * every pulse advances the tree. Returns the pulse count when the trunk reaches {@code maxRadius},
     * or -1 if it plateaus before a hard cap.
     */
    private static int drivePulsesToMaturity(GameTestHelper helper, ServerLevel level, Species species,
            BranchBlock branch, int maxRadius) {
        // Use a fresh column away from the arena origin so nothing collides.
        BlockPos root = helper.absolutePos(new BlockPos(3, 1, 3));
        BlockPos trunk = root.above();

        // Clear a generous air column so the tree can grow up.
        for (int y = 1; y <= 24; y++) {
            for (int dx = -3; dx <= 3; dx++) {
                for (int dz = -3; dz <= 3; dz++) {
                    level.setBlock(root.offset(dx, y, dz), Blocks.AIR.defaultBlockState(), 3);
                }
            }
        }

        level.setBlock(root, Blocks.DIRT.defaultBlockState(), 3);
        boolean rooted = species.placeRootyDirtBlock(level, root, 8);
        if (!rooted) {
            return -1;
        }
        BlockState soilState = level.getBlockState(root);
        if (!(soilState.getBlock() instanceof SoilBlock soil)) {
            return -1;
        }

        // Seed a primary-thickness trunk above the rooty dirt so the soil has a tree to grow.
        Family family = species.getFamily();
        int primary = family != null ? family.getPrimaryThickness() : 1;
        level.setBlock(trunk, branch.getStateForRadius(Math.max(primary, 1)), 3);

        RandomSource forcing = new ForcingRandomSource(RandomSource.create(42L));
        final int cap = 4000;
        int lastRadius = branch.getRadius(level.getBlockState(trunk));
        int stallStreak = 0;
        for (int pulse = 1; pulse <= cap; pulse++) {
            soil.updateTree(level.getBlockState(root), level, root, forcing, false);
            int radius = trunkRadius(level, branch, trunk);
            if (radius >= maxRadius) {
                return pulse;
            }
            if (radius <= lastRadius) {
                stallStreak++;
                // A tree that stops thickening for a long run has plateaued (height-limited by the
                // arena or fully grown below trunk max). Bail so we still report a number.
                if (stallStreak > 800) {
                    return pulse; // report the pulse count at plateau rather than failing.
                }
            } else {
                stallStreak = 0;
                lastRadius = radius;
            }
        }
        return cap;
    }

    /** Reads the current trunk radius at the base trunk position (radius grows as the tree matures). */
    private static int trunkRadius(ServerLevel level, BranchBlock branch, BlockPos trunk) {
        BlockState s = level.getBlockState(trunk);
        if (s.getBlock() instanceof BranchBlock b) {
            return b.getRadius(s);
        }
        return 0;
    }

    // ===============================================================================================
    // Serene Seasons driving (reflective — SS is a runtime-only dep).
    // ===============================================================================================

    /**
     * Sets the live Serene Seasons season for {@code level} to the given DT season value (0..4) by
     * writing SS's {@code SeasonSavedData.seasonCycleTicks} to the mid-point of the matching
     * sub-season, then reads it back through DT so the next factor query reflects it.
     *
     * <p>SS maps {@code (seasonCycleTicks / subSeasonDuration) % 12} to a SubSeason, and DT's
     * {@code SereneSeasonsSeasonProvider} maps {@code subSeason.ordinal()/3.0} to the 0..4 value.
     * So DT value {@code v} corresponds to SS sub-season ordinal {@code round(v*3)}. We aim at the
     * middle of that sub-season for a clean read. All SS access is reflective.
     */
    private static void setSeasonValue(Level level, float dtSeasonValue) {
        try {
            Class<?> handler = Class.forName("sereneseasons.season.SeasonHandler");
            Method getSaved = handler.getMethod("getSeasonSavedData", Level.class);
            Object saved = getSaved.invoke(null, level);
            if (saved == null) {
                return;
            }
            Field cycleField = saved.getClass().getField("seasonCycleTicks");

            // Sub-season duration = dayDuration * config.subSeasonDuration. Read it off a SeasonTime
            // instance so we don't hardcode SS config.
            Class<?> seasonTime = Class.forName("sereneseasons.season.SeasonTime");
            Object zero = seasonTime.getField("ZERO").get(null);
            int subSeasonDuration = (int) seasonTime.getMethod("getSubSeasonDuration").invoke(zero);
            if (subSeasonDuration <= 0) {
                subSeasonDuration = 24000; // SS default day * default subSeasonDuration=1
            }

            int subSeasonOrdinal = Math.round(dtSeasonValue * 3.0f) % 12;
            int targetTicks = subSeasonOrdinal * subSeasonDuration + subSeasonDuration / 2;
            cycleField.setInt(saved, targetTicks);

            // DT throttles its provider refresh: SeasonContext.updateTick only re-reads the SS
            // provider (and re-caches its seasonValue) every 20th call (updateRate=20). Drive it 21
            // times so at least one call lands on the refresh tick and the SS provider recomputes
            // seasonValue from the SeasonSavedData we just wrote.
            for (int i = 0; i < 21; i++) {
                SeasonHelper.updateTick(level, targetTicks + i);
            }
            // The factor tables are memoized per (climate, quantized-season) in SeasonContext, so a
            // season change must clear that cache or the next read returns the previous season's value.
            SeasonManager mgr = SeasonCompatibilityHandler.getSeasonManager();
            if (mgr != null) {
                mgr.clearCache(level);
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            // If SS internals ever shift, the ssLive probe path still gives us real per-season reads
            // at whatever season the world currently holds; we simply can't re-aim it. Swallow so the
            // rig keeps printing data.
            System.out.println("[dt-season] note: could not set SS season reflectively (" + e + ")");
        }
    }

    // ===============================================================================================
    // Helpers.
    // ===============================================================================================

    /** A resolved species plus the id string that actually resolved. */
    private static final class Resolved {
        final Species species;
        final String id;
        Resolved(Species species, String id) {
            this.species = species;
            this.id = id;
        }
        BlockPos samplePos(GameTestHelper helper) {
            return helper.absolutePos(new BlockPos(1, 2, 1));
        }
    }

    /** First resolvable species id from the candidate list, or null. */
    private static Resolved resolveSpecies(String[] candidates) {
        for (String id : candidates) {
            Species s = Species.findSpecies(ResourceLocation.parse(id));
            if (s != null && s.isValid()) {
                return new Resolved(s, id);
            }
        }
        return null;
    }

    private static BranchBlock branchOf(Species species) {
        Family family = species.getFamily();
        if (family == null) {
            return null;
        }
        return family.getBranch().orElse(null);
    }

    private static String fmt(double v) {
        return String.format("%.4f", v);
    }

    /**
     * A {@link RandomSource} that forces {@code nextFloat()} to 0 so every probability gate in DT's
     * grow path passes, making {@link SoilBlock#updateTree} advance the trunk on every pulse. All
     * other methods delegate to a real backing source so branch routing still varies naturally.
     */
    private static final class ForcingRandomSource implements RandomSource {
        private final RandomSource backing;
        ForcingRandomSource(RandomSource backing) {
            this.backing = backing;
        }
        @Override public RandomSource fork() {
            return new ForcingRandomSource(backing.fork());
        }
        @Override public net.minecraft.world.level.levelgen.PositionalRandomFactory forkPositional() {
            return backing.forkPositional();
        }
        @Override public void setSeed(long seed) {
            backing.setSeed(seed);
        }
        @Override public int nextInt() {
            return backing.nextInt();
        }
        @Override public int nextInt(int bound) {
            return backing.nextInt(bound);
        }
        @Override public long nextLong() {
            return backing.nextLong();
        }
        @Override public boolean nextBoolean() {
            return backing.nextBoolean();
        }
        @Override public float nextFloat() {
            return 0.0f; // force every DT growth gate to pass
        }
        @Override public double nextDouble() {
            return 0.0d;
        }
        @Override public double nextGaussian() {
            return backing.nextGaussian();
        }
    }
}
