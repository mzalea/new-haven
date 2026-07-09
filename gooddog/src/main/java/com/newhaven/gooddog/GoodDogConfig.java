package com.newhaven.gooddog;

import com.newhaven.gooddog.skills.Skills;
import net.neoforged.neoforge.common.ModConfigSpec;

public final class GoodDogConfig {
    public static final ModConfigSpec SPEC;

    public static final ModConfigSpec.IntValue DOG_KILL_XP;
    public static final ModConfigSpec.IntValue OWNER_KILL_XP;
    public static final ModConfigSpec.IntValue OWNER_KILL_RADIUS;
    public static final ModConfigSpec.IntValue FEED_XP;
    public static final ModConfigSpec.IntValue FEED_COOLDOWN_SECONDS;

    public static final ModConfigSpec.IntValue MAX_LEVEL;
    public static final ModConfigSpec.IntValue XP_CURVE_BASE;
    public static final ModConfigSpec.IntValue XP_CURVE_STEP;

    public static final ModConfigSpec.IntValue PARTY_CAP;

    public static final ModConfigSpec.IntValue BOND_MAX;
    public static final ModConfigSpec.IntValue REGEN_INTERVAL_TICKS;
    public static final ModConfigSpec.DoubleValue REGEN_MAX_HEAL;
    public static final ModConfigSpec.IntValue REGEN_FED_WINDOW_TICKS;
    public static final ModConfigSpec.IntValue MEAL_DAILY_CAP;
    public static final ModConfigSpec.IntValue ACTIVITY_DAILY_CAP;
    public static final ModConfigSpec.IntValue CRAVING_ROTATE_TICKS;
    public static final ModConfigSpec.IntValue BOND_PER_EARN;
    public static final ModConfigSpec.IntValue BOND_PER_CRAVING;
    public static final ModConfigSpec.IntValue TIME_TICK_INTERVAL;
    public static final ModConfigSpec.IntValue TIME_TICK_XP;

    public static final ModConfigSpec.IntValue ALERT_RADIUS;
    public static final ModConfigSpec.IntValue ALERT_CLOSE_DISTANCE;
    public static final ModConfigSpec.IntValue ALERT_GROUP_SIZE;
    public static final ModConfigSpec.IntValue ALERT_REWARN_TICKS;
    public static final ModConfigSpec.IntValue ALERT_LUNGE_COOLDOWN_SECONDS;
    public static final ModConfigSpec.DoubleValue ALERT_CHIP_DAMAGE;
    public static final ModConfigSpec.IntValue INTERCEPT_RADIUS;
    public static final ModConfigSpec.IntValue INTERCEPT_COOLDOWN_SECONDS;
    public static final ModConfigSpec.IntValue HOLD_BREAK_HITS;
    public static final ModConfigSpec.IntValue NIGHT_WATCH_RADIUS;

    public static final ModConfigSpec.DoubleValue LEAD_SPEED;
    public static final ModConfigSpec.IntValue LEAD_LAG_DISTANCE;
    public static final ModConfigSpec.IntValue LEAD_RESUME_DISTANCE;
    public static final ModConfigSpec.DoubleValue LEAD_ARRIVE_DISTANCE;

    public static final ModConfigSpec.IntValue FETCH_RADIUS;
    public static final ModConfigSpec.DoubleValue FETCH_RETURN_SPEED;
    public static final ModConfigSpec.IntValue HERD_RADIUS;
    public static final ModConfigSpec.IntValue HERD_DURATION_TICKS;
    public static final ModConfigSpec.DoubleValue HERD_NUDGE_STRENGTH;

    public static final ModConfigSpec.IntValue SCOUT_RADIUS;
    public static final ModConfigSpec.IntValue SCOUT_DETECT_RADIUS;
    public static final ModConfigSpec.DoubleValue COURIER_SPEED;
    public static final ModConfigSpec.IntValue COURIER_SPAWN_IN_DISTANCE;
    public static final ModConfigSpec.IntValue COURIER_OFFLINE_WAIT_TICKS;
    public static final ModConfigSpec.IntValue WHISTLE_FRESH_TICKS;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();

        b.push("xp");
        DOG_KILL_XP = b.comment("Dog XP for a hostile mob the dog kills itself.")
                .defineInRange("dogKillXp", 8, 0, 1000);
        OWNER_KILL_XP = b.comment("Dog XP when the owner kills a hostile mob near the dog.")
                .defineInRange("ownerKillXp", 3, 0, 1000);
        OWNER_KILL_RADIUS = b.comment("How close (blocks) the dog must be to the owner's kill to learn from it.")
                .defineInRange("ownerKillRadius", 16, 1, 64);
        FEED_XP = b.comment("Dog XP when the owner feeds the dog cooked meat.")
                .defineInRange("feedXp", 5, 0, 1000);
        FEED_COOLDOWN_SECONDS = b.comment("Cooldown (seconds) between feeding XP grants per dog.")
                .defineInRange("feedCooldownSeconds", 300, 0, 86400);
        b.pop();

        b.push("levels");
        MAX_LEVEL = b.comment("Maximum dog level.")
                .defineInRange("maxLevel", 15, 1, 100);
        XP_CURVE_BASE = b.comment("XP needed for level 1. Level n costs base + step * (n - 1).")
                .defineInRange("xpCurveBase", 25, 1, 10000);
        XP_CURVE_STEP = b.comment("Extra XP each level adds to the next level's cost.")
                .defineInRange("xpCurveStep", 15, 0, 10000);
        b.pop();

        b.push("pack");
        PARTY_CAP = b.comment("How many bonded dogs can travel in your party at once. The rest stay home (unlimited).")
                .defineInRange("partyCap", 3, 1, 20);
        b.pop();

        b.push("care");
        BOND_MAX = b.comment("Maximum bond meter value.")
                .defineInRange("bondMax", 100, 1, 100000);
        REGEN_INTERVAL_TICKS = b.comment("How often (ticks) a bonded dog's care-scaled regen fires.")
                .defineInRange("regenIntervalTicks", 40, 1, 12000);
        REGEN_MAX_HEAL = b.comment("Health (HP) a fully-cared-for dog heals per regen interval; a run-down dog heals a fraction of this, or nothing.")
                .defineInRange("regenMaxHeal", 1.0, 0.0, 1024.0);
        REGEN_FED_WINDOW_TICKS = b.comment("A dog fed within this many ticks counts as recently fed for regen.")
                .defineInRange("regenFedWindowTicks", 6000, 0, 1728000);
        MEAL_DAILY_CAP = b.comment("Max XP the meal bucket can gain per day (0 = uncapped). Stops feed-spam.")
                .defineInRange("mealDailyCap", 120, 0, 100000);
        ACTIVITY_DAILY_CAP = b.comment("Max XP the activity bucket can gain per day (0 = uncapped).")
                .defineInRange("activityDailyCap", 120, 0, 100000);
        CRAVING_ROTATE_TICKS = b.comment("A craving left unmet this long rotates on its own.")
                .defineInRange("cravingRotateTicks", 6000, 0, 1728000);
        BOND_PER_EARN = b.comment("Bond gained whenever a dog earns from any care source.")
                .defineInRange("bondPerEarn", 1, 0, 100000);
        BOND_PER_CRAVING = b.comment("Extra bond gained when the earn satisfies the dog's current craving.")
                .defineInRange("bondPerCraving", 5, 0, 100000);
        TIME_TICK_INTERVAL = b.comment("How often (ticks) a party dog with an online owner earns companion-time XP.")
                .defineInRange("timeTickInterval", 200, 1, 1728000);
        TIME_TICK_XP = b.comment("Companion-time XP granted per time tick to a party dog at your side.")
                .defineInRange("timeTickXp", 1, 0, 1000);
        b.pop();

        b.push("patrol");
        ALERT_RADIUS = b.comment("Alert: radius (blocks) the dog watches for threats.")
                .defineInRange("alertRadius", 12, 4, 48);
        ALERT_CLOSE_DISTANCE = b.comment("Alert: a warned threat closing inside this distance triggers the single harassing lunge.")
                .defineInRange("alertCloseDistance", 4, 1, 16);
        ALERT_GROUP_SIZE = b.comment("Alert: this many threats at once reads as a group (forward stance).")
                .defineInRange("alertGroupSize", 3, 2, 16);
        ALERT_REWARN_TICKS = b.comment("Alert: how long (ticks) before the dog repeats a warning for the same threat class.")
                .defineInRange("alertRewarnTicks", 200, 20, 72000);
        ALERT_LUNGE_COOLDOWN_SECONDS = b.comment("Alert: cooldown (seconds) between harassing lunges.")
                .defineInRange("alertLungeCooldownSeconds", 8, 0, 3600);
        ALERT_CHIP_DAMAGE = b.comment("Alert: chip damage of the single harassing lunge — the only damage in the mod (design moat: no damage creep).")
                .defineInRange("alertChipDamage", 1.0, 0.0, 10.0);
        INTERCEPT_RADIUS = b.comment("Intercept: radius (blocks) the dog bodyblocks within.")
                .defineInRange("interceptRadius", 12, 4, 48);
        INTERCEPT_COOLDOWN_SECONDS = b.comment("Intercept: cooldown (seconds) between bodyblocks.")
                .defineInRange("interceptCooldownSeconds", 10, 0, 3600);
        HOLD_BREAK_HITS = b.comment("Take Hold: hits on the dog that break its pin.")
                .defineInRange("holdBreakHits", 2, 1, 20);
        NIGHT_WATCH_RADIUS = b.comment("Night watch: radius (blocks) around home a stationed patrol dog guards at night.")
                .defineInRange("nightWatchRadius", 16, 4, 64);
        b.pop();

        b.push("lead");
        LEAD_SPEED = b.comment("Lead: the guide dog's trot-ahead speed modifier.")
                .defineInRange("leadSpeed", 1.1, 0.1, 3.0);
        LEAD_LAG_DISTANCE = b.comment("Lead: the dog waits when the follower falls this many blocks behind.")
                .defineInRange("leadLagDistance", 10, 2, 64);
        LEAD_RESUME_DISTANCE = b.comment("Lead: the dog trots on once the follower closes back inside this distance.")
                .defineInRange("leadResumeDistance", 6, 1, 63);
        LEAD_ARRIVE_DISTANCE = b.comment("Lead: the guide is complete when the follower is this close to the waypoint.")
                .defineInRange("leadArriveDistance", 2.5, 0.5, 16.0);
        b.pop();

        b.push("working");
        FETCH_RADIUS = b.comment("Fetch: radius (blocks) the dog searches for the nearest item to retrieve.")
                .defineInRange("fetchRadius", 48, 4, 256);
        FETCH_RETURN_SPEED = b.comment("Fetch: the dog's movement speed modifier while retrieving.")
                .defineInRange("fetchReturnSpeed", 1.3, 0.1, 3.0);
        HERD_RADIUS = b.comment("Herd/Muster: radius (blocks) of animals the dog gathers per nudge tick.")
                .defineInRange("herdRadius", 20, 4, 64);
        HERD_DURATION_TICKS = b.comment("Herd: how long (ticks) a herd session runs before ending automatically.")
                .defineInRange("herdDurationTicks", 1200, 20, 72000);
        HERD_NUDGE_STRENGTH = b.comment("Herd/Muster: movement impulse applied to each animal per nudge tick.")
                .defineInRange("herdNudgeStrength", 0.18, 0.01, 2.0);
        b.pop();

        b.push("trail");
        SCOUT_RADIUS = b.comment("Scout: the tether — max distance (blocks) a scouting dog ranges from its anchor.")
                .defineInRange("scoutRadius", 24, 8, 64);
        SCOUT_DETECT_RADIUS = b.comment("Scout: 'something here' report radius around the scouting dog.")
                .defineInRange("scoutDetectRadius", 8, 2, 32);
        COURIER_SPEED = b.comment("Courier: off-screen travel speed (blocks per second) — ETA = distance / speed.")
                .defineInRange("courierSpeed", 8.0, 0.5, 64.0);
        COURIER_SPAWN_IN_DISTANCE = b.comment("Courier: the dog spawns in about this far from the recipient and visibly runs in.")
                .defineInRange("courierSpawnInDistance", 70, 8, 256);
        COURIER_OFFLINE_WAIT_TICKS = b.comment("Courier: how long (ticks) the dog waits for an offline recipient before heading home.")
                .defineInRange("courierOfflineWaitTicks", 200, 0, 1728000);
        WHISTLE_FRESH_TICKS = b.comment("Rescue whistle: how long (ticks) a blown whistle keeps a player findable.")
                .defineInRange("whistleFreshTicks", 24000, 200, 1728000);
        b.pop();

        SPEC = b.build();
    }

    /** XP required to go from level {@code n - 1} to level {@code n}. */
    public static int xpForLevel(int n) {
        return LevelCurve.xpForLevel(n, XP_CURVE_BASE.get(), XP_CURVE_STEP.get());
    }

    /**
     * Total career points granted by level {@code n} on the §5 points curve —
     * a full life lands exactly {@link Skills#fullLifeSpend()} at max level.
     */
    public static int pointsForLevel(int n) {
        return LevelCurve.cumulativePoints(n, MAX_LEVEL.get(), Skills.fullLifeSpend());
    }

    private GoodDogConfig() {}
}
