package com.newhaven.gooddog;

import com.newhaven.gooddog.CareMath.Source;
import com.newhaven.gooddog.skills.SkillGoalManager;
import com.newhaven.gooddog.skills.Skills;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import net.minecraft.world.entity.animal.Wolf;

/**
 * The server-authoritative care loop (§3.1–3.2). A party dog grows from three
 * blended sources — meals, activity, time — each filling its own bucket toward
 * the next level, which gates on the neglected bucket (Liebig). Every earn also
 * nudges the bond meter, and satisfying the dog's rotating craving pays a bonus
 * and rotates it. Daily caps keep any one source from carrying a dog on its own.
 *
 * <p>The in-world event handlers ({@link XpEvents}, {@link TimeTicker}) and the
 * {@code /gooddog bucket} debug command all funnel here, so the gate, caps, and
 * bond are enforced in exactly one place. Debug {@code /gooddog addxp} bypasses
 * this (it force-sets raw level/points on the legacy single pool).
 */
public final class DogCare {

    private static final long TICKS_PER_DAY = 24000L;

    /** Outcome of an earn attempt, phrased by the caller. */
    public record EarnResult(boolean eligible, int applied, boolean capped,
                             boolean leveled, boolean cravingSatisfied,
                             String craving, int bond) {
        static EarnResult notParty() {
            return new EarnResult(false, 0, false, false, false, "", 0);
        }
    }

    public static EarnResult earn(Wolf dog, Source source, int amount) {
        if (dog.level().isClientSide) {
            return EarnResult.notParty();
        }
        DogTraining t = dog.getData(ModAttachments.DOG_TRAINING);
        if (!t.bonded() || !t.inParty()) {
            return EarnResult.notParty();
        }

        long now = dog.level().getGameTime();
        long day = dog.level().getDayTime() / TICKS_PER_DAY;

        // Day rollover: reset the daily caps and, forgivingly, reward the return
        // with a streak tick (never a hard reset). dayEpoch defaults to -1 so the
        // very first earn just establishes the day without inflating the streak.
        long dayEpoch = t.dayEpoch();
        Map<String, Integer> counts = new HashMap<>(t.dailyCounts());
        int streak = t.careStreak();
        if (day != dayEpoch) {
            if (dayEpoch >= 0) {
                streak += 1;
            }
            counts.clear();
            dayEpoch = day;
        }

        // A craving left unmet too long rotates on its own.
        String craving = t.craving();
        long cravingSet = t.cravingSetTime();
        int rotate = GoodDogConfig.CRAVING_ROTATE_TICKS.get();
        if (rotate > 0 && now - cravingSet > rotate) {
            craving = CareMath.nextCraving(craving);
            cravingSet = now;
        }

        String key = source.name().toLowerCase(Locale.ROOT);
        int cap = switch (source) {
            case MEAL -> GoodDogConfig.MEAL_DAILY_CAP.get();
            case ACTIVITY -> GoodDogConfig.ACTIVITY_DAILY_CAP.get();
            case TIME -> 0; // companion time is active-play gated, not daily-capped
        };
        int already = counts.getOrDefault(key, 0);
        int applied = CareMath.capApply(already, amount, cap);
        boolean capped = applied < amount;

        int meal = t.mealXp();
        int activity = t.activityXp();
        int time = t.timeXp();
        switch (source) {
            case MEAL -> meal += applied;
            case ACTIVITY -> activity += applied;
            case TIME -> time += applied;
        }
        counts.put(key, already + applied);

        int bond = t.bond();
        boolean cravingSatisfied = false;
        if (applied > 0) {
            bond += GoodDogConfig.BOND_PER_EARN.get();
            if (source.craving().equals(craving)) {
                bond += GoodDogConfig.BOND_PER_CRAVING.get();
                cravingSatisfied = true;
                craving = CareMath.nextCraving(craving);
                cravingSet = now;
            }
            bond = Math.min(bond, GoodDogConfig.BOND_MAX.get());
        }

        CareMath.LiebigResult lr = CareMath.applyLiebig(meal, activity, time,
                t.level(), t.unspentPoints(),
                GoodDogConfig.XP_CURVE_BASE.get(), GoodDogConfig.XP_CURVE_STEP.get(),
                GoodDogConfig.MAX_LEVEL.get(), Skills.fullLifeSpend());

        DogTraining next = t
                .withBuckets(lr.meal(), lr.activity(), lr.time())
                .withProgress(t.xp(), lr.level(), lr.points())
                .withDailyCounts(dayEpoch, counts)
                .withCraving(craving, cravingSet)
                .withBond(bond)
                .withCareStreak(streak);
        dog.setData(ModAttachments.DOG_TRAINING, next);

        if (lr.leveled()) {
            DogXp.celebrate(dog);
            // Composure bands are level-gated; re-evaluate goals the instant a
            // dog levels (see SkillGoalManager / Phase 3 System 5).
            SkillGoalManager.sync(dog);
        }
        return new EarnResult(true, applied, capped, lr.leveled(),
                cravingSatisfied, craving, bond);
    }

    private DogCare() {}
}
