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
 * {@code returnDay} is the world day-index an AWAY dog is due home on (-1 when HOME).
 * {@code active} is true when the dog is actively following (not parked/sitting); only
 * HOME+active dogs count toward the shared active-follower cap.
 */
public record DogSlot(UUID dogId, String name, Optional<GlobalPos> home,
                      DogStatus status, Optional<UUID> lastEntityUuid, long returnDay,
                      boolean active) {

    public static final Codec<DogSlot> CODEC = RecordCodecBuilder.create(i -> i.group(
            UUIDUtil.CODEC.fieldOf("dog_id").forGetter(DogSlot::dogId),
            Codec.STRING.optionalFieldOf("name", "").forGetter(DogSlot::name),
            GlobalPos.CODEC.optionalFieldOf("home").forGetter(DogSlot::home),
            DogStatus.CODEC.optionalFieldOf("status", DogStatus.HOME).forGetter(DogSlot::status),
            UUIDUtil.CODEC.optionalFieldOf("last_entity").forGetter(DogSlot::lastEntityUuid),
            Codec.LONG.optionalFieldOf("return_day", -1L).forGetter(DogSlot::returnDay),
            Codec.BOOL.optionalFieldOf("active", true).forGetter(DogSlot::active)
    ).apply(i, DogSlot::new));

    /** A freshly registered dog: HOME, pointing at its live entity. */
    public static DogSlot fresh(UUID dogId, String name, Optional<GlobalPos> home, UUID entity,
                                boolean active) {
        return new DogSlot(dogId, name, home, DogStatus.HOME, Optional.of(entity), -1L, active);
    }

    public boolean isHome() {
        return status == DogStatus.HOME;
    }

    public boolean isAway() {
        return status == DogStatus.AWAY;
    }

    /** Flip to AWAY; away dogs are never active followers. */
    public DogSlot awayUntil(long day) {
        return new DogSlot(dogId, name, home, DogStatus.AWAY, lastEntityUuid, day, false);
    }

    /** Dog returned home: mark HOME and restart as active (following). */
    public DogSlot cameHome(UUID newEntity) {
        return new DogSlot(dogId, name, home, DogStatus.HOME, Optional.of(newEntity), -1L, true);
    }

    public DogSlot withName(String value) {
        return new DogSlot(dogId, value, home, status, lastEntityUuid, returnDay, active);
    }

    public DogSlot withHome(GlobalPos pos) {
        return new DogSlot(dogId, name, Optional.of(pos), status, lastEntityUuid, returnDay, active);
    }

    /** Mark as actively following (not sitting). */
    public DogSlot activated() {
        return new DogSlot(dogId, name, home, status, lastEntityUuid, returnDay, true);
    }

    /** Mark as parked (sitting, not following). */
    public DogSlot parked() {
        return new DogSlot(dogId, name, home, status, lastEntityUuid, returnDay, false);
    }
}
