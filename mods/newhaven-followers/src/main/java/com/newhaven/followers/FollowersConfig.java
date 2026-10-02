package com.newhaven.followers;

import net.neoforged.neoforge.common.ModConfigSpec;

public final class FollowersConfig {
    public static final ModConfigSpec SPEC;

    public static final ModConfigSpec.IntValue MAX_PARTY;
    public static final ModConfigSpec.DoubleValue REVIVE_HEALTH;
    public static final ModConfigSpec.IntValue STAY_RADIUS;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();

        b.push("party");
        MAX_PARTY = b.comment(
                "How many followers can walk with a player at once.",
                "There is no limit on how many a player owns; the rest stay where they are left.")
                .defineInRange("maxParty", 3, 1, 64);
        REVIVE_HEALTH = b.comment(
                "Health (HP; 2 = one heart) a follower comes home with after running away.",
                "Feed it to heal it back up.")
                .defineInRange("reviveHealth", 2.0, 1.0, 1024.0);
        b.pop();

        b.push("stay");
        STAY_RADIUS = b.comment(
                "How far (blocks) a staying follower may wander from the spot it was told to stay at",
                "before it walks back.")
                .defineInRange("stayRadius", 8, 2, 64);
        b.pop();

        SPEC = b.build();
    }

    private FollowersConfig() {}
}
