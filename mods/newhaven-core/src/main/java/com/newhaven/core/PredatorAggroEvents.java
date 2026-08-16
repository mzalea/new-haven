package com.newhaven.core;

import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

/**
 * Tightens how far Naturalist predators notice the player. On join, each matched predator's
 * FOLLOW_RANGE attribute is clamped to {@link NewHavenCoreConfig#PREDATOR_AGGRO_FOLLOW_RANGE} so it
 * only reacts once the player is close — Naturalist's stock range reads as "charged from across the
 * clearing" in a cozy pack. Detection range only: a bear is still neutral-until-provoked and fights
 * back when hit or defending cubs.
 *
 * <p>Matched by entity-type id (constant {@link #PREDATORS}), so newhaven-core carries no compile or
 * runtime dependency on Naturalist — a no-op when the mod is absent. Ships bears-only; add ids to the
 * set to cover more predators. Server-side only (AI + attributes are server-authoritative).
 */
public final class PredatorAggroEvents {

    /** Naturalist predators whose detection range is clamped. Bears only by default — edit to extend. */
    private static final Set<ResourceLocation> PREDATORS = Set.of(
            ResourceLocation.fromNamespaceAndPath("naturalist", "bear"),
            ResourceLocation.fromNamespaceAndPath("naturalist", "black_bear"));

    private PredatorAggroEvents() {}

    @SubscribeEvent
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide) {
            return;
        }
        if (!NewHavenCoreConfig.PREDATOR_AGGRO_ENABLED.get()) {
            return;
        }
        if (!(event.getEntity() instanceof Mob mob)) {
            return;
        }
        ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType());
        if (!PREDATORS.contains(id)) {
            return;
        }
        AttributeInstance followRange = mob.getAttribute(Attributes.FOLLOW_RANGE);
        if (followRange == null) {
            return;
        }
        double target = NewHavenCoreConfig.PREDATOR_AGGRO_FOLLOW_RANGE.get();
        if (followRange.getBaseValue() > target) {
            followRange.setBaseValue(target);
        }
    }
}
