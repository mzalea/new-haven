package com.newhaven.gooddog;

/**
 * Pure follow-aim math, split out for Minecraft-free unit testing (see
 * {@code FollowPathingTest}), alongside {@link PackRules}/{@link ReviveRules}.
 *
 * <p>Vanilla's {@code FollowOwnerGoal} re-paths to the owner's <em>current</em>
 * spot every recalc, so a moving dog is forever aiming at where the owner just
 * was and lags a step behind on every turn. Here we instead lead the aim toward
 * where the owner is heading: owner position plus their recent velocity carried
 * forward a short lookahead. This lets the dog cut the corner and keep pace.
 *
 * <p>On top of the lead, each companion aims at its own <em>follow spot</em> — a
 * fixed slot on a ring around the owner ({@code spread}), fanned out by follower
 * index so multiple companions don't stack on one point. A companion holds once
 * it's within {@code standoff} of its follow spot, giving the owner personal space
 * and staying calm when the owner isn't going anywhere. Two guards keep the lead
 * well-behaved: it caps how far ahead of the owner the lead may reach so a sudden
 * speed spike can't fling the aim off. Only the horizontal plane is led/spread;
 * the pathfinder resolves the vertical.
 */
public final class FollowPathing {

    /**
     * @param lookaheadTicks   how far forward (in ticks) to carry owner velocity
     * @param standoff         within this many blocks of its follow spot the dog holds
     * @param maxPredictBlocks ceiling on how far ahead of the owner the aim leads
     * @param spread           ring radius the companions fan out on (0 = aim at owner)
     */
    public record Tuning(double lookaheadTicks, double standoff, double maxPredictBlocks,
                         double spread) {
        /** Back-compat convenience: no spread (single-follower / legacy tests). */
        public Tuning(double lookaheadTicks, double standoff, double maxPredictBlocks) {
            this(lookaheadTicks, standoff, maxPredictBlocks, 0.0);
        }
    }

    /**
     * Where the dog should path to. {@code move} is false when the dog is already
     * within the standoff distance of its follow spot, holding position rather than
     * jostling the owner.
     */
    public record Aim(double x, double y, double z, boolean move) {}

    /** Single follower (index 0 of 1): no spread offset applied. */
    public static Aim aim(double dogX, double dogY, double dogZ,
                          double ownerX, double ownerY, double ownerZ,
                          double velX, double velZ, Tuning tuning) {
        return aim(dogX, dogY, dogZ, ownerX, ownerY, ownerZ, velX, velZ, tuning, 0, 1);
    }

    /**
     * @param followerIndex this companion's stable index among the owner's active followers
     * @param followerCount how many active followers there are (>= 1)
     */
    public static Aim aim(double dogX, double dogY, double dogZ,
                          double ownerX, double ownerY, double ownerZ,
                          double velX, double velZ, Tuning tuning,
                          int followerIndex, int followerCount) {
        // The follow spot: owner + a per-follower slot on the spread ring. With one
        // follower (or spread 0) the slot is the owner's position.
        double spotX = ownerX;
        double spotZ = ownerZ;
        double spread = Math.max(0.0, tuning.spread());
        int count = Math.max(1, followerCount);
        if (spread > 0.0 && count > 1) {
            double angle = (2.0 * Math.PI * followerIndex) / count;
            spotX += spread * Math.cos(angle);
            spotZ += spread * Math.sin(angle);
        }

        double dx = spotX - dogX;
        double dy = ownerY - dogY;
        double dz = spotZ - dogZ;
        double standoff = tuning.standoff();
        if (dx * dx + dy * dy + dz * dz <= standoff * standoff) {
            return new Aim(spotX, ownerY, spotZ, false);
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
        return new Aim(spotX + leadX, ownerY, spotZ + leadZ, true);
    }

    private FollowPathing() {}
}
