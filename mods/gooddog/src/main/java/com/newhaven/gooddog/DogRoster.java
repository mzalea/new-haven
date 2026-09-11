package com.newhaven.gooddog;

import com.mojang.serialization.Codec;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * A player's pack: the authoritative list of their dog slots. Stored as a
 * per-player attachment ({@link ModAttachments#DOG_ROSTER}, {@code copyOnDeath})
 * so it survives death, logout, and restart and rides the player across
 * dimensions. Immutable — mutators return a new roster the caller writes back
 * with {@code player.setData(...)} (all writes funnel through {@link PackRoster}).
 */
public record DogRoster(List<DogSlot> slots) {

    public static final DogRoster EMPTY = new DogRoster(List.of());

    public static final Codec<DogRoster> CODEC =
            DogSlot.CODEC.listOf().xmap(DogRoster::new, DogRoster::slots);

    /** Total registered dogs (HOME + AWAY). */
    public int count() {
        return slots.size();
    }

    /** Count of dogs actively following (HOME and not parked/sitting). */
    public long countActive() {
        return slots.stream().filter(s -> s.isHome() && s.active()).count();
    }

    public long homeCount() {
        return slots.stream().filter(DogSlot::isHome).count();
    }

    public long awayCount() {
        return slots.stream().filter(DogSlot::isAway).count();
    }

    public Optional<DogSlot> byId(UUID dogId) {
        return slots.stream().filter(s -> s.dogId().equals(dogId)).findFirst();
    }

    public Optional<DogSlot> byEntity(UUID entityUuid) {
        return slots.stream()
                .filter(s -> s.lastEntityUuid().map(u -> u.equals(entityUuid)).orElse(false))
                .findFirst();
    }

    /** Upsert by dogId. */
    public DogRoster withSlot(DogSlot slot) {
        List<DogSlot> next = new ArrayList<>(slots.size() + 1);
        boolean replaced = false;
        for (DogSlot s : slots) {
            if (s.dogId().equals(slot.dogId())) {
                next.add(slot);
                replaced = true;
            } else {
                next.add(s);
            }
        }
        if (!replaced) {
            next.add(slot);
        }
        return new DogRoster(List.copyOf(next));
    }

    public DogRoster without(UUID dogId) {
        List<DogSlot> next = new ArrayList<>(slots.size());
        for (DogSlot s : slots) {
            if (!s.dogId().equals(dogId)) {
                next.add(s);
            }
        }
        return new DogRoster(List.copyOf(next));
    }
}
