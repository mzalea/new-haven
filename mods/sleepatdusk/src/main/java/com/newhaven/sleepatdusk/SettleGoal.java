package com.newhaven.sleepatdusk;

import java.util.EnumSet;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;

/**
 * The "settle" behavior a passive mob runs from dusk to dawn: hold the mob in place near where it
 * was when night fell and slow its movement, so it visibly stops wandering.
 *
 * <p>The goal claims the {@link Flag#MOVE} and {@link Flag#JUMP} flags, so vanilla wander/stroll
 * goals cannot run while it is active — that alone stops the wandering. On {@link #start()} it also
 * pins a transient {@link Attributes#MOVEMENT_SPEED} slowdown (removed in {@link #stop()}), and each
 * tick it holds position: it lets the mob sit still unless it has drifted more than {@link #MAX_DRIFT}
 * blocks from home, in which case it walks slowly back. {@code stop()} runs when the driver removes
 * the goal at dawn, which restores full speed and hands control back to vanilla AI.
 *
 * <p>Server-side only: goals never run on the client, so the trigger needs no client code path.
 */
public final class SettleGoal extends Goal {

    private static final ResourceLocation SLOW_ID =
            ResourceLocation.fromNamespaceAndPath(SleepAtDuskMod.MOD_ID, "settle_slowdown");
    /** -75% movement speed while settled (multiplicative on the total). */
    private static final double SLOWDOWN = -0.75;
    /** Slow amble speed used only when nudging a drifted mob back home. */
    private static final double RETURN_SPEED = 0.5;
    /** Allowed drift from the settle spot before the mob walks back (blocks). */
    private static final double MAX_DRIFT = 2.0;

    private final PathfinderMob mob;
    private double homeX;
    private double homeY;
    private double homeZ;

    public SettleGoal(PathfinderMob mob) {
        this.mob = mob;
        setFlags(EnumSet.of(Flag.MOVE, Flag.JUMP));
    }

    @Override
    public boolean canUse() {
        return true;
    }

    @Override
    public boolean canContinueToUse() {
        return true;
    }

    @Override
    public boolean isInterruptable() {
        // Higher-priority survival goals (panic) may still pre-empt us; we do not yield voluntarily.
        return false;
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        this.homeX = mob.getX();
        this.homeY = mob.getY();
        this.homeZ = mob.getZ();
        mob.getNavigation().stop();
        AttributeInstance speed = mob.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null && !speed.hasModifier(SLOW_ID)) {
            speed.addOrUpdateTransientModifier(
                    new AttributeModifier(SLOW_ID, SLOWDOWN, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
    }

    @Override
    public void tick() {
        if (mob.distanceToSqr(homeX, homeY, homeZ) > MAX_DRIFT * MAX_DRIFT) {
            mob.getNavigation().moveTo(homeX, homeY, homeZ, RETURN_SPEED);
        } else {
            mob.getNavigation().stop();
        }
    }

    @Override
    public void stop() {
        AttributeInstance speed = mob.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) {
            speed.removeModifier(SLOW_ID);
        }
        mob.getNavigation().stop();
    }

    /** The attribute-modifier id the slowdown uses — exposed for the settle-state check in tests. */
    public static ResourceLocation slowdownId() {
        return SLOW_ID;
    }
}
