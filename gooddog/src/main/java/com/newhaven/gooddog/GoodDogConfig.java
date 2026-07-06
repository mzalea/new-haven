package com.newhaven.gooddog;

import java.util.List;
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

    public static final ModConfigSpec.IntValue CROP_WARDEN_RADIUS;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> CROP_WARDEN_MOBS;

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

        b.push("skills");
        CROP_WARDEN_RADIUS = b.comment("Crop Warden: radius (blocks) the dog watches for crop pests.")
                .defineInRange("cropWardenRadius", 16, 4, 48);
        CROP_WARDEN_MOBS = b.comment("Crop Warden: entity ids the dog scares away from farmland.")
                .defineListAllowEmpty("cropWardenMobs",
                        List.of("minecraft:rabbit", "minecraft:fox"),
                        () -> "minecraft:rabbit",
                        o -> o instanceof String s && s.contains(":"));
        b.pop();

        SPEC = b.build();
    }

    /** XP required to go from level {@code n - 1} to level {@code n}. */
    public static int xpForLevel(int n) {
        return LevelCurve.xpForLevel(n, XP_CURVE_BASE.get(), XP_CURVE_STEP.get());
    }

    private GoodDogConfig() {}
}
