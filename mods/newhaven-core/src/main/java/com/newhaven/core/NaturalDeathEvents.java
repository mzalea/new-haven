package com.newhaven.core;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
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

    @SubscribeEvent
    public static void onLivingDrops(LivingDropsEvent event) {
        if (shouldSuppressDrops(event.getEntity(), event.getSource())) {
            event.setCanceled(true);
        }
    }
}
