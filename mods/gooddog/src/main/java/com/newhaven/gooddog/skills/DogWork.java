package com.newhaven.gooddog.skills;

import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.world.entity.animal.Wolf;

/**
 * Registry of "this dog is on a job right now": Lead guides, Take Hold pins,
 * and short claims from momentary moves (night-watch legs, alert heel).
 *
 * <p>Why this exists: vanilla {@code SitWhenOrderedToGoal.canUse()} returns
 * <b>true whenever a tamed mob's owner is null</b> — an offline owner's dog
 * auto-sits, and the goal's {@code start()} calls {@code navigation.stop()}
 * every re-start, killing any mod-driven pathing. Night watch and courier
 * travel run exactly when the owner may be offline, so every system that
 * drives navigation registers its work here and {@link WorkingDogGoal}
 * (priority 1, MOVE+JUMP flags) keeps the sit goal from usurping the legs.
 */
public final class DogWork {

    /** Momentary claims: dog → game time the claim expires. */
    private static final Map<Wolf, Long> CLAIMS = new WeakHashMap<>();

    /** Long-running jobs poll in via this hook (Lead, HoldManager register here). */
    public interface BusyCheck {
        boolean busy(Wolf dog);
    }

    private static final java.util.List<BusyCheck> CHECKS = new java.util.ArrayList<>();

    public static void registerBusyCheck(BusyCheck check) {
        CHECKS.add(check);
    }

    /** Claim the dog's legs for the next {@code ticks} (momentary moves). */
    public static void claim(Wolf dog, int ticks) {
        synchronized (CLAIMS) {
            CLAIMS.merge(dog, dog.level().getGameTime() + ticks, Math::max);
        }
    }

    /** Is any Good Dog system driving this dog's navigation right now? */
    public static boolean busy(Wolf dog) {
        synchronized (CLAIMS) {
            Long until = CLAIMS.get(dog);
            if (until != null) {
                if (dog.level().getGameTime() < until) {
                    return true;
                }
                CLAIMS.remove(dog);
            }
        }
        for (BusyCheck check : CHECKS) {
            if (check.busy(dog)) {
                return true;
            }
        }
        return false;
    }

    private DogWork() {}
}
