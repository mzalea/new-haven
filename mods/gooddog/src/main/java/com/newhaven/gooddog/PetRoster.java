package com.newhaven.gooddog;

import com.mojang.serialization.Codec;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * A player's roster of non-wolf registered companions (naturalist:bird, vanilla cat). Mirrors
 * {@link DogRoster} — immutable, codec-serialized, mutators return a new roster.
 */
public record PetRoster(List<PetSlot> slots) {

    public static final PetRoster EMPTY = new PetRoster(List.of());

    public static final Codec<PetRoster> CODEC =
            PetSlot.CODEC.listOf().xmap(PetRoster::new, PetRoster::slots);

    public int count() {
        return slots.size();
    }

    /** Count of companions actively following (not sitting). */
    public int countActive() {
        return (int) slots.stream().filter(PetSlot::active).count();
    }

    public Optional<PetSlot> byId(UUID petId) {
        return slots.stream().filter(s -> s.petId().equals(petId)).findFirst();
    }

    public Optional<PetSlot> byEntity(UUID entityUuid) {
        return slots.stream()
                .filter(s -> s.entityUuid().map(u -> u.equals(entityUuid)).orElse(false))
                .findFirst();
    }

    /** Upsert by petId. */
    public PetRoster withSlot(PetSlot slot) {
        List<PetSlot> next = new ArrayList<>(slots.size() + 1);
        boolean replaced = false;
        for (PetSlot s : slots) {
            if (s.petId().equals(slot.petId())) {
                next.add(slot);
                replaced = true;
            } else {
                next.add(s);
            }
        }
        if (!replaced) {
            next.add(slot);
        }
        return new PetRoster(List.copyOf(next));
    }

    public PetRoster without(UUID petId) {
        List<PetSlot> next = new ArrayList<>(slots.size());
        for (PetSlot s : slots) {
            if (!s.petId().equals(petId)) {
                next.add(s);
            }
        }
        return new PetRoster(List.copyOf(next));
    }
}
