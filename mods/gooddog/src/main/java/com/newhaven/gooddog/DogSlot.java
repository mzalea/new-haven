package com.newhaven.gooddog;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.UUIDUtil;

/**
 * One dog's slot in a player's pack — the authoritative identity that outlives
 * the wolf entity. {@code dogId} is stable across a runaway/return; the live
 * Wolf carries a {@code DOG_ID} back-pointer ({@link ModAttachments}). Mirrors
 * hearthfolk's {@code Resident} (stable residentId + mutable entityUuid).
 *
 * <p>{@code home} is a {@link GlobalPos} so it stays dimension-correct.
 * {@code returnDay} is the world day-index an AWAY dog is due home on (-1 when
 * HOME).
 */
public record DogSlot(UUID dogId, String name, Optional<GlobalPos> home,
                      DogStatus status, Optional<UUID> lastEntityUuid, long returnDay) {

    public static final Codec<DogSlot> CODEC = RecordCodecBuilder.create(i -> i.group(
            UUIDUtil.CODEC.fieldOf("dog_id").forGetter(DogSlot::dogId),
            Codec.STRING.optionalFieldOf("name", "").forGetter(DogSlot::name),
            GlobalPos.CODEC.optionalFieldOf("home").forGetter(DogSlot::home),
            DogStatus.CODEC.optionalFieldOf("status", DogStatus.HOME).forGetter(DogSlot::status),
            UUIDUtil.CODEC.optionalFieldOf("last_entity").forGetter(DogSlot::lastEntityUuid),
            Codec.LONG.optionalFieldOf("return_day", -1L).forGetter(DogSlot::returnDay)
    ).apply(i, DogSlot::new));

    /** A freshly registered dog: HOME, pointing at its live entity. */
    public static DogSlot fresh(UUID dogId, String name, Optional<GlobalPos> home, UUID entity) {
        return new DogSlot(dogId, name, home, DogStatus.HOME, Optional.of(entity), -1L);
    }

    public boolean isHome() {
        return status == DogStatus.HOME;
    }

    public boolean isAway() {
        return status == DogStatus.AWAY;
    }

    public DogSlot awayUntil(long day) {
        return new DogSlot(dogId, name, home, DogStatus.AWAY, lastEntityUuid, day);
    }

    public DogSlot cameHome(UUID newEntity) {
        return new DogSlot(dogId, name, home, DogStatus.HOME, Optional.of(newEntity), -1L);
    }

    public DogSlot withHome(Optional<GlobalPos> value) {
        return new DogSlot(dogId, name, value, status, lastEntityUuid, returnDay);
    }

    public DogSlot withName(String value) {
        return new DogSlot(dogId, value, home, status, lastEntityUuid, returnDay);
    }
}
