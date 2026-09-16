package com.newhaven.gooddog;

import net.neoforged.neoforge.common.ModConfigSpec;

public final class GoodDogConfig {
    public static final ModConfigSpec SPEC;

    public static final ModConfigSpec.IntValue MAX_DOGS;
    public static final ModConfigSpec.DoubleValue REVIVE_HEALTH;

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

        SPEC = b.build();
    }

    private GoodDogConfig() {}
}
