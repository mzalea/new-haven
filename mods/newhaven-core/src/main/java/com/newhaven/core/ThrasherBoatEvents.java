package com.newhaven.core;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Mob;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

/**
 * Attaches a {@link ThrasherBoatHuntGoal} to every Upgrade Aquatic thrasher (thrasher + great_thrasher)
 * as it joins a server level, so thrashers also charge player-occupied vanilla boats. Matched by
 * entity-type id, so newhaven-core carries no compile/runtime dependency on Upgrade Aquatic — a no-op
 * when the mod is absent. Server-side only (AI runs server-side; no client update needed).
 */
public final class ThrasherBoatEvents {

    private static final ResourceLocation THRASHER =
            ResourceLocation.fromNamespaceAndPath("upgrade_aquatic", "thrasher");
    private static final ResourceLocation GREAT_THRASHER =
            ResourceLocation.fromNamespaceAndPath("upgrade_aquatic", "great_thrasher");

    private ThrasherBoatEvents() {}

    @SubscribeEvent
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide) {
            return;
        }
        if (!NewHavenCoreConfig.THRASHER_BOAT_HUNT_ENABLED.get()) {
            return;
        }
        if (!(event.getEntity() instanceof Mob mob)) {
            return;
        }
        ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType());
        if (THRASHER.equals(id) || GREAT_THRASHER.equals(id)) {
            if (mob.goalSelector.getAvailableGoals().stream()
                    .noneMatch(g -> g.getGoal() instanceof ThrasherBoatHuntGoal)) {
                mob.goalSelector.addGoal(2, new ThrasherBoatHuntGoal(mob));
            }
        }
    }
}
