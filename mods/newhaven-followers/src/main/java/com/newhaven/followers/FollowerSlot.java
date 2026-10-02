package com.newhaven.followers;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;

/**
 * One follower's slot on its owner's roster: the identity that outlives the
 * entity. {@code id} is stable across a runaway and return; the live entity
 * carries a {@link FollowerLink} back-pointer.
 *
 * <p>{@code entityType} is the registry id the follower is re-created from.
 * {@code anchor} is where a {@code STAY} follower keeps to. {@code returnDay} is
 * the world day an AWAY follower is due home on (-1 when HOME). {@code body} is
 * the entity's full saved data (same UUID, coat, collar, armor, everything) taken
 * as it ran off, so the one that comes home is the same animal; empty while HOME.
 */
public record FollowerSlot(UUID id, String entityType, String name, FollowerMode mode,
                           Optional<GlobalPos> anchor, FollowerStatus status,
                           Optional<UUID> entityUuid, long returnDay,
                           Optional<CompoundTag> body) {

    public static final Codec<FollowerSlot> CODEC = RecordCodecBuilder.create(i -> i.group(
            UUIDUtil.CODEC.fieldOf("id").forGetter(FollowerSlot::id),
            Codec.STRING.optionalFieldOf("entity_type", "minecraft:wolf").forGetter(FollowerSlot::entityType),
            Codec.STRING.optionalFieldOf("name", "").forGetter(FollowerSlot::name),
            FollowerMode.CODEC.optionalFieldOf("mode", FollowerMode.STAY).forGetter(FollowerSlot::mode),
            GlobalPos.CODEC.optionalFieldOf("anchor").forGetter(FollowerSlot::anchor),
            FollowerStatus.CODEC.optionalFieldOf("status", FollowerStatus.HOME).forGetter(FollowerSlot::status),
            UUIDUtil.CODEC.optionalFieldOf("entity").forGetter(FollowerSlot::entityUuid),
            Codec.LONG.optionalFieldOf("return_day", -1L).forGetter(FollowerSlot::returnDay),
            CompoundTag.CODEC.optionalFieldOf("body").forGetter(FollowerSlot::body)
    ).apply(i, FollowerSlot::new));

    /** A freshly registered follower: HOME, pointing at its live entity. */
    public static FollowerSlot fresh(UUID id, String entityType, String name, FollowerMode mode,
                                     GlobalPos anchor, UUID entity) {
        return new FollowerSlot(id, entityType, name, mode, Optional.of(anchor), FollowerStatus.HOME,
                Optional.of(entity), -1L, Optional.empty());
    }

    public boolean isHome() {
        return status == FollowerStatus.HOME;
    }

    public boolean isAway() {
        return status == FollowerStatus.AWAY;
    }

    /** In the party: home and walking with the owner. Only these count toward the cap. */
    public boolean inParty() {
        return isHome() && mode == FollowerMode.PARTY;
    }

    public FollowerSlot withMode(FollowerMode value, Optional<GlobalPos> anchorAt) {
        return new FollowerSlot(id, entityType, name, value, anchorAt, status, entityUuid, returnDay, body);
    }

    public FollowerSlot withName(String value) {
        return new FollowerSlot(id, entityType, value, mode, anchor, status, entityUuid, returnDay, body);
    }

    /** Ran off: AWAY until {@code day}, carrying its saved body. Keeps its mode for the record. */
    public FollowerSlot awayUntil(long day, Optional<CompoundTag> snapshot) {
        return new FollowerSlot(id, entityType, name, mode, anchor, FollowerStatus.AWAY, entityUuid, day, snapshot);
    }

    /** Came home: HOME, staying at the bed it arrived on, body no longer needed. */
    public FollowerSlot cameHome(UUID newEntity, GlobalPos bed) {
        return new FollowerSlot(id, entityType, name, FollowerMode.STAY, Optional.of(bed), FollowerStatus.HOME,
                Optional.of(newEntity), -1L, Optional.empty());
    }

    /** The link a live entity of this slot should carry. */
    public FollowerLink link() {
        return new FollowerLink(id, mode, anchor);
    }
}
