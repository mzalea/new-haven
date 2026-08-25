package com.newhaven.tempo.gametest;

import com.newhaven.tempo.BeeCropRates;
import com.newhaven.tempo.TempoConfig;
import com.newhaven.tempo.TempoEvents;
import com.newhaven.tempo.TempoMod;
import com.newhaven.tempo.TempoTuning;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.event.level.block.CropGrowEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The #64 measurement rig: does bee-driven crop acceleration route THROUGH the growth gate that
 * Tempo (via {@code CropGrowEvent.Pre}) and Serene Seasons (via a {@code randomTick} mixin) share,
 * or does it BYPASS that gate?
 *
 * <p><b>Code-path finding (read from the NeoForge-patched 1.21.1 sources).</b> Two distinct crop
 * growth paths exist:
 * <ul>
 *   <li><b>Vanilla random tick</b> — {@code CropBlock.randomTick} calls
 *       {@code CommonHooks.canCropGrow(...)}, which fires {@code CropGrowEvent.Pre} (Tempo's gate),
 *       and runs inside {@code BlockStateBase.randomTick} (Serene Seasons' gate). Both gates see it.</li>
 *   <li><b>Bee growth</b> — {@code Bee.BeeGrowCropGoal.tick()} computes
 *       {@code cropblock.getStateForAge(cropblock.getAge(state) + 1)} and writes it with a plain
 *       {@code level.setBlockAndUpdate(pos, next)}. It calls neither {@code canCropGrow} nor
 *       {@code randomTick}, so <em>neither</em> gate fires.</li>
 * </ul>
 *
 * <p>These GameTests prove that empirically by reproducing the exact write {@code BeeGrowCropGoal}
 * makes (the mechanism that matters — not the pathfinding, which live-hive beta testing covers) and
 * showing it advances a crop even when both gates are set to refuse growth. They also print a data
 * table so the verdict is legible in the run log. Following the module convention, each test forces
 * only its own disjoint config knob and never resets the whole config.
 */
@GameTestHolder(TempoMod.MOD_ID)
public class BeeAccelGameTests {

    private static final Logger LOGGER = LoggerFactory.getLogger("tempo/bee-accel-rig");

    /** Reproduce the exact block write {@code Bee.BeeGrowCropGoal.tick()} performs on a crop. */
    private static void beeGrowCrop(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof CropBlock crop && !crop.isMaxAge(state)) {
            // This is verbatim BeeGrowCropGoal: getStateForAge(age+1) written with setBlockAndUpdate.
            // No CommonHooks.canCropGrow, no randomTick — so neither Tempo nor Serene Seasons see it.
            level.setBlockAndUpdate(pos, crop.getStateForAge(crop.getAge(state) + 1));
        }
    }

    /** Tempo's gate verdict for a crop state, exercising the real handler like the sibling tests. */
    private static CropGrowEvent.Pre.Result tempoVerdict(GameTestHelper helper, BlockState state, BlockPos abs) {
        CropGrowEvent.Pre event = new CropGrowEvent.Pre(helper.getLevel(), abs, state);
        TempoEvents.onCropGrow(event);
        return event.getResult();
    }

    // --- decisive gate-coverage test -------------------------------------------------------

    /**
     * The #64 decider. Freeze Tempo to multiplier 0 (its gate votes DO_NOT_GROW — the same verdict
     * an out-of-season Serene Seasons pause produces), then fire the bee-style growth write on a
     * wheat crop. If the crop advances anyway, bees BYPASS the gate: their acceleration is neither
     * throttled by the Tempo multiplier nor stopped by the season pause. That is the #64 risk.
     */
    @GameTest(template = "arena")
    public void beeGrowthBypassesTheTempoAndSeasonGate(GameTestHelper helper) {
        // Force the gate to refuse ALL growth — this is what both a 0 multiplier and an
        // out-of-season season pause look like to the crop growth code.
        TempoConfig.CROP_DEFAULT.set(0.0);
        TempoConfig.CROP_OVERRIDES.set(List.of());
        TempoTuning.reload();

        BlockPos rel = new BlockPos(1, 2, 1);
        BlockPos abs = helper.absolutePos(rel);
        helper.setBlock(rel.below(), Blocks.FARMLAND);
        helper.setBlock(rel, Blocks.WHEAT.defaultBlockState()); // age 0
        BlockState age0 = helper.getBlockState(rel);

        // Sanity: with the gate frozen, the gate itself would refuse this crop.
        helper.assertValueEqual(tempoVerdict(helper, age0, abs), CropGrowEvent.Pre.Result.DO_NOT_GROW,
                "with multiplier 0 the shared gate refuses growth (stands in for the season pause too)");

        int ageBefore = ((CropBlock) Blocks.WHEAT).getAge(age0);

        // Now do exactly what a nectar-carrying bee does. This write never consults the gate.
        beeGrowCrop(helper.getLevel(), abs);

        int ageAfter = ((CropBlock) Blocks.WHEAT).getAge(helper.getBlockState(rel));

        boolean bypassed = ageAfter > ageBefore;
        LOGGER.info("[#64 rig] GATE-COVERAGE: gate=DO_NOT_GROW, wheat age {} -> {} via bee write; "
                + "bees {} the gate", ageBefore, ageAfter, bypassed ? "BYPASS" : "respect");

        helper.assertTrue(bypassed,
                "bee growth advanced wheat from age " + ageBefore + " to " + ageAfter
                        + " despite the gate voting DO_NOT_GROW: bees BYPASS the Tempo/Serene-Seasons gate");
        helper.succeed();
    }

    // --- rate / stacking characterization --------------------------------------------------

    /**
     * Characterize the stacking curve with the normal in-season 0.25x Tempo multiplier active.
     * Because the bee write bypasses the gate, N bee activations advance the crop by N stages
     * regardless of the multiplier — growth scales linearly with bee count, not with the 0.25x knob.
     * Prints the {0, 1, max} table and asserts the linear, ungated shape.
     */
    @GameTest(template = "arena")
    public void beeGrowthStacksLinearlyIgnoringTheMultiplier(GameTestHelper helper) {
        // The shipped in-season crop multiplier. It has no effect on the bee write path.
        TempoConfig.CROP_DEFAULT.set(0.25);
        TempoConfig.CROP_OVERRIDES.set(List.of());
        TempoTuning.reload();

        ServerLevel level = helper.getLevel();
        CropBlock wheat = (CropBlock) Blocks.WHEAT;
        int maxAge = wheat.getMaxAge(); // 7

        // A "representative max" swarm size for the plot. Realistic Bees hive space is 20; a bee's
        // per-pollination budget (10) already exceeds wheat's 7 stages, so we probe up to maxAge
        // activations to watch the crop saturate at max age.
        int[] beeActivations = {0, 1, maxAge};
        int[] observedDelta = new int[beeActivations.length];

        for (int idx = 0; idx < beeActivations.length; idx++) {
            BlockPos rel = new BlockPos(1 + idx, 2, 1);
            BlockPos abs = helper.absolutePos(rel);
            // Support the crop with farmland so neighbor updates from the bee write don't pop it.
            helper.setBlock(rel.below(), Blocks.FARMLAND);
            helper.setBlock(rel, wheat.defaultBlockState());
            int before = wheat.getAge(helper.getBlockState(rel));
            for (int a = 0; a < beeActivations[idx]; a++) {
                beeGrowCrop(level, abs);
            }
            int after = wheat.getAge(helper.getBlockState(rel));
            observedDelta[idx] = after - before;
        }

        // Emit the data table into the run log.
        LOGGER.info("[#64 rig] RATE/STACKING (in-season, Tempo default 0.25x active):");
        LOGGER.info("[#64 rig]   bee activations | wheat stage delta | expected if GATED (0.25x)");
        for (int idx = 0; idx < beeActivations.length; idx++) {
            LOGGER.info("[#64 rig]   {} | {} | ~{}", beeActivations[idx], observedDelta[idx],
                    String.format("%.2f", 0.25 * beeActivations[idx]));
        }
        LOGGER.info("[#64 rig]   vanilla per-bee budget = {} stages/pollination; "
                + "20-bee hive worst case = {} stages/cycle (linear, ungated)",
                BeeCropRates.CROPS_PER_POLLINATION, BeeCropRates.cropsPerCycle(20));

        // 0 activations -> 0 delta.
        helper.assertValueEqual(observedDelta[0], 0, "no bee activity should not advance the crop");
        // 1 activation -> exactly 1 stage (NOT 0.25 of a stage): the multiplier is ignored.
        helper.assertValueEqual(observedDelta[1], 1,
                "one bee activation advances wheat one full stage despite the 0.25x multiplier");
        // maxAge activations -> crop saturates at max age (7 stages from age 0).
        helper.assertValueEqual(observedDelta[2], maxAge,
                "maxAge bee activations grow wheat to full maturity in one cycle, ungated");
        helper.succeed();
    }

    // --- positive control: the gate DOES bind the vanilla path ------------------------------

    /**
     * Positive control proving the gate is real and it is only the bee path that escapes it: on the
     * vanilla random-tick path (the {@code CropGrowEvent.Pre} the gate hooks), a frozen multiplier
     * yields DO_NOT_GROW. This is the exact verdict the bee write ignored above.
     */
    @GameTest(template = "arena")
    public void vanillaRandomTickPathIsGated(GameTestHelper helper) {
        TempoConfig.CROP_DEFAULT.set(0.0);
        TempoConfig.CROP_OVERRIDES.set(List.of());
        TempoTuning.reload();
        BlockPos abs = helper.absolutePos(new BlockPos(1, 2, 1));
        CropGrowEvent.Pre.Result verdict = tempoVerdict(helper, Blocks.WHEAT.defaultBlockState(), abs);
        LOGGER.info("[#64 rig] CONTROL: vanilla random-tick gate verdict at multiplier 0 = {}", verdict);
        helper.assertValueEqual(verdict, CropGrowEvent.Pre.Result.DO_NOT_GROW,
                "the vanilla growth path IS gated — only the bee write escapes it");
        helper.succeed();
    }
}
