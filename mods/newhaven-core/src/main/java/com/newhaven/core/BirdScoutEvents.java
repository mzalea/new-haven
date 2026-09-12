package com.newhaven.core;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/**
 * Wires ambient flight and detection onto Naturalist birds by entity id. Registered companions get
 * bounded head perches; unregistered birds retain native mounting behavior. Leaving a level clears
 * that bird's markers, while only destructive removal forgets legacy command deployments.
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
            if (mob.goalSelector.getAvailableGoals().stream().anyMatch(g -> g.getGoal() instanceof BirdScoutGoal)) return;
            mob.goalSelector.addGoal(0, new BirdScoutGoal(mob));
            if (mob instanceof TamableAnimal bird) {
                BirdAmbientGoal ambient = new BirdAmbientGoal(bird);
                var perch = mob.goalSelector.getAvailableGoals().stream()
                        .filter(g -> g.getPriority() == 2 && g.getGoal().getClass().getName().equals(
                                "com.crispytwig.naturalist.server.entity.mob.Bird$MountOnOwnersHeadGoal"))
                        .findFirst();
                perch.ifPresent(g -> {
                    mob.goalSelector.removeGoal(g.getGoal());
                    mob.goalSelector.addGoal(2, ambient.boundedPerch(g.getGoal()));
                });
                mob.goalSelector.addGoal(4, ambient);
            }
        }
    }

    @SubscribeEvent
    public static void onTick(EntityTickEvent.Post event) {
        if (event.getEntity() instanceof TamableAnimal bird && !bird.level().isClientSide()
                && BIRD.equals(BuiltInRegistries.ENTITY_TYPE.getKey(bird.getType()))) {
            bird.goalSelector.getAvailableGoals().stream().map(g -> g.getGoal())
                    .filter(g -> g instanceof BirdAmbientGoal)
                    .forEach(g -> ((BirdAmbientGoal) g).tickPerch());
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
        if (BIRD.equals(BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()))) {
            mob.goalSelector.getAvailableGoals().stream().map(g -> g.getGoal())
                    .filter(g -> g instanceof BirdScoutGoal).forEach(g -> g.stop());
        }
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
