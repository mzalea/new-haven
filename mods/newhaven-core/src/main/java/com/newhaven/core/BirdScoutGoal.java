package com.newhaven.core;

import java.util.EnumSet;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Observational scout pulse for a deployed bird: carries no movement/look {@link Flag}s, so it never steers
 * the bird or contends with Naturalist's goals — it only reads the world and warns the owner (additive, no
 * AI rewrite). Deploy state lives in {@link BirdScoutRegistry}; this goal owns only the pulse cadence.
 * Detection is a true radius plus line of sight (never a through-wall tracker), and it nudges itself off the
 * owner's head each tick so it ranges ahead instead of riding along (Naturalist re-perches it otherwise).
 */
public final class BirdScoutGoal extends Goal {

    private final Mob bird;
    private long nextScanTick = Long.MIN_VALUE;

    public BirdScoutGoal(Mob bird) {
        this.bird = bird;
        setFlags(EnumSet.noneOf(Flag.class)); // purely observational — must not contend with real goals
    }

    /** The owner this bird is scouting for right now, or null when the feature is off or it is undeployed. */
    private UUID activeOwner() {
        if (!NewHavenCoreConfig.BIRD_SCOUT_ENABLED.get()) {
            return null;
        }
        return BirdScoutRegistry.activeOwner(bird.getUUID(), bird.level().getGameTime());
    }

    @Override
    public boolean canUse() {
        return !isSitting() && activeOwner() != null;
    }

    @Override
    public boolean canContinueToUse() {
        return !isSitting() && activeOwner() != null;
    }

    private boolean isSitting() {
        return bird instanceof TamableAnimal ta && ta.isOrderedToSit();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true; // tick every tick so our own cadence gate (not the goal decrementer) controls scans
    }

    @Override
    public void start() {
        nextScanTick = bird.level().getGameTime(); // scan on the first tick of a fresh deployment
    }

    @Override
    public void stop() {
        nextScanTick = Long.MIN_VALUE;
    }

    @Override
    public void tick() {
        long now = bird.level().getGameTime();

        UUID ownerId = activeOwner();
        ServerPlayer owner = ownerId == null ? null
                : ((ServerLevel) bird.level()).getServer().getPlayerList().getPlayer(ownerId);
        // Nothing to do without a live, same-dimension owner (a cross-dimension distance/direction would be
        // meaningless). Leave the scan cadence untouched so it resumes immediately when they return.
        if (owner == null || owner.level() != bird.level()) {
            return;
        }

        // Every tick: keep the scout off the owner's head so it genuinely ranges ahead rather than riding
        // along — Naturalist's head-mount goal otherwise re-perches it (no-op on ticks it isn't perched).
        keepOffOwner(bird, owner);

        // Threat pulse on its own cadence.
        if (now < nextScanTick) {
            return;
        }
        int interval = NewHavenCoreConfig.BIRD_SCOUT_SCAN_INTERVAL_TICKS.get();
        int cooldown = NewHavenCoreConfig.BIRD_SCOUT_ALERT_COOLDOWN_TICKS.get();
        List<Mob> threats = visibleThreats(bird, NewHavenCoreConfig.BIRD_SCOUT_RANGE.get());
        boolean alerted = !threats.isEmpty();
        if (alerted) {
            Mob nearest = nearestTo(owner.getX(), owner.getZ(), threats);
            int blocks = (int) Math.round(Math.sqrt(
                    sq(nearest.getX() - owner.getX()) + sq(nearest.getZ() - owner.getZ())));
            String dir = BirdScout.direction(nearest.getX() - owner.getX(), nearest.getZ() - owner.getZ());
            owner.displayClientMessage(
                    Component.literal(BirdScout.pingText(threats.size(), blocks, dir)), true);
        }
        nextScanTick = BirdScout.nextScanTick(now, alerted, interval, cooldown);
    }

    /**
     * If the bird is riding the owner (Naturalist's head perch), dismount it and nudge it forward in the
     * owner's facing so it separates and ranges ahead. Returns true if it was perched. Static + owner-typed
     * so a GameTest can drive it directly.
     */
    public static boolean keepOffOwner(Mob bird, Player owner) {
        if (bird.getVehicle() != owner) {
            return false;
        }
        bird.stopRiding();
        Vec3 look = owner.getLookAngle();
        bird.setDeltaMovement(look.x * 0.5, 0.25, look.z * 0.5);
        bird.hasImpulse = true;
        return true;
    }

    /**
     * Threats within {@code range} of the sensor that it can actually see: a true radial cut (the AABB is
     * only a cheap pre-filter), a threat classification ({@link BirdScout#isThreat}), and line of sight.
     * Static and owner-free so a GameTest can drive it with any sensor {@link Mob} and assert the bounds
     * and wall gates directly.
     */
    public static List<Mob> visibleThreats(Mob sensor, double range) {
        double rangeSq = range * range;
        AABB box = sensor.getBoundingBox().inflate(range);
        return sensor.level().getEntitiesOfClass(Mob.class, box, m -> m != sensor
                && m.isAlive()
                && m.distanceToSqr(sensor) <= rangeSq
                && isThreat(m)
                && sensor.hasLineOfSight(m));
    }

    private static boolean isThreat(Mob m) {
        boolean monster = m.getType().getCategory() == MobCategory.MONSTER;
        return BirdScout.isThreat(monster, BuiltInRegistries.ENTITY_TYPE.getKey(m.getType()).toString());
    }

    /** The mob nearest to the given horizontal position (used to headline the owner's ping). */
    static Mob nearestTo(double x, double z, List<Mob> mobs) {
        Mob best = null;
        double bestSq = Double.MAX_VALUE;
        for (Mob m : mobs) {
            double d = sq(m.getX() - x) + sq(m.getZ() - z);
            if (d < bestSq) {
                bestSq = d;
                best = m;
            }
        }
        return best;
    }

    private static double sq(double v) {
        return v * v;
    }
}
