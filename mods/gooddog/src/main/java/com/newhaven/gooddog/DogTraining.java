package com.newhaven.gooddog;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.newhaven.gooddog.skills.Skill;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;

/**
 * Immutable per-dog training state, stored as a data attachment on the Wolf
 * entity (server-authoritative; survives save/load and applies to wolves
 * tamed before the mod was installed).
 *
 * <p>Fields fall in four groups: <b>progression</b> (xp/level/points/skills/
 * cooldowns, Phase 1–2), the <b>roster</b> (bonded/inParty/home, §6), the
 * <b>care loop</b> (bond/careStreak/lastFedTime + the XP-bucket + craving fields,
 * §3.1–3.3), and the <b>career</b> (declared line + pending retraining, §5).
 * Every field added after Phase 2 is read with {@code optionalFieldOf} so a dog
 * saved by an older jar still loads (missing fields fall to baseline).
 */
public record DogTraining(int xp, int level, int unspentPoints,
                          Set<ResourceLocation> unlockedSkills,
                          Map<String, Long> cooldowns,
                          // roster (§6)
                          boolean bonded, boolean inParty, Optional<BlockPos> home,
                          // care loop (§3.2–3.3)
                          int bond, int careStreak, long lastFedTime,
                          // XP buckets + daily caps (§3.1)
                          int mealXp, int activityXp, int timeXp,
                          long dayEpoch, Map<String, Integer> dailyCounts,
                          // rotating craving (§3.2)
                          String craving, long cravingSetTime,
                          // career (§5)
                          Optional<Skill.Line> career, long retrainRequestedDay) {

    public static final String CRAVING_MEAL = "meal";
    public static final String CRAVING_WORK = "work";
    public static final String CRAVING_WALK = "walk";

    /** Sentinel for {@link #retrainRequestedDay}: no retraining pending. */
    public static final long NO_RETRAIN = -1L;

    public static final DogTraining DEFAULT = new DogTraining(
            0, 0, 0, Set.of(), Map.of(),
            false, false, Optional.empty(),
            0, 0, 0L,
            0, 0, 0,
            -1L, Map.of(),
            CRAVING_MEAL, 0L,
            Optional.empty(), NO_RETRAIN);

    /** The three XP buckets, grouped so the top-level codec stays under DFU's 16-field cap. */
    private record Buckets(int meal, int activity, int time) {
        static final Buckets ZERO = new Buckets(0, 0, 0);
        static final Codec<Buckets> CODEC = RecordCodecBuilder.create(b -> b.group(
                Codec.INT.optionalFieldOf("meal", 0).forGetter(Buckets::meal),
                Codec.INT.optionalFieldOf("activity", 0).forGetter(Buckets::activity),
                Codec.INT.optionalFieldOf("time", 0).forGetter(Buckets::time)
        ).apply(b, Buckets::new));
    }

    /** Craving type + when it was set, grouped for the same reason as {@link Buckets}. */
    private record Craving(String type, long setTime) {
        static final Craving DEFAULT = new Craving(CRAVING_MEAL, 0L);
        static final Codec<Craving> CODEC = RecordCodecBuilder.create(c -> c.group(
                Codec.STRING.optionalFieldOf("type", CRAVING_MEAL).forGetter(Craving::type),
                Codec.LONG.optionalFieldOf("set_time", 0L).forGetter(Craving::setTime)
        ).apply(c, Craving::new));
    }

    /**
     * Declared career + pending retraining, grouped for the same reason as
     * {@link Buckets}. The career is stored by its lowercase key; an unknown
     * key (e.g. from a newer jar) reads back as no career rather than failing
     * the whole attachment load.
     */
    private record CareerState(Optional<Skill.Line> career, long retrainRequestedDay) {
        static final CareerState NONE = new CareerState(Optional.empty(), NO_RETRAIN);
        static final Codec<CareerState> CODEC = RecordCodecBuilder.create(c -> c.group(
                Codec.STRING.optionalFieldOf("line", "").forGetter(
                        s -> s.career().map(Skill.Line::key).orElse("")),
                Codec.LONG.optionalFieldOf("retrain_requested_day", NO_RETRAIN)
                        .forGetter(CareerState::retrainRequestedDay)
        ).apply(c, (key, day) -> new CareerState(
                Optional.ofNullable(Skill.Line.byKey(key)), day)));
    }

    public static final Codec<DogTraining> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.fieldOf("xp").forGetter(DogTraining::xp),
            Codec.INT.fieldOf("level").forGetter(DogTraining::level),
            Codec.INT.fieldOf("unspent_points").forGetter(DogTraining::unspentPoints),
            ResourceLocation.CODEC.listOf()
                    .xmap(l -> (Set<ResourceLocation>) new HashSet<>(l), List::copyOf)
                    .fieldOf("unlocked_skills").forGetter(DogTraining::unlockedSkills),
            Codec.unboundedMap(Codec.STRING, Codec.LONG)
                    .fieldOf("cooldowns").forGetter(DogTraining::cooldowns),
            Codec.BOOL.optionalFieldOf("bonded", false).forGetter(DogTraining::bonded),
            Codec.BOOL.optionalFieldOf("in_party", false).forGetter(DogTraining::inParty),
            BlockPos.CODEC.optionalFieldOf("home").forGetter(DogTraining::home),
            Codec.INT.optionalFieldOf("bond", 0).forGetter(DogTraining::bond),
            Codec.INT.optionalFieldOf("care_streak", 0).forGetter(DogTraining::careStreak),
            Codec.LONG.optionalFieldOf("last_fed_time", 0L).forGetter(DogTraining::lastFedTime),
            Buckets.CODEC.optionalFieldOf("buckets", Buckets.ZERO)
                    .forGetter(t -> new Buckets(t.mealXp, t.activityXp, t.timeXp)),
            Codec.LONG.optionalFieldOf("day_epoch", -1L).forGetter(DogTraining::dayEpoch),
            Codec.unboundedMap(Codec.STRING, Codec.INT)
                    .optionalFieldOf("daily_counts", Map.of()).forGetter(DogTraining::dailyCounts),
            Craving.CODEC.optionalFieldOf("craving", Craving.DEFAULT)
                    .forGetter(t -> new Craving(t.craving, t.cravingSetTime)),
            CareerState.CODEC.optionalFieldOf("career", CareerState.NONE)
                    .forGetter(t -> new CareerState(t.career, t.retrainRequestedDay))
    ).apply(i, (xp, level, pts, skills, cds, bonded, inParty, home, bond, streak, lastFed,
                buckets, dayEpoch, counts, craving, careerState) ->
            new DogTraining(xp, level, pts, skills, cds, bonded, inParty, home, bond, streak, lastFed,
                    buckets.meal(), buckets.activity(), buckets.time(), dayEpoch, counts,
                    craving.type(), craving.setTime(),
                    careerState.career(), careerState.retrainRequestedDay())));

    /**
     * Lightweight read-only view for the client screen, which only needs the
     * progression + career fields to render the skill tree; all server-only
     * care/roster state is left at baseline.
     */
    public static DogTraining view(int xp, int level, int unspentPoints,
                                   Set<ResourceLocation> skills, Optional<Skill.Line> career) {
        return new DogTraining(xp, level, unspentPoints, skills, Map.of(),
                false, false, Optional.empty(), 0, 0, 0L, 0, 0, 0, 0L, Map.of(), CRAVING_MEAL, 0L,
                career, NO_RETRAIN);
    }

    public boolean hasSkill(ResourceLocation id) {
        return unlockedSkills.contains(id);
    }

    public boolean retrainPending() {
        return retrainRequestedDay != NO_RETRAIN;
    }

    public DogTraining withProgress(int xp, int level, int unspentPoints) {
        return new DogTraining(xp, level, unspentPoints, unlockedSkills, cooldowns,
                bonded, inParty, home, bond, careStreak, lastFedTime,
                mealXp, activityXp, timeXp, dayEpoch, dailyCounts, craving, cravingSetTime,
                career, retrainRequestedDay);
    }

    public DogTraining withSkill(ResourceLocation id, int pointsSpent) {
        Set<ResourceLocation> skills = new HashSet<>(unlockedSkills);
        skills.add(id);
        return new DogTraining(xp, level, unspentPoints - pointsSpent, skills, cooldowns,
                bonded, inParty, home, bond, careStreak, lastFedTime,
                mealXp, activityXp, timeXp, dayEpoch, dailyCounts, craving, cravingSetTime,
                career, retrainRequestedDay);
    }

    /** Replace the skill set and unspent points together (retraining refunds). */
    public DogTraining withSkillsAndPoints(Set<ResourceLocation> skills, int unspentPoints) {
        return new DogTraining(xp, level, unspentPoints, Set.copyOf(skills), cooldowns,
                bonded, inParty, home, bond, careStreak, lastFedTime,
                mealXp, activityXp, timeXp, dayEpoch, dailyCounts, craving, cravingSetTime,
                career, retrainRequestedDay);
    }

    /**
     * Forget all unlocked skills and the career, refunding to {@code
     * refundedPoints} unspent (the full points-curve grant for this level —
     * the caller computes it since the curve lives behind config). Keeps
     * XP/level, cooldowns, roster, and care state. Backs {@code /gooddog
     * reset}; the Retraining Biscuit uses the narrower career-only path in
     * {@code SkillTree.retrain}.
     */
    public DogTraining reset(int refundedPoints) {
        return new DogTraining(xp, level, refundedPoints, Set.of(), cooldowns,
                bonded, inParty, home, bond, careStreak, lastFedTime,
                mealXp, activityXp, timeXp, dayEpoch, dailyCounts, craving, cravingSetTime,
                Optional.empty(), NO_RETRAIN);
    }

    public DogTraining withCooldown(String key, long expiresAtGameTime) {
        Map<String, Long> map = new HashMap<>(cooldowns);
        map.put(key, expiresAtGameTime);
        return new DogTraining(xp, level, unspentPoints, unlockedSkills, map,
                bonded, inParty, home, bond, careStreak, lastFedTime,
                mealXp, activityXp, timeXp, dayEpoch, dailyCounts, craving, cravingSetTime,
                career, retrainRequestedDay);
    }

    public boolean onCooldown(String key, long nowGameTime) {
        Long expires = cooldowns.get(key);
        return expires != null && nowGameTime < expires;
    }

    // --- career (§5) --------------------------------------------------------

    public DogTraining withCareer(Optional<Skill.Line> value) {
        return new DogTraining(xp, level, unspentPoints, unlockedSkills, cooldowns,
                bonded, inParty, home, bond, careStreak, lastFedTime,
                mealXp, activityXp, timeXp, dayEpoch, dailyCounts, craving, cravingSetTime,
                value, retrainRequestedDay);
    }

    public DogTraining withRetrainRequestedDay(long value) {
        return new DogTraining(xp, level, unspentPoints, unlockedSkills, cooldowns,
                bonded, inParty, home, bond, careStreak, lastFedTime,
                mealXp, activityXp, timeXp, dayEpoch, dailyCounts, craving, cravingSetTime,
                career, value);
    }

    // --- roster (§6) -------------------------------------------------------

    public DogTraining withBonded(boolean value) {
        return new DogTraining(xp, level, unspentPoints, unlockedSkills, cooldowns,
                value, inParty, home, bond, careStreak, lastFedTime,
                mealXp, activityXp, timeXp, dayEpoch, dailyCounts, craving, cravingSetTime,
                career, retrainRequestedDay);
    }

    public DogTraining withInParty(boolean value) {
        return new DogTraining(xp, level, unspentPoints, unlockedSkills, cooldowns,
                bonded, value, home, bond, careStreak, lastFedTime,
                mealXp, activityXp, timeXp, dayEpoch, dailyCounts, craving, cravingSetTime,
                career, retrainRequestedDay);
    }

    public DogTraining withHome(Optional<BlockPos> value) {
        return new DogTraining(xp, level, unspentPoints, unlockedSkills, cooldowns,
                bonded, inParty, value, bond, careStreak, lastFedTime,
                mealXp, activityXp, timeXp, dayEpoch, dailyCounts, craving, cravingSetTime,
                career, retrainRequestedDay);
    }

    // --- care loop (§3.2–3.3) ---------------------------------------------

    public DogTraining withBond(int value) {
        return new DogTraining(xp, level, unspentPoints, unlockedSkills, cooldowns,
                bonded, inParty, home, value, careStreak, lastFedTime,
                mealXp, activityXp, timeXp, dayEpoch, dailyCounts, craving, cravingSetTime,
                career, retrainRequestedDay);
    }

    public DogTraining withCareStreak(int value) {
        return new DogTraining(xp, level, unspentPoints, unlockedSkills, cooldowns,
                bonded, inParty, home, bond, value, lastFedTime,
                mealXp, activityXp, timeXp, dayEpoch, dailyCounts, craving, cravingSetTime,
                career, retrainRequestedDay);
    }

    public DogTraining withLastFedTime(long value) {
        return new DogTraining(xp, level, unspentPoints, unlockedSkills, cooldowns,
                bonded, inParty, home, bond, careStreak, value,
                mealXp, activityXp, timeXp, dayEpoch, dailyCounts, craving, cravingSetTime,
                career, retrainRequestedDay);
    }

    public DogTraining withBuckets(int mealXp, int activityXp, int timeXp) {
        return new DogTraining(xp, level, unspentPoints, unlockedSkills, cooldowns,
                bonded, inParty, home, bond, careStreak, lastFedTime,
                mealXp, activityXp, timeXp, dayEpoch, dailyCounts, craving, cravingSetTime,
                career, retrainRequestedDay);
    }

    public DogTraining withDailyCounts(long dayEpoch, Map<String, Integer> counts) {
        return new DogTraining(xp, level, unspentPoints, unlockedSkills, cooldowns,
                bonded, inParty, home, bond, careStreak, lastFedTime,
                mealXp, activityXp, timeXp, dayEpoch, new HashMap<>(counts), craving, cravingSetTime,
                career, retrainRequestedDay);
    }

    public DogTraining withCraving(String craving, long setTime) {
        return new DogTraining(xp, level, unspentPoints, unlockedSkills, cooldowns,
                bonded, inParty, home, bond, careStreak, lastFedTime,
                mealXp, activityXp, timeXp, dayEpoch, dailyCounts, craving, setTime,
                career, retrainRequestedDay);
    }

    /**
     * Reset in-flight state to the "shaken" baseline on death (§3.3): the
     * current level's XP bar (all three buckets) and positive states (bond
     * momentum, care streak) drop, while banked identity — level, points,
     * skills, career — is untouched. Roster/home are kept so the dog revives
     * at home. A pending retraining does not survive death.
     */
    public DogTraining shakenBaseline() {
        return new DogTraining(0, level, unspentPoints, unlockedSkills, cooldowns,
                bonded, inParty, home, 0, 0, lastFedTime,
                0, 0, 0, dayEpoch, dailyCounts, craving, cravingSetTime,
                career, NO_RETRAIN);
    }
}
