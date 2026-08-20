package com.newhaven.gooddog;

import net.neoforged.neoforge.common.ModConfigSpec;

public final class GoodDogConfig {
    public static final ModConfigSpec SPEC;

    public static final ModConfigSpec.DoubleValue REVIVE_HEALTH;
    public static final ModConfigSpec.IntValue HOME_REVIVE_RADIUS;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();

        b.push("revival");
        REVIVE_HEALTH = b.comment(
                "Health (HP; 2 = one heart) a dog revives with from its keepsake collar.",
                "Feed it any meat to heal it back up.")
                .defineInRange("reviveHealth", 2.0, 1.0, 1024.0);
        HOME_REVIVE_RADIUS = b.comment(
                "How close (blocks) to a dog's home you must be to revive it from its collar.",
                "0 lets you revive anywhere.")
                .defineInRange("homeReviveRadius", 16, 0, 512);
        b.pop();

        SPEC = b.build();
    }

    private GoodDogConfig() {}
}
