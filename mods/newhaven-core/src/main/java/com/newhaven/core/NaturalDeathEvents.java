package com.newhaven.core;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.AbstractFish;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;

/**
 * Drops only from a real kill — the classic pre-1.0 rule. A mob drops its loot only when some entity is
 * responsible for its death: a player, another mob, or the shooter of a projectile ({@code getEntity()}
 * resolves an arrow back to its shooter, so ranged kills still drop). Deaths with no attacker —
 * suffocation in shallow water, drowning, fall, cactus, sun-burn — drop nothing.
 *
 * <p>This is why fresh river chunks fill with floating fish, arrows, and bones: aquatic mobs spawn and
 * suffocate in shallow edge water, and skeletons burn off at dawn, all before you arrive. Suppressing
 * attacker-less drops clears that litter at the source without touching spawn rates or the mob cap.
 *
 * <p>Players are always exempt so their inventory still drops (or goes to a grave). Server-side; XP is
 * untouched.
 *
 * <p>Fish get a stricter rule ({@link #shouldSuppressFishDrops}): a fish only leaves a fish item when a
 * <em>player</em> harvests it. A fish taken by a predator (an otter, a dolphin) is eaten, not harvested,
 * so it drops nothing — the sea keeps its own. This is on top of the attacker-less rule above, so a fish
 * that dies any way other than a player kill leaves no floating item.
 */
public final class NaturalDeathEvents {

    private NaturalDeathEvents() {}

    /**
     * Whether {@code victim}'s drops should be suppressed for a death from {@code source}. True only when
     * the feature is on, the victim is not a player, and no entity is responsible for the death.
     */
    public static boolean shouldSuppressDrops(LivingEntity victim, DamageSource source) {
        if (!NewHavenCoreConfig.DROPS_REQUIRE_KILLER.get()) {
            return false;
        }
        if (victim instanceof Player) {
            return false; // never touch player inventory drops
        }
        return source.getEntity() == null;
    }

    /**
     * Whether a fish's drops should be suppressed: true when the feature is on, the victim is a fish
     * ({@link AbstractFish} — covers vanilla cod/salmon/pufferfish/tropical and modded fish that extend it,
     * e.g. Aquaculture and Critters &amp; Companions), and no player is responsible for the death. A player
     * kill harvests the fish (it drops); anything else — a predator eating it, or a natural death — leaves
     * no item.
     */
    public static boolean shouldSuppressFishDrops(LivingEntity victim, DamageSource source) {
        if (!NewHavenCoreConfig.FISH_DROPS_REQUIRE_PLAYER.get()) {
            return false;
        }
        if (!(victim instanceof AbstractFish)) {
            return false;
        }
        return !(source.getEntity() instanceof Player);
    }

    @SubscribeEvent
    public static void onLivingDrops(LivingDropsEvent event) {
        if (shouldSuppressDrops(event.getEntity(), event.getSource())
                || shouldSuppressFishDrops(event.getEntity(), event.getSource())) {
            event.setCanceled(true);
        }
    }
}
