package com.newhaven.gooddog;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.UUIDUtil;

/**
 * A non-wolf registered companion slot — naturalist:bird, vanilla cat, etc.
 * The slot persists on the player ({@link ModAttachments#PET_ROSTER}) and outlives
 * the live entity UUID. The entity carries a back-pointer ({@link ModAttachments#PET_ID}).
 *
 * <p>Like {@link DogSlot}, a registered companion never truly dies: on fatal damage it
 * runs off ({@code status = AWAY}) and comes home at its owner's bed the next morning
 * ({@link Homecoming}). {@code returnDay} is the world day-index an AWAY companion is due
 * back on (-1 when HOME). {@code entityUuid} points at the live entity while HOME and is
 * cleared while AWAY.
 *
 * <p>{@code active} tracks whether this companion is actively following (not sitting).
 * Only active companions count toward the shared active-follower cap.
 */
public record PetSlot(UUID petId, String entityType, String name,
                      Optional<GlobalPos> home, Optional<UUID> entityUuid, boolean active,
                      DogStatus status, long returnDay) {

    public static final Codec<PetSlot> CODEC = RecordCodecBuilder.create(i -> i.group(
            UUIDUtil.CODEC.fieldOf("pet_id").forGetter(PetSlot::petId),
            Codec.STRING.fieldOf("entity_type").forGetter(PetSlot::entityType),
            Codec.STRING.optionalFieldOf("name", "").forGetter(PetSlot::name),
            GlobalPos.CODEC.optionalFieldOf("home").forGetter(PetSlot::home),
            UUIDUtil.CODEC.optionalFieldOf("entity_uuid").forGetter(PetSlot::entityUuid),
            Codec.BOOL.optionalFieldOf("active", true).forGetter(PetSlot::active),
            DogStatus.CODEC.optionalFieldOf("status", DogStatus.HOME).forGetter(PetSlot::status),
            Codec.LONG.optionalFieldOf("return_day", -1L).forGetter(PetSlot::returnDay)
    ).apply(i, PetSlot::new));

    /** A freshly registered companion: HOME, no home marker set yet, entity UUID known. */
    public static PetSlot fresh(UUID petId, String entityType, String name, UUID entityUuid,
                                boolean active) {
        return new PetSlot(petId, entityType, name, Optional.empty(), Optional.of(entityUuid),
                active, DogStatus.HOME, -1L);
    }

    public boolean isHome() {
        return status == DogStatus.HOME;
    }

    public boolean isAway() {
        return status == DogStatus.AWAY;
    }

    public PetSlot withHome(GlobalPos pos) {
        return new PetSlot(petId, entityType, name, Optional.of(pos), entityUuid, active,
                status, returnDay);
    }

    public PetSlot withName(String value) {
        return new PetSlot(petId, entityType, value, home, entityUuid, active, status, returnDay);
    }

    /** Ran off: flip to AWAY (never active while away) and clear the dead entity pointer. */
    public PetSlot awayUntil(long day) {
        return new PetSlot(petId, entityType, name, home, Optional.empty(), false,
                DogStatus.AWAY, day);
    }

    /** Came home: mark HOME, point at the freshly spawned entity, restart active. */
    public PetSlot cameHome(UUID newEntity) {
        return new PetSlot(petId, entityType, name, home, Optional.of(newEntity), true,
                DogStatus.HOME, -1L);
    }

    /** Clear the live entity back-pointer; also marks inactive (a gone pet holds no active slot). */
    public PetSlot cleared() {
        return new PetSlot(petId, entityType, name, home, Optional.empty(), false,
                status, returnDay);
    }

    /** Mark as actively following (not sitting). */
    public PetSlot activated() {
        return new PetSlot(petId, entityType, name, home, entityUuid, true, status, returnDay);
    }

    /** Mark as parked (sitting, not following). */
    public PetSlot parked() {
        return new PetSlot(petId, entityType, name, home, entityUuid, false, status, returnDay);
    }
}
