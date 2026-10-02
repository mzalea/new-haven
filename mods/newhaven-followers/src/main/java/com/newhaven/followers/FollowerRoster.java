package com.newhaven.followers;

import com.mojang.serialization.Codec;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * A player's followers: the authoritative list of their slots. Stored as a
 * per-player attachment ({@link FollowerAttachments#ROSTER}, {@code copyOnDeath})
 * so it survives death, logout and restart. Immutable: mutators return a new
 * roster the caller writes back with {@code player.setData(...)}; every write
 * goes through {@link Roster}.
 */
public record FollowerRoster(List<FollowerSlot> slots) {

    public static final FollowerRoster EMPTY = new FollowerRoster(List.of());

    public static final Codec<FollowerRoster> CODEC =
            FollowerSlot.CODEC.listOf().xmap(FollowerRoster::new, FollowerRoster::slots);

    /** Every follower the player owns, home or away, party or staying. */
    public int count() {
        return slots.size();
    }

    /** Followers walking with the owner right now. This is what the cap limits. */
    public int partyCount() {
        return (int) slots.stream().filter(FollowerSlot::inParty).count();
    }

    public long awayCount() {
        return slots.stream().filter(FollowerSlot::isAway).count();
    }

    public Optional<FollowerSlot> byId(UUID id) {
        return slots.stream().filter(s -> s.id().equals(id)).findFirst();
    }

    public Optional<FollowerSlot> byEntity(UUID entityUuid) {
        return slots.stream()
                .filter(s -> s.entityUuid().map(u -> u.equals(entityUuid)).orElse(false))
                .findFirst();
    }

    public Optional<FollowerSlot> byName(String name) {
        return slots.stream().filter(s -> s.name().equalsIgnoreCase(name)).findFirst();
    }

    /** Upsert by id. */
    public FollowerRoster withSlot(FollowerSlot slot) {
        List<FollowerSlot> next = new ArrayList<>(slots.size() + 1);
        boolean replaced = false;
        for (FollowerSlot s : slots) {
            if (s.id().equals(slot.id())) {
                next.add(slot);
                replaced = true;
            } else {
                next.add(s);
            }
        }
        if (!replaced) {
            next.add(slot);
        }
        return new FollowerRoster(List.copyOf(next));
    }

    public FollowerRoster without(UUID id) {
        List<FollowerSlot> next = new ArrayList<>(slots.size());
        for (FollowerSlot s : slots) {
            if (!s.id().equals(id)) {
                next.add(s);
            }
        }
        return new FollowerRoster(List.copyOf(next));
    }
}
