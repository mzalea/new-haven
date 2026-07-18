package com.newhaven.gooddog.trail;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;

/**
 * Persistent per-dog courier state (§5 C2): the binding (a point — bed or
 * bell — and/or a player who petted it) plus any travel in flight, so a
 * courier run survives a server restart. Travel phases: idle (arriveAt < 0),
 * waiting on an offline recipient (waitUntil >= 0), or traveling
 * (arriveAt >= 0, off-screen until the ETA lands).
 */
public record CourierState(Optional<BlockPos> boundPoint, Optional<UUID> boundPlayer,
                           Optional<BlockPos> origin, Optional<BlockPos> destination,
                           long arriveAt, long waitUntil) {

    public static final long IDLE = -1L;

    public static final CourierState DEFAULT = new CourierState(
            Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(), IDLE, IDLE);

    public static final Codec<CourierState> CODEC = RecordCodecBuilder.create(i -> i.group(
            BlockPos.CODEC.optionalFieldOf("bound_point").forGetter(CourierState::boundPoint),
            UUIDUtil.CODEC.optionalFieldOf("bound_player").forGetter(CourierState::boundPlayer),
            BlockPos.CODEC.optionalFieldOf("origin").forGetter(CourierState::origin),
            BlockPos.CODEC.optionalFieldOf("destination").forGetter(CourierState::destination),
            Codec.LONG.optionalFieldOf("arrive_at", IDLE).forGetter(CourierState::arriveAt),
            Codec.LONG.optionalFieldOf("wait_until", IDLE).forGetter(CourierState::waitUntil)
    ).apply(i, CourierState::new));

    public boolean traveling() {
        return arriveAt != IDLE;
    }

    public boolean waitingOffline() {
        return waitUntil != IDLE;
    }

    public CourierState withBoundPoint(Optional<BlockPos> value) {
        return new CourierState(value, boundPlayer, origin, destination, arriveAt, waitUntil);
    }

    public CourierState withBoundPlayer(Optional<UUID> value) {
        return new CourierState(boundPoint, value, origin, destination, arriveAt, waitUntil);
    }

    public CourierState departing(BlockPos from, BlockPos to, long arriveAtGameTime) {
        return new CourierState(boundPoint, boundPlayer,
                Optional.of(from), Optional.of(to), arriveAtGameTime, IDLE);
    }

    public CourierState waitingUntil(long gameTime) {
        return new CourierState(boundPoint, boundPlayer, origin, destination, IDLE, gameTime);
    }

    public CourierState idle() {
        return new CourierState(boundPoint, boundPlayer,
                Optional.empty(), Optional.empty(), IDLE, IDLE);
    }
}
