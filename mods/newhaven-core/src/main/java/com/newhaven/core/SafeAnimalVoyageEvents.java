package com.newhaven.core;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.Boat;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.EntityMountEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import tschipp.carryon.common.carry.CarryOnData;
import tschipp.carryon.common.carry.CarryOnDataManager;

/** Enforces deliberate, player-attributed animal transport in vanilla boats and Small Ships. */
public final class SafeAnimalVoyageEvents {

    private static final String SMALL_SHIPS_NAMESPACE = "smallships";
    private static MountAuthorization mountAuthorization;

    private SafeAnimalVoyageEvents() {}

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (event.getHand() != InteractionHand.MAIN_HAND) {
            return;
        }

        Player player = event.getEntity();
        Entity target = event.getTarget();
        if (target instanceof Boat boat) {
            CarryOnData carry = CarryOnDataManager.getCarryData(player);
            if (carry.isCarrying(CarryOnData.CarryType.ENTITY)) {
                cancelInteraction(event);
                if (player instanceof ServerPlayer serverPlayer && !placeCarriedPassenger(serverPlayer, boat)) {
                    serverPlayer.displayClientMessage(Component.literal("No safe seat is available."), true);
                }
            }
            return;
        }

        if (!(target instanceof Player) && target.getVehicle() instanceof Boat) {
            cancelInteraction(event);
            if (!event.getLevel().isClientSide && player.isShiftKeyDown()) {
                target.stopRiding();
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onEntityMount(EntityMountEvent event) {
        if (!event.isMounting()
                || !(event.getEntityBeingMounted() instanceof Boat boat)
                || event.getEntityMounting() instanceof Player) {
            return;
        }

        Entity passenger = event.getEntityMounting();
        if (!isEligiblePassenger(passenger)
                || (!isAuthorized(passenger, boat) && !isPlayerLed(passenger))) {
            event.setCanceled(true);
        }
    }

    public static boolean placeCarriedPassenger(ServerPlayer player, Boat boat) {
        CarryOnData carry = CarryOnDataManager.getCarryData(player);
        if (!carry.isCarrying(CarryOnData.CarryType.ENTITY)) {
            return false;
        }

        Entity passenger = carry.getEntity(player.serverLevel());
        if (passenger == null || !isEligiblePassenger(passenger)) {
            return false;
        }

        passenger.setPos(boat.position());
        mountAuthorization = new MountAuthorization(
                passenger.getUUID(), boat.getUUID(), player.getUUID(), player.serverLevel().getGameTime() + 1);
        boolean mounted = false;
        boolean added = false;
        try {
            // Check the vessel's own fit/capacity rules before the deserialized entity joins the level.
            mounted = passenger.startRiding(boat);
            added = mounted && player.serverLevel().addFreshEntity(passenger);
        } finally {
            mountAuthorization = null;
        }

        if (!added) {
            if (mounted) {
                passenger.stopRiding();
            }
            return false;
        }

        carry.clear();
        CarryOnDataManager.setCarryData(player, carry);
        player.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
        player.swing(InteractionHand.MAIN_HAND, true);
        return true;
    }

    static boolean isEligiblePassenger(Entity entity) {
        return entity instanceof Mob
                && !(entity instanceof Player)
                && !(entity instanceof Enemy)
                && entity.getType().getCategory() != MobCategory.MONSTER;
    }

    static boolean isSmallShip(Boat boat) {
        return SMALL_SHIPS_NAMESPACE.equals(BuiltInRegistries.ENTITY_TYPE.getKey(boat.getType()).getNamespace());
    }

    private static boolean isPlayerLed(Entity entity) {
        return entity instanceof Mob mob && mob.getLeashHolder() instanceof Player;
    }

    private static boolean isAuthorized(Entity passenger, Boat boat) {
        MountAuthorization authorization = mountAuthorization;
        return authorization != null
                && authorization.passengerId().equals(passenger.getUUID())
                && authorization.boatId().equals(boat.getUUID())
                && authorization.expiresAt() >= passenger.level().getGameTime();
    }

    private static void cancelInteraction(PlayerInteractEvent.EntityInteract event) {
        event.setCancellationResult(InteractionResult.SUCCESS);
        event.setCanceled(true);
    }

    private record MountAuthorization(
            java.util.UUID passengerId, java.util.UUID boatId, java.util.UUID playerId, long expiresAt) {}
}
