package com.newhaven.core;

import com.newhaven.gooddog.ModAttachments;
import java.util.EnumSet;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

/** Local flight for registered birds: Naturalist's own wander goal explicitly excludes tame birds. */
public final class BirdAmbientGoal extends Goal {
    public static final int PERCH_TICKS = 100;
    public static final int FLIGHT_TICKS = 300;
    private final TamableAnimal bird;
    private long nextPerch;
    private long perchedSince = -1;
    private long nextPath;
    /** Game time the owner has been continuously stopped since, or -1 while the owner is moving. */
    private long stoppedSince = -1;

    public BirdAmbientGoal(TamableAnimal bird) {
        this.bird = bird;
        nextPerch = bird.level().getGameTime() + FLIGHT_TICKS;
        setFlags(EnumSet.of(Flag.MOVE));
    }

    private boolean registered() {
        return bird.isTame() && bird.getData(ModAttachments.PET_ID).isPresent();
    }

    /**
     * True once the owner has stayed below the stationary speed threshold for the configured settle window
     * — the only time the bird is allowed to land on the owner's head. While the owner is moving the bird
     * stays airborne (loose circling) instead of perching. Tracked from {@link #tickPerch()} so it updates
     * even while the bird is riding, when the passenger's goal selector is suspended.
     */
    public boolean ownerSettled() {
        var owner = bird.getOwner();
        if (owner == null) return false;
        double speedSq = owner.getDeltaMovement().horizontalDistanceSqr();
        double threshold = NewHavenCoreConfig.BIRD_AMBIENT_STATIONARY_SPEED.get();
        if (speedSq > threshold * threshold) {
            stoppedSince = -1;
            return false;
        }
        long now = bird.level().getGameTime();
        if (stoppedSince < 0) stoppedSince = now;
        return now - stoppedSince >= NewHavenCoreConfig.BIRD_AMBIENT_SETTLE_TICKS.get();
    }

    /** Entity ticks also run while riding, unlike the passenger's goal selector. */
    public void tickPerch() {
        if (!registered()) return;
        long now = bird.level().getGameTime();
        // Refresh the owner-motion tracker every tick so it stays live while the bird is riding (the
        // passenger's own goal selector is suspended, so ownerSettled() would not otherwise be sampled).
        boolean settled = ownerSettled();
        if (bird.getVehicle() != null && bird.getVehicle() == bird.getOwner()) {
            if (perchedSince < 0) perchedSince = now;
            // Take off the moment the owner starts moving again, is parked, or the perch window elapses —
            // the bird must not ride a walking player.
            if (bird.isOrderedToSit() || !settled || now - perchedSince >= PERCH_TICKS) {
                bird.stopRiding();
                nextPerch = now + FLIGHT_TICKS;
                perchedSince = -1;
            }
        } else if (perchedSince >= 0) {
            nextPerch = now + FLIGHT_TICKS;
            perchedSince = -1;
        }
    }

    /** Retain Naturalist's exact mounting checks for wild/unregistered birds and each allowed perch. */
    Goal boundedPerch(Goal nativePerch) {
        return new Goal() {
            @Override public boolean canUse() {
                // Registered companions only land on the owner's head once the owner has actually stopped;
                // while moving they stay airborne. Wild/unregistered birds keep Naturalist's native timing.
                return (!registered() || (bird.level().getGameTime() >= nextPerch && ownerSettled()))
                        && nativePerch.canUse();
            }
            @Override public boolean canContinueToUse() { return nativePerch.canContinueToUse(); }
            @Override public void start() { nativePerch.start(); }
            @Override public void stop() { nativePerch.stop(); }
            @Override public void tick() { nativePerch.tick(); }
        };
    }

    @Override public boolean canUse() {
        return registered() && !bird.isOrderedToSit() && !bird.isPassenger() && !bird.isLeashed()
                && bird.getOwner() != null && bird.getOwner().isAlive() && !bird.getOwner().isSpectator();
    }

    @Override public boolean canContinueToUse() { return canUse(); }
    @Override public boolean requiresUpdateEveryTick() { return true; }
    @Override public void stop() { bird.getNavigation().stop(); }

    @Override public void tick() {
        long now = bird.level().getGameTime();
        if (now < nextPath) return;
        nextPath = now + 40; // bounded retries, including blocked paths
        var owner = bird.getOwner();
        if (owner == null) return;
        // Occupied heads / crouching owners must not turn a perch attempt into permanent hovering.
        if (now >= nextPerch + PERCH_TICKS) nextPerch = now + FLIGHT_TICKS;
        // After a flight interval, approach the owner to allow the native collision-based perch — but only
        // once the owner has actually stopped. A moving owner never gets approached for a perch; the bird
        // stays airborne and loosely circles instead. Distance recovery still applies when the bird strays.
        if ((now >= nextPerch && ownerSettled()) || bird.distanceToSqr(owner) > 144) {
            bird.getNavigation().moveTo(owner, 1.2);
            return;
        }
        if (!bird.getNavigation().isDone()) return;
        for (int attempt = 0; attempt < 8; attempt++) {
            double angle = bird.getRandom().nextDouble() * Math.PI * 2;
            Vec3 target = owner.position().add(Math.cos(angle) * 3, 2 + bird.getRandom().nextDouble(),
                    Math.sin(angle) * 3);
            var box = bird.getBoundingBox().move(target.subtract(bird.position()));
            if (bird.level().noCollision(bird, box)
                    && bird.getNavigation().moveTo(target.x, target.y, target.z, 1.0)) return;
        }
    }
}
