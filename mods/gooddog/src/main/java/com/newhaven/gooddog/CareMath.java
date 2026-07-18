package com.newhaven.gooddog;

/**
 * Pure care-loop math (DOG_MOD_SPEC §3.1–3.2), Minecraft-free so it can be
 * unit-tested. Covers the balanced-diet (Liebig) level gate over the three XP
 * buckets, the per-day cap application, and the craving rotation.
 */
public final class CareMath {

    /** Which of the three life-together tracks an XP grant feeds. */
    public enum Source {
        MEAL(DogTraining.CRAVING_MEAL),
        ACTIVITY(DogTraining.CRAVING_WORK),
        TIME(DogTraining.CRAVING_WALK);

        private final String craving;

        Source(String craving) {
            this.craving = craving;
        }

        /** The craving this source satisfies. */
        public String craving() {
            return craving;
        }
    }

    /** Result of applying the Liebig gate: the reduced buckets and new level/points. */
    public record LiebigResult(int meal, int activity, int time,
                               int level, int points, int levelsGained) {
        public boolean leveled() {
            return levelsGained > 0;
        }
    }

    /**
     * Level a dog on the neglected bucket (§3.2): it advances only while the
     * <em>smallest</em> of the three buckets covers the next level's cost, so
     * feed-spam alone can never carry it. Each level consumes the cost from all
     * three buckets and grants that level's share of the §5 points curve (see
     * {@link LevelCurve#pointsForLevelUp}).
     */
    public static LiebigResult applyLiebig(int meal, int activity, int time,
                                           int level, int points,
                                           int base, int step, int maxLevel,
                                           int lifetimePoints) {
        int gained = 0;
        while (level < maxLevel) {
            int cost = LevelCurve.xpForLevel(level + 1, base, step);
            int floor = Math.min(meal, Math.min(activity, time));
            if (floor < cost) {
                break;
            }
            meal -= cost;
            activity -= cost;
            time -= cost;
            level++;
            points += LevelCurve.pointsForLevelUp(level, maxLevel, lifetimePoints);
            gained++;
        }
        return new LiebigResult(meal, activity, time, level, points, gained);
    }

    /**
     * How much of {@code amount} a bucket may accept given today's {@code already}
     * accrued and the daily {@code cap}. A non-positive cap means "uncapped".
     */
    public static int capApply(int already, int amount, int cap) {
        if (amount <= 0) {
            return 0;
        }
        if (cap <= 0) {
            return amount;
        }
        int room = cap - Math.max(0, already);
        return Math.max(0, Math.min(amount, room));
    }

    /** Rotate the craving meal → work → walk → meal. */
    public static String nextCraving(String current) {
        return switch (current) {
            case DogTraining.CRAVING_MEAL -> DogTraining.CRAVING_WORK;
            case DogTraining.CRAVING_WORK -> DogTraining.CRAVING_WALK;
            default -> DogTraining.CRAVING_MEAL;
        };
    }

    private CareMath() {}
}
