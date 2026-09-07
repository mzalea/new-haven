package com.newhaven.gooddog;

/**
 * Pure follow-aim math, split out for Minecraft-free unit testing (see
 * {@code FollowPathingTest}), alongside {@link PackRules}/{@link ReviveRules}.
 *
 * <p>Vanilla's {@code FollowOwnerGoal} re-paths to the owner's <em>current</em>
 * spot every recalc, so a moving dog is forever aiming at where the owner just
 * was and lags a step behind on every turn. Here we instead lead the aim toward
 * where the owner is heading: owner position plus their recent velocity carried
 * forward a short lookahead. This lets the dog cut the corner and keep pace. Two
 * guards keep it well-behaved: it holds position once it's already close, and it
 * caps how far ahead of the owner the lead may reach so a sudden speed spike
 * can't fling the aim off. Only the horizontal plane is led; the pathfinder
 * resolves the vertical.
 */
public final class FollowPathing {

    /**
     * @param lookaheadTicks  how far forward (in ticks) to carry owner velocity
     * @param stopDistance    within this many blocks the dog holds, doesn't chase
     * @param maxPredictBlocks ceiling on how far ahead of the owner the aim leads
     */
    public record Tuning(double lookaheadTicks, double stopDistance, double maxPredictBlocks) {}

    /**
     * Where the dog should path to. {@code move} is false when the dog is already
     * within the stop distance, holding position rather than jostling the owner.
     */
    public record Aim(double x, double y, double z, boolean move) {}

    /**
     * @param velX,velZ owner horizontal displacement per tick (blocks/tick)
     */
    public static Aim aim(double dogX, double dogY, double dogZ,
                          double ownerX, double ownerY, double ownerZ,
                          double velX, double velZ, Tuning tuning) {
        double dx = ownerX - dogX;
        double dy = ownerY - dogY;
        double dz = ownerZ - dogZ;
        double stop = tuning.stopDistance();
        if (dx * dx + dy * dy + dz * dz <= stop * stop) {
            return new Aim(ownerX, ownerY, ownerZ, false);
        }
        double leadX = velX * tuning.lookaheadTicks();
        double leadZ = velZ * tuning.lookaheadTicks();
        double max = Math.max(0.0, tuning.maxPredictBlocks());
        double leadLength = Math.hypot(leadX, leadZ);
        if (leadLength > max) {
            double scale = max / leadLength;
            leadX *= scale;
            leadZ *= scale;
        }
        return new Aim(ownerX + leadX, ownerY, ownerZ + leadZ, true);
    }

    private FollowPathing() {}
}
