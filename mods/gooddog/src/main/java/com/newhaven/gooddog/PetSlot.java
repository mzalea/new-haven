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
 * <p>Unlike {@link DogSlot}, there is no runaway/homecoming mechanic: non-wolf pets
 * die normally. {@code entityUuid} is cleared on death; the slot then counts as a
 * dead companion until the owner dismisses it.
 *
 * <p>{@code active} tracks whether this companion is actively following (not sitting).
 * Only active companions count toward the shared active-follower cap.
 */
public record PetSlot(UUID petId, String entityType, String name,
                      Optional<GlobalPos> home, Optional<UUID> entityUuid, boolean active) {

    public static final Codec<PetSlot> CODEC = RecordCodecBuilder.create(i -> i.group(
            UUIDUtil.CODEC.fieldOf("pet_id").forGetter(PetSlot::petId),
            Codec.STRING.fieldOf("entity_type").forGetter(PetSlot::entityType),
            Codec.STRING.optionalFieldOf("name", "").forGetter(PetSlot::name),
            GlobalPos.CODEC.optionalFieldOf("home").forGetter(PetSlot::home),
            UUIDUtil.CODEC.optionalFieldOf("entity_uuid").forGetter(PetSlot::entityUuid),
            Codec.BOOL.optionalFieldOf("active", true).forGetter(PetSlot::active)
    ).apply(i, PetSlot::new));

    /** A freshly registered companion: no home set yet, entity UUID known. */
    public static PetSlot fresh(UUID petId, String entityType, String name, UUID entityUuid,
                                boolean active) {
        return new PetSlot(petId, entityType, name, Optional.empty(), Optional.of(entityUuid), active);
    }

    public PetSlot withHome(GlobalPos pos) {
        return new PetSlot(petId, entityType, name, Optional.of(pos), entityUuid, active);
    }

    /** Clear the live entity back-pointer; also marks inactive since a dead pet holds no active slot. */
    public PetSlot cleared() {
        return new PetSlot(petId, entityType, name, home, Optional.empty(), false);
    }

    /** Mark as actively following (not sitting). */
    public PetSlot activated() {
        return new PetSlot(petId, entityType, name, home, entityUuid, true);
    }

    /** Mark as parked (sitting, not following). */
    public PetSlot parked() {
        return new PetSlot(petId, entityType, name, home, entityUuid, false);
    }
}
