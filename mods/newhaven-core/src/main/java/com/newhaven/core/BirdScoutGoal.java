package com.newhaven.core;

import com.newhaven.gooddog.BirdDetectionClearPayload;
import com.newhaven.gooddog.BirdDetectionPayload;
import com.newhaven.gooddog.ModAttachments;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Ambient detection pulse for a registered Naturalist bird companion. Carries no movement/look
 * {@link Flag}s — it never steers the bird or contends with Naturalist's own goals. The bird follows
 * using a separate bounded ambient goal; this goal only reads the world
 * and writes minimap markers to the owner's client when threats are visible.
 *
 * <p>Active whenever the bird has a registered {@link ModAttachments#PET_ID} and is not ordered to sit.
 * Sends {@link BirdDetectionPayload} (nearest threat) or {@link BirdDetectionClearPayload} (no threats)
 * on each scan cadence. Sends a final clear on goal stop (park / recall / bird death / owner logs out).
 */
public final class BirdScoutGoal extends Goal {

    private final Mob bird;
    private long nextScanTick = Long.MIN_VALUE;
    private UUID lastKnownOwnerId;

    public BirdScoutGoal(Mob bird) {
        this.bird = bird;
        setFlags(EnumSet.noneOf(Flag.class)); // purely observational — must not contend with real goals
    }

    /**
     * The online-and-same-dimension owner for this bird right now, or {@code null} if the bird is
     * unregistered, unowned, its owner is offline, or in a different level. This gate keeps the goal
     * inactive when no real work can be done and ensures all interactions happen on a live connection.
     */
    private UUID activeOwner() {
        if (!bird.isAlive() || !NewHavenCoreConfig.BIRD_SCOUT_ENABLED.get()) {
            return null;
        }
        if (!(bird instanceof TamableAnimal ta) || !ta.isTame()) {
            return null;
        }
        if (bird.getData(ModAttachments.PET_ID).isEmpty()) {
            return null; // not a registered companion
        }
        UUID ownerUUID = ta.getOwnerUUID();
        if (ownerUUID == null) {
            return null;
        }
        // Only active when the owner is online in the same level (cross-dimension detection is meaningless).
        ServerPlayer owner = ((ServerLevel) bird.level()).getServer().getPlayerList().getPlayer(ownerUUID);
        if (owner == null || owner.level() != bird.level()) {
            return null;
        }
        return ownerUUID;
    }

    private boolean isSitting() {
        return bird instanceof TamableAnimal ta && ta.isOrderedToSit();
    }

    @Override
    public boolean canUse() {
        return !isSitting() && activeOwner() != null;
    }

    @Override
    public boolean canContinueToUse() {
        return !isSitting() && activeOwner() != null;
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true; // tick every tick so our own cadence gate (not the goal decrementer) controls scans
    }

    @Override
    public void start() {
        nextScanTick = bird.level().getGameTime(); // scan on the first tick of a fresh activation
    }

    @Override
    public void stop() {
        nextScanTick = Long.MIN_VALUE;
        // Clear any markers we left on the owner's minimap.
        if (lastKnownOwnerId != null) {
            ServerPlayer owner = ((ServerLevel) bird.level()).getServer().getPlayerList()
                    .getPlayer(lastKnownOwnerId);
            if (owner != null) {
                clear(owner);
            }
            lastKnownOwnerId = null;
        }
    }

    @Override
    public void tick() {
        long now = bird.level().getGameTime();

        UUID ownerId = activeOwner();
        ServerPlayer owner = ownerId == null ? null
                : ((ServerLevel) bird.level()).getServer().getPlayerList().getPlayer(ownerId);
        // The owner-online check in activeOwner() should keep this non-null, but guard defensively.
        if (owner == null) {
            return;
        }
        lastKnownOwnerId = ownerId;

        if (now < nextScanTick) {
            return;
        }

        int interval = NewHavenCoreConfig.BIRD_SCOUT_SCAN_INTERVAL_TICKS.get();
        int cooldown = NewHavenCoreConfig.BIRD_SCOUT_ALERT_COOLDOWN_TICKS.get();
        List<Mob> threats = visibleThreats(bird, NewHavenCoreConfig.BIRD_SCOUT_RANGE.get());
        boolean alerted = !threats.isEmpty();

        if (alerted && owner.connection.hasChannel(BirdDetectionPayload.TYPE)) {
            Mob nearest = nearestTo(bird.getX(), bird.getZ(), threats);
            PacketDistributor.sendToPlayer(owner,
                    new BirdDetectionPayload(bird.getUUID(), bird.level().dimension().location(),
                            nearest.getBlockX(), nearest.getBlockY(), nearest.getBlockZ(),
                            threats.size(), Math.min(1200, Math.max(interval, cooldown)) + 40));
        } else {
            // No threats visible — clear any stale marker from the previous scan.
            clear(owner);
        }

        nextScanTick = BirdScout.nextScanTick(now, alerted, interval, Math.min(cooldown, 1200));
    }

    private void clear(ServerPlayer owner) {
        if (owner.connection.hasChannel(BirdDetectionClearPayload.TYPE)) {
            PacketDistributor.sendToPlayer(owner, new BirdDetectionClearPayload(bird.getUUID(),
                    bird.level().dimension().location()));
        }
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

    /** The mob nearest to the given horizontal position. */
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
