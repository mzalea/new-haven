package com.newhaven.core;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Dolphin;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityMountEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/** Server-only, optional Upgrade Aquatic integration. No changes to dolphin density or thrasher spawns. */
public final class ThrasherDolphinEvents {
    private ThrasherDolphinEvents() {}

    public static boolean isThrasher(Entity entity) {
        var id = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
        return id.getNamespace().equals("upgrade_aquatic")
                && (id.getPath().equals("thrasher") || id.getPath().equals("great_thrasher"));
    }

    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || !(event.getEntity() instanceof Mob mob) || !isThrasher(mob)) return;
        // Independent of boat hunting and attached even when disabled, so config toggles work.
        if (goal(mob) == null) mob.goalSelector.addGoal(0, new ThrasherDolphinFleeGoal(mob));
    }

    private static ThrasherDolphinFleeGoal goal(Mob mob) {
        for (var wrapped : mob.goalSelector.getAvailableGoals()) {
            if (wrapped.getGoal() instanceof ThrasherDolphinFleeGoal goal) return goal;
        }
        return null;
    }

    public static boolean isRepelled(Mob mob) {
        if (mob.level().isClientSide() || !isThrasher(mob)) return false;
        var goal = goal(mob);
        return goal != null && goal.isRepelled(true);
    }

    public static void clearHunt(Mob mob) {
        if (mob.getTarget() != null) mob.setTarget(null);
        if (mob.isVehicle()) mob.ejectPassengers();
        if (mob instanceof ThrasherDolphinAccess access) access.newhaven_core$clearDetectionPoint();
    }

    @SubscribeEvent
    public static void onTick(EntityTickEvent.Pre event) {
        if (!(event.getEntity() instanceof Mob mob) || mob.level().isClientSide() || !isThrasher(mob)) return;
        var goal = goal(mob);
        if (goal != null && goal.isRepelled(false)) clearHunt(mob);
    }

    @SubscribeEvent
    public static void onTarget(LivingChangeTargetEvent event) {
        if (event.getEntity().level().isClientSide() || event.getNewAboutToBeSetTarget() == null) return;
        if (event.getEntity() instanceof Mob mob && isRepelled(mob)) {
            // Cancellation would preserve a previous target. Explicitly replace with null.
            event.setNewAboutToBeSetTarget(null);
        } else if (NewHavenCoreConfig.THRASHER_DOLPHIN_ENABLED.get()
                && event.getEntity() instanceof Dolphin dolphin && dolphin.isInWater()
                && isThrasher(event.getNewAboutToBeSetTarget())) {
            event.setNewAboutToBeSetTarget(null);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onMount(EntityMountEvent event) {
        if (event.getEntityBeingMounted() instanceof Mob mob && isRepelled(mob)) {
            // UA 7.0.1 cancels survival-player dismounts while the thrasher is not stunned.
            // Fear must explicitly allow release after that handler, without applying stun.
            event.setCanceled(event.isMounting());
        }
    }

    @SubscribeEvent
    public static void onDamage(LivingIncomingDamageEvent event) {
        if (event.getEntity().level().isClientSide()) return;
        Entity attacker = event.getSource().getEntity();
        if (attacker instanceof Mob mob && isRepelled(mob)) {
            event.setCanceled(true);
        } else if (NewHavenCoreConfig.THRASHER_DOLPHIN_ENABLED.get()
                && attacker instanceof Dolphin dolphin && dolphin.isInWater() && isThrasher(event.getEntity())) {
            event.setCanceled(true);
        }
    }
}
