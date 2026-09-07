package com.newhaven.gooddog;

import net.neoforged.neoforge.common.ModConfigSpec;

public final class GoodDogConfig {
    public static final ModConfigSpec SPEC;

    public static final ModConfigSpec.IntValue MAX_DOGS;
    public static final ModConfigSpec.DoubleValue REVIVE_HEALTH;

    public static final ModConfigSpec.DoubleValue FOLLOW_SPEED;
    public static final ModConfigSpec.DoubleValue FOLLOW_RANGE;
    public static final ModConfigSpec.DoubleValue STEP_HEIGHT;
    public static final ModConfigSpec.DoubleValue LOOKAHEAD_TICKS;
    public static final ModConfigSpec.DoubleValue MAX_PREDICT;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();

        b.push("pack");
        MAX_DOGS = b.comment(
                "How many dogs a player can keep. Taming beyond this is refused.",
                "Dogs that have run away still count until they come home.")
                .defineInRange("maxDogs", 3, 1, 64);
        REVIVE_HEALTH = b.comment(
                "Health (HP; 2 = one heart) a dog comes home with after running away.",
                "Feed it any meat to heal it back up.")
                .defineInRange("reviveHealth", 2.0, 1.0, 1024.0);
        b.pop();

        // Applied only to registered Good Dogs.
        b.push("follow");
        FOLLOW_SPEED = b.comment(
                "A Good Dog's movement speed (vanilla wolf is 0.30). Higher lets it",
                "out-pace a sprinting owner to close a gap instead of falling behind.")
                .defineInRange("movementSpeed", 0.5, 0.05, 2.0);
        FOLLOW_RANGE = b.comment(
                "A Good Dog's pathfinding range in blocks (vanilla wolf is 16).")
                .defineInRange("followRange", 48.0, 8.0, 128.0);
        STEP_HEIGHT = b.comment(
                "How tall a step a Good Dog auto-climbs (vanilla is 0.6). 1.25 lets it",
                "walk up a single block/slab without stalling on terrain.")
                .defineInRange("stepHeight", 1.25, 0.5, 2.0);
        LOOKAHEAD_TICKS = b.comment(
                "How many ticks ahead the dog aims for where the owner is heading, so it",
                "cuts the corner on a turn instead of chasing the owner's old spot.",
                "0 disables anticipation (aim straight at the owner). 20 ticks = 1 s.")
                .defineInRange("lookaheadTicks", 10.0, 0.0, 40.0);
        MAX_PREDICT = b.comment(
                "Ceiling in blocks on how far ahead of the owner the aim may lead. Bounds",
                "a speed spike (mount, elytra, knockback) from flinging the aim away.")
                .defineInRange("maxPredictBlocks", 5.0, 0.0, 32.0);
        b.pop();

        SPEC = b.build();
    }

    private GoodDogConfig() {}
}
