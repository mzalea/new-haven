package com.newhaven.gooddog;

import net.minecraft.util.StringRepresentable;

/**
 * Where a Good Dog is: {@code HOME} (a live wolf in the world) or {@code AWAY}
 * (it ran off and will trot home the next morning). An AWAY dog still occupies
 * its owner's pack slot, so it counts toward the cap.
 */
public enum DogStatus implements StringRepresentable {
    HOME("home"),
    AWAY("away");

    public static final StringRepresentable.EnumCodec<DogStatus> CODEC =
            StringRepresentable.fromEnum(DogStatus::values);

    private final String id;

    DogStatus(String id) {
        this.id = id;
    }

    @Override
    public String getSerializedName() {
        return id;
    }
}
