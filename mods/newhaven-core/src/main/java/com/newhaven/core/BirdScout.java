package com.newhaven.core;

import java.util.Set;

/**
 * Pure decision + formatting logic for the bird scout, split from the entity/event wiring so it unit-tests
 * without booting Minecraft (mirrors the {@code GrappleCooldown} / {@code Catchup} split).
 */
public final class BirdScout {

    private BirdScout() {}

    /**
     * Naturalist land predators that attack players but are registered {@code MobCategory.CREATURE}
     * (verified in the mod jar) — a {@code MONSTER}-only filter would silently miss them. Matched by id
     * (no Naturalist dependency); edit to extend. Passive Naturalist animals and ostrich are excluded.
     */
    private static final Set<String> PREDATOR_IDS = Set.of(
            "naturalist:bear",
            "naturalist:black_bear",
            "naturalist:alligator",
            "naturalist:lion",
            "naturalist:tiger",
            "naturalist:komodo_dragon",
            "naturalist:snake",
            "naturalist:boar",
            "naturalist:vulture",
            "naturalist:hippo",
            "naturalist:rhino",
            "naturalist:elephant",
            "naturalist:desert_scorpion",
            "naturalist:jungle_scorpion");

    public static boolean isPredatorId(String entityId) {
        return PREDATOR_IDS.contains(entityId);
    }

    /** A threat is any hostile {@code MONSTER} or a curated Naturalist predator (see {@link #PREDATOR_IDS}). */
    public static boolean isThreat(boolean monsterCategory, String entityId) {
        return monsterCategory || isPredatorId(entityId);
    }

    /**
     * Next tick a scan may run: the short interval while quiet, or the longer cooldown right after an alert
     * (the "ping then hold" behavior). Floored at one tick so a mis-set 0 can't busy-loop every tick.
     */
    public static long nextScanTick(long now, boolean alerted, int intervalTicks, int cooldownTicks) {
        return now + Math.max(1, alerted ? cooldownTicks : intervalTicks);
    }

    /**
     * 8-point compass bearing for a horizontal delta, owner-toward-threat. Minecraft axes: north is
     * {@code -Z}, east {@code +X}; bearings increase clockwise from north.
     */
    public static String direction(double dx, double dz) {
        double angle = Math.toDegrees(Math.atan2(dx, -dz));
        if (angle < 0) {
            angle += 360.0;
        }
        String[] points = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};
        int index = (int) Math.floor(((angle + 22.5) % 360.0) / 45.0);
        return points[index];
    }

    /** The owner-facing action-bar line. Plain and em-dash-free to match the server voice. */
    public static String pingText(int count, int nearestBlocks, String direction) {
        String threats = count == 1 ? "1 threat" : count + " threats";
        return "Scout: " + threats + " near. Nearest " + nearestBlocks + " blocks " + direction + ".";
    }
}
