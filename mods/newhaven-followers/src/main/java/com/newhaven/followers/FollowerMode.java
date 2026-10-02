package com.newhaven.followers;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;

/**
 * What a follower is doing: walking with its owner ({@code PARTY}, counts toward
 * the party cap) or keeping to an area around its anchor ({@code STAY}). Sitting
 * is a pose a follower can hold in either mode, not a mode itself. Room for more
 * modes later (a roaming area, a post); an id this build doesn't know decodes as
 * {@code STAY} so a roster written by a newer build still loads.
 */
public enum FollowerMode implements StringRepresentable {
    PARTY("party"),
    STAY("stay");

    public static final Codec<FollowerMode> CODEC =
            Codec.STRING.xmap(FollowerMode::byIdOrStay, FollowerMode::getSerializedName);

    private final String id;

    FollowerMode(String id) {
        this.id = id;
    }

    public static FollowerMode byIdOrStay(String id) {
        for (FollowerMode mode : values()) {
            if (mode.id.equals(id)) {
                return mode;
            }
        }
        return STAY;
    }

    @Override
    public String getSerializedName() {
        return id;
    }
}
