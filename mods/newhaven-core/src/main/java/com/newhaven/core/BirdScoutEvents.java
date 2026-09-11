package com.newhaven.core;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/**
 * Wires the scout onto Naturalist birds by entity id (no dependency; no-op when the mod is absent),
 * mirroring {@link ThrasherBoatEvents}: attach the goal on join, clear a player's deployments on logout,
 * and forget a bird only on destructive removal. Deployment is the {@link ScoutCommand} {@code /scout} —
 * a tamed bird rides the owner's head, leaving nothing to right-click, so a command is the reliable gesture.
 */
public final class BirdScoutEvents {

    static final ResourceLocation BIRD = ResourceLocation.fromNamespaceAndPath("naturalist", "bird");

    private BirdScoutEvents() {}

    @SubscribeEvent
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide) {
            return;
        }
        if (!(event.getEntity() instanceof Mob mob)) {
            return;
        }
        if (BIRD.equals(BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()))) {
            mob.goalSelector.addGoal(0, new BirdScoutGoal(mob));
        }
    }

    /**
     * Forget a bird's deployment only on destructive removal (death/discard). Chunk unload and dimension
     * transfer also fire this event but keep the same UUID and a valid deployment, so they must not clear it
     * — hence the {@code shouldDestroy()} gate; any unclassifiable leftover is bounded by window expiry.
     */
    @SubscribeEvent
    public static void onEntityLeave(EntityLeaveLevelEvent event) {
        if (event.getLevel().isClientSide || !(event.getEntity() instanceof Mob mob)) {
            return;
        }
        Entity.RemovalReason reason = mob.getRemovalReason();
        if (reason != null && reason.shouldDestroy()
                && BIRD.equals(BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()))) {
            BirdScoutRegistry.clear(mob.getUUID());
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        BirdScoutRegistry.clearOwner(event.getEntity().getUUID());
    }
}
