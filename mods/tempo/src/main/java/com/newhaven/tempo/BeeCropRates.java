package com.newhaven.tempo;

/**
 * Pure math describing vanilla's built-in bee crop-acceleration budget — no Minecraft on the
 * classpath, so it unit-tests exhaustively. This is the arithmetic behind the #64 measurement:
 * how many crop growth-stages a hive of bees can force per pollination cycle, and how that scales
 * with hive population.
 *
 * <p>The numbers come straight from {@code Bee.BeeGrowCropGoal} in 1.21.1:
 * <ul>
 *   <li>A bee may only grow crops while it {@code hasNectar()} (i.e. after visiting a flower).</li>
 *   <li>Each bee is hard-capped at {@link #CROPS_PER_POLLINATION} growth-stages before it must
 *       return to a flower — the goal refuses to run once
 *       {@code getCropsGrownSincePollination() >= 10}.</li>
 *   <li>On each activation the goal scans the two blocks directly below the bee and advances any
 *       {@code #minecraft:bee_growables} member by one stage via a direct block write.</li>
 * </ul>
 *
 * <p>Crucially, that direct block write does <em>not</em> route through
 * {@code CommonHooks#canCropGrow} (which fires {@code CropGrowEvent.Pre}, Tempo's gate) nor through
 * {@code BlockStateBase#randomTick} (Serene Seasons' out-of-season gate). So neither the Tempo
 * multiplier nor the season pause bounds it — the only ceiling is this per-pollination budget times
 * the number of nectar-carrying bees. This class makes that ceiling explicit and testable; the
 * empirical bypass proof lives in {@code BeeAccelGameTests}.
 */
public final class BeeCropRates {

    /** Vanilla per-bee cap: growth-stages a single bee grows before it must re-pollinate. */
    public static final int CROPS_PER_POLLINATION = 10;

    private BeeCropRates() {}

    /**
     * Upper bound on crop growth-stages a full nectar-carrying swarm can force in a single
     * pollination cycle, before any bee must return to a flower.
     *
     * <p>This is the worst-case throughput a farm can see per cycle: {@code beeCount} bees each
     * spending their whole {@link #CROPS_PER_POLLINATION} budget. It scales <em>linearly</em> with
     * hive population — which is exactly why the Realistic Bees ~10× density knob is the lever the
     * #64 risk turns on: more bees is more uncapped, ungated growth per cycle.
     *
     * @param beeCount number of nectar-carrying bees over the plot (must be &gt;= 0)
     * @return total growth-stages forcible this cycle
     */
    public static int cropsPerCycle(int beeCount) {
        if (beeCount < 0) {
            throw new IllegalArgumentException("beeCount must be >= 0, was " + beeCount);
        }
        return beeCount * CROPS_PER_POLLINATION;
    }

    /**
     * How many full pollination cycles it takes {@code beeCount} bees to carry a single crop from
     * age 0 to fully grown, given a crop with {@code stagesToMature} growth-stages (wheat = 7).
     *
     * <p>Included for completeness of the model: with even one bee this is a single cycle for any
     * vanilla crop, since {@code stagesToMature <= CROPS_PER_POLLINATION} for every vanilla crop —
     * i.e. one nectar-load already fully grows a wheat plant. That is the crux of the finding: the
     * gate that would normally throttle this (Tempo 0.25×, season pause) never sees the write.
     *
     * @param stagesToMature growth-stages from planting to harvest (wheat = 7)
     * @param beeCount       number of nectar-carrying bees (must be &gt;= 1)
     * @return whole pollination cycles needed to fully grow one crop
     */
    public static int cyclesToMature(int stagesToMature, int beeCount) {
        if (stagesToMature < 0) {
            throw new IllegalArgumentException("stagesToMature must be >= 0, was " + stagesToMature);
        }
        if (beeCount < 1) {
            throw new IllegalArgumentException("beeCount must be >= 1, was " + beeCount);
        }
        int perCycle = cropsPerCycle(beeCount);
        if (perCycle == 0) {
            throw new IllegalArgumentException("perCycle throughput is 0");
        }
        return (stagesToMature + perCycle - 1) / perCycle; // ceil division
    }
}
