package com.newhaven.core;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory record of which birds are actively scouting, for whom, and until when. Deliberately NOT
 * serialized: a deployment is a live, deliberate action, so it evaporates on relog and on restart — the
 * product rule "deployment resets on relog" falls straight out of keeping this state off disk (logout
 * also clears it eagerly via {@link #clearOwner}). Keyed by bird UUID so an owner can have several birds
 * out at once. Mirrors gooddog's in-memory per-owner prompt map.
 */
public final class BirdScoutRegistry {

    private BirdScoutRegistry() {}

    private record Deployment(UUID owner, long until) {}

    private static final Map<UUID, Deployment> BY_BIRD = new ConcurrentHashMap<>();

    /** Arm (or re-arm) a bird as scouting for {@code ownerId} until game time {@code until}. */
    public static void deploy(UUID birdId, UUID ownerId, long until) {
        BY_BIRD.put(birdId, new Deployment(ownerId, until));
    }

    /**
     * The owner this bird is scouting for right now, or {@code null} if it is not deployed or its window
     * has lapsed. A lapsed entry is dropped as it is read, so the map self-prunes as birds are ticked.
     */
    public static UUID activeOwner(UUID birdId, long now) {
        Deployment d = BY_BIRD.get(birdId);
        if (d == null) {
            return null;
        }
        if (now >= d.until()) {
            BY_BIRD.remove(birdId, d);
            return null;
        }
        return d.owner();
    }

    /** Forget a single bird's deployment (e.g. it died or left the world). */
    public static void clear(UUID birdId) {
        BY_BIRD.remove(birdId);
    }

    /** Drop every deployment owned by this player — called on logout so a relog starts undeployed. */
    public static void clearOwner(UUID ownerId) {
        BY_BIRD.values().removeIf(d -> d.owner().equals(ownerId));
    }

    // --- test seams ---
    static int size() {
        return BY_BIRD.size();
    }

    static void clearAll() {
        BY_BIRD.clear();
    }
}
