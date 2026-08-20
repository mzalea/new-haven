package com.newhaven.gooddog;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.core.BlockPos;

/**
 * Immutable per-dog state, stored as a data attachment on the Wolf entity
 * (server-authoritative; survives save/load). A "Good Dog" is a tamed wolf the
 * player has registered: registration marks it as tracked and records a home
 * spot. When a registered dog dies it leaves a keepsake collar; the collar
 * brings it back near that home.
 */
public record DogState(boolean registered, Optional<BlockPos> home) {

    public static final DogState DEFAULT = new DogState(false, Optional.empty());

    public static final Codec<DogState> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.BOOL.optionalFieldOf("registered", false).forGetter(DogState::registered),
            BlockPos.CODEC.optionalFieldOf("home").forGetter(DogState::home)
    ).apply(i, DogState::new));

    public DogState withRegistered(boolean value) {
        return new DogState(value, home);
    }

    public DogState withHome(Optional<BlockPos> value) {
        return new DogState(registered, value);
    }
}
