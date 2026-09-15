package com.newhaven.core;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

/**
 * Wires ambient flight onto Naturalist birds by entity id. Registered companions get a bounded head
 * perch and a local flight goal so a tamed bird flies around the owner instead of sitting still;
 * unregistered birds retain native mounting behavior. No-op without Naturalist.
 */
public final class BirdAmbientEvents {

    static final ResourceLocation BIRD = ResourceLocation.fromNamespaceAndPath("naturalist", "bird");

    private BirdAmbientEvents() {}

    @SubscribeEvent
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide) {
            return;
        }
        if (!(event.getEntity() instanceof Mob mob)) {
            return;
        }
        if (BIRD.equals(BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()))) {
            if (mob instanceof TamableAnimal bird
                    && mob.goalSelector.getAvailableGoals().stream()
                            .noneMatch(g -> g.getGoal() instanceof BirdAmbientGoal)) {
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
}
