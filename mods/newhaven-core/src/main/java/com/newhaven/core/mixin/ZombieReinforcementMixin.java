package com.newhaven.core.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.newhaven.core.NewHavenCoreConfig;
import net.minecraft.world.entity.monster.Zombie;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Zombie reinforcement nerf. On HARD difficulty a hurt zombie rolls, once per hit, to summon a
 * reinforcement zombie when {@code random < SPAWN_REINFORCEMENTS_CHANCE}; the rare leader zombie
 * carries a +0.5..0.75 bonus that pushes that near-certain and chains a single fight into a night
 * swarm. This scales the chance read at that gate by {@code zombie_reinforcement.chance_multiplier}
 * (pack default 0.25), so reinforcements still occur but far less often. Config-gated; off = vanilla.
 *
 * <p>Targets the single {@code getAttributeValue} call in {@link Zombie#hurt} (the reinforcement
 * gate) — the only such call in the class, so the injection point is unambiguous. Husk, Drowned, and
 * ZombieVillager inherit {@code Zombie.hurt}, so they are covered too. The reinforcement spawn itself
 * calls {@code finalizeSpawn} directly (no NeoForge FinalizeSpawnEvent fires for it), which is why this
 * is done at the chance check rather than as a spawn-event cancel. Server-side.
 */
@Mixin(Zombie.class)
public abstract class ZombieReinforcementMixin {

    @ModifyExpressionValue(
            method = "hurt",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/monster/Zombie;getAttributeValue(Lnet/minecraft/core/Holder;)D"))
    private double newhaven_core$nerfReinforcementChance(double original) {
        if (!NewHavenCoreConfig.ZOMBIE_REINFORCEMENT_NERF_ENABLED.get()) {
            return original;
        }
        return original * NewHavenCoreConfig.ZOMBIE_REINFORCEMENT_CHANCE_MULT.get();
    }
}
