package com.newhaven.core;

import java.util.EnumSet;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.phys.AABB;

/**
 * Makes a thrasher (Upgrade Aquatic) hunt a PLAYER-OCCUPIED vanilla boat / chest boat: swim to it and
 * ram the rider out into the water, where the thrasher's own sonar grab then takes over. The boat is
 * left intact and floats free. Attached to thrashers at spawn by {@link ThrasherBoatEvents} (matched by
 * entity-type id, so newhaven-core needs no compile dependency on Upgrade Aquatic).
 *
 * <p>Small Ships use their own entity classes (not {@link Boat}), so they are never seen here — the
 * "not Small Ships" requirement is automatic. Vanilla chest boats extend {@link Boat} and ARE included.
 */
public final class ThrasherBoatHuntGoal extends Goal {

    /** Blocks: eject the rider once the thrasher is at least this close to the boat. */
    private static final double RAM_DISTANCE = 2.6;

    private final Mob thrasher;
    private Boat target;

    public ThrasherBoatHuntGoal(Mob thrasher) {
        this.thrasher = thrasher;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    private static boolean occupiedByPlayer(Boat boat) {
        return boat.isAlive() && boat.getPassengers().stream().anyMatch(p -> p instanceof Player);
    }

    @Override
    public boolean canUse() {
        if (!NewHavenCoreConfig.THRASHER_BOAT_HUNT_ENABLED.get() || ThrasherDolphinEvents.isRepelled(thrasher)) {
            return false;
        }
        double range = NewHavenCoreConfig.THRASHER_BOAT_HUNT_RANGE.get();
        AABB box = thrasher.getBoundingBox().inflate(range);
        Boat nearest = null;
        double best = Double.MAX_VALUE;
        for (Boat boat : thrasher.level().getEntitiesOfClass(Boat.class, box, ThrasherBoatHuntGoal::occupiedByPlayer)) {
            double d = thrasher.distanceToSqr(boat);
            if (d < best) {
                best = d;
                nearest = boat;
            }
        }
        this.target = nearest;
        return nearest != null;
    }

    @Override
    public boolean canContinueToUse() {
        return target != null
                && occupiedByPlayer(target)
                && NewHavenCoreConfig.THRASHER_BOAT_HUNT_ENABLED.get()
                && !ThrasherDolphinEvents.isRepelled(thrasher);
    }

    @Override
    public void start() {
        charge();
    }

    @Override
    public void stop() {
        this.target = null;
        thrasher.getNavigation().stop();
    }

    @Override
    public void tick() {
        if (target == null || ThrasherDolphinEvents.isRepelled(thrasher)) {
            stop();
            return;
        }
        thrasher.getLookControl().setLookAt(target);
        if (thrasher.getNavigation().isDone()) {
            charge();
        }
        if (thrasher.distanceToSqr(target) <= RAM_DISTANCE * RAM_DISTANCE) {
            // Ram: tip the riders out into the water. The thrasher's own sonar grab hunts the
            // freshly-dumped swimmer next; the boat itself is left intact.
            Player rider = target.getPassengers().stream()
                    .filter(Player.class::isInstance).map(Player.class::cast).findFirst().orElse(null);
            target.ejectPassengers();
            if (rider != null) {
                thrasher.setTarget(rider);
            }
            this.target = null;
        }
    }

    private void charge() {
        if (target != null && !ThrasherDolphinEvents.isRepelled(thrasher)) {
            thrasher.getNavigation().moveTo(target, NewHavenCoreConfig.THRASHER_BOAT_HUNT_SPEED.get());
        }
    }
}
