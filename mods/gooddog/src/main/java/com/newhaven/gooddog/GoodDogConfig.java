package com.newhaven.gooddog;

import net.neoforged.neoforge.common.ModConfigSpec;

public final class GoodDogConfig {
    public static final ModConfigSpec SPEC;

    public static final ModConfigSpec.IntValue MAX_DOGS;
    public static final ModConfigSpec.DoubleValue REVIVE_HEALTH;
    public static final ModConfigSpec.BooleanValue FEED_NO_BREED;

    public static final ModConfigSpec.DoubleValue FOLLOW_SPEED;
    public static final ModConfigSpec.DoubleValue FOLLOW_RANGE;
    public static final ModConfigSpec.DoubleValue STEP_HEIGHT;
    public static final ModConfigSpec.DoubleValue LOOKAHEAD_TICKS;
    public static final ModConfigSpec.DoubleValue MAX_PREDICT;
    public static final ModConfigSpec.DoubleValue STANDOFF;
    public static final ModConfigSpec.DoubleValue SPREAD;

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
        FEED_NO_BREED = b.comment(
                "When true, feeding a registered companion (Good Dog, tracked cat/bird)",
                "still heals it but never puts it into love mode, so you can feed your",
                "companions freely without breeding a litter. Untracked animals are",
                "unaffected and breed normally.")
                .define("feedNoBreed", true);
        b.pop();

        // Applied only to registered Good Dogs.
        b.push("follow");
        FOLLOW_SPEED = b.comment(
                "A Good Dog's movement speed (vanilla wolf is 0.30; a sprinting player is",
                "~0.34). 0.35 keeps a companion just ahead of a sprinter so it closes gaps",
                "without the old 0.5 overshoot that caused the sprint-there-and-back spazzing.")
                .defineInRange("movementSpeed", 0.35, 0.05, 2.0);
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
        STANDOFF = b.comment(
                "Personal-space radius in blocks. A companion holds position once it is this",
                "close to its follow spot instead of crowding the owner, and only re-engages",
                "when the owner walks off. Larger = more space, calmer when you stand still.")
                .defineInRange("standoff", 2.5, 0.5, 12.0);
        SPREAD = b.comment(
                "How far apart, in blocks, multiple active companions fan out around the",
                "owner so they don't stack on one spot. 0 disables spreading (all aim at",
                "the owner). Each companion gets its own slot on a ring of this radius.")
                .defineInRange("spread", 2.0, 0.0, 8.0);
        b.pop();

        SPEC = b.build();
    }

    private GoodDogConfig() {}
}
