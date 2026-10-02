package com.newhaven.followers;

import net.minecraft.util.StringRepresentable;

/**
 * Where a follower is: {@code HOME} (a live entity in the world) or {@code AWAY}
 * (it ran off and is due home at first light). An AWAY follower keeps its slot
 * but never counts toward the party cap.
 */
public enum FollowerStatus implements StringRepresentable {
    HOME("home"),
    AWAY("away");

    public static final StringRepresentable.EnumCodec<FollowerStatus> CODEC =
            StringRepresentable.fromEnum(FollowerStatus::values);

    private final String id;

    FollowerStatus(String id) {
        this.id = id;
    }

    @Override
    public String getSerializedName() {
        return id;
    }
}
