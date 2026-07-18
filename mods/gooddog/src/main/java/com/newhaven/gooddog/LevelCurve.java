package com.newhaven.gooddog;

/**
 * Pure XP/level progression math, deliberately free of any Minecraft or
 * NeoForge dependency so it can be unit-tested on a plain JVM (see
 * {@code src/test/java}). {@link DogXp} and {@link GoodDogConfig} delegate to
 * this class so the code path players hit is the same one the tests exercise.
 *
 * <p>Level cost curve (from DOG_MOD_SPEC.md §3.1): the cost to reach level
 * {@code n} is {@code base + step * (n - 1)} — e.g. 25, 40, 55… for the
 * default base 25 / step 15.
 *
 * <p>Point grants (§5 point math): a full life grants exactly the points a
 * finished dog can spend — its career plus every cross-line command — in a
 * roughly two-of-every-three-levels rhythm. The cumulative grant at level
 * {@code n} is {@code floor(n * total / maxLevel)}, which lands on
 * {@code total} exactly at max level so the chosen direction is always
 * completable and nothing is ever wasted.
 */
public final class LevelCurve {

    /** XP required to go from level {@code n - 1} to level {@code n}. */
    public static int xpForLevel(int n, int base, int step) {
        return base + step * (n - 1);
    }

    /** Total career points a dog has been granted by level {@code n}. */
    public static int cumulativePoints(int n, int maxLevel, int lifetimePoints) {
        int level = Math.max(0, Math.min(n, maxLevel));
        return (int) ((long) level * lifetimePoints / maxLevel);
    }

    /** Points granted by the single level-up that reached level {@code n}. */
    public static int pointsForLevelUp(int n, int maxLevel, int lifetimePoints) {
        return cumulativePoints(n, maxLevel, lifetimePoints)
                - cumulativePoints(n - 1, maxLevel, lifetimePoints);
    }

    /** Outcome of applying XP to a dog's progress; immutable value. */
    public record Result(int xp, int level, int unspentPoints, int levelsGained) {
        public boolean leveled() {
            return levelsGained > 0;
        }
    }

    /**
     * Apply {@code gained} XP on top of the current {@code (xp, level,
     * unspentPoints)} and roll over as many levels as the curve allows. Each
     * level gained grants the points-curve share for that level (see
     * {@link #pointsForLevelUp}). A dog already at {@code maxLevel}, or that
     * reaches it, holds 0 leftover XP. Negative {@code gained} is treated as
     * zero. Pure function — no side effects.
     */
    public static Result applyXp(int xp, int level, int unspentPoints, int gained,
                                 int base, int step, int maxLevel, int lifetimePoints) {
        if (level >= maxLevel) {
            return new Result(0, level, unspentPoints, 0);
        }
        int newXp = xp + Math.max(0, gained);
        int newLevel = level;
        int points = unspentPoints;
        int gainedLevels = 0;
        while (newLevel < maxLevel && newXp >= xpForLevel(newLevel + 1, base, step)) {
            newXp -= xpForLevel(newLevel + 1, base, step);
            newLevel++;
            points += pointsForLevelUp(newLevel, maxLevel, lifetimePoints);
            gainedLevels++;
        }
        if (newLevel >= maxLevel) {
            newXp = 0;
        }
        return new Result(newXp, newLevel, points, gainedLevels);
    }

    private LevelCurve() {}
}
