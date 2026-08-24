package com.newhaven.core;

import com.talhanation.smallships.world.entity.ship.Ship;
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
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.EntityMountEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import tschipp.carryon.common.carry.CarryOnData;
import tschipp.carryon.common.carry.CarryOnDataManager;

/** Enforces deliberate, player-attributed animal transport in vanilla boats and Small Ships. */
public final class SafeAnimalVoyageEvents {

    private static final String SMALL_SHIPS_NAMESPACE = "smallships";
    private static final ThreadLocal<MountAuthorization> MOUNT_AUTHORIZATION = new ThreadLocal<>();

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
        if (!event.isMounting() || !(event.getEntityBeingMounted() instanceof Boat boat)) {
            return;
        }

        if (event.getEntityMounting() instanceof Player player) {
            // A player logging in while riding a Small Ship is re-seated onto it as the whole passenger
            // tree is rebuilt on the server main thread — Small Ships' mount-on-login path can stall the
            // tick loop for tens of seconds and time every online player out at once. Cancel just that
            // login re-seat (tickCount 0 = this is the load-time re-seat, not an in-game boarding): the
            // player loads beside their ship instead of freezing the server. Deliberate boarding later
            // (tickCount > 0) is untouched, and this also unsticks players already saved onto a ship.
            if (isSmallShip(boat) && player.tickCount == 0) {
                event.setCanceled(true);
                stopShip(boat); // park it: an ungraceful crash saves a moving ship — stop it on restore
            }
            return;
        }

        Entity passenger = event.getEntityMounting();
        if (!isEligiblePassenger(passenger)
                || (!isAuthorized(passenger, boat) && !isPlayerLed(passenger))) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        // Graceful logout: park the ship the player was riding before their data is saved, so it comes
        // back stopped. The login-veto handler above is the crash-safe backstop when logout never runs.
        if (event.getEntity().getVehicle() instanceof Ship ship) {
            stopShip(ship);
        }
    }

    /**
     * Stop a Small Ship dead — zero its speed, rotation, and momentum, and drop the sail — so a
     * riderless ship (a player logged out or crashed while sailing) can never drift off. No-op for
     * vanilla boats and non-ships.
     */
    private static void stopShip(Boat boat) {
        if (!(boat instanceof Ship ship)) {
            return;
        }
        ship.setSpeed(0.0F);
        ship.setRotSpeed(0.0F);
        ship.getEntityData().set(Ship.SAIL_STATE, (byte) 0);
        ship.setDeltaMovement(Vec3.ZERO);
        ship.hasImpulse = true;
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
        MountAuthorization previousAuthorization = MOUNT_AUTHORIZATION.get();
        MOUNT_AUTHORIZATION.set(new MountAuthorization(
                passenger.getUUID(), boat.getUUID(), player.serverLevel().getGameTime() + 1));
        boolean added = false;
        boolean mounted = false;
        try {
            // The passenger MUST be a live, tracked entity in the level before it mounts. If it rides
            // while still outside the level, the boat's passenger-sync packet references an entity the
            // client does not know yet, so the client never renders it as riding: server-side it is
            // seated, but on-screen the animal stays frozen where it was dropped while the boat sails
            // off. Add first, then seat; roll the spawn back if the vessel's seats are full.
            added = player.serverLevel().addFreshEntity(passenger);
            mounted = added && passenger.startRiding(boat);
        } finally {
            restoreAuthorization(previousAuthorization);
        }

        if (!mounted) {
            if (added) {
                passenger.discard(); // seats were full — undo the spawn so Carry On keeps the animal
            }
            return false;
        }

        carry.clear();
        CarryOnDataManager.setCarryData(player, carry);
        player.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
        player.swing(InteractionHand.MAIN_HAND, true);
        return true;
    }

    /** Restores an eligible passenger only while vanilla is rebuilding its saved vehicle tree. */
    public static boolean restorePersistedPassenger(Entity passenger, Entity vehicle, boolean force) {
        if (!(vehicle instanceof Boat boat) || !isEligiblePassenger(passenger)) {
            return passenger.startRiding(vehicle, force);
        }

        MountAuthorization previousAuthorization = MOUNT_AUTHORIZATION.get();
        MOUNT_AUTHORIZATION.set(new MountAuthorization(
                passenger.getUUID(), boat.getUUID(), passenger.level().getGameTime() + 1));
        try {
            return passenger.startRiding(vehicle, force);
        } finally {
            restoreAuthorization(previousAuthorization);
        }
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
        MountAuthorization authorization = MOUNT_AUTHORIZATION.get();
        return authorization != null
                && authorization.passengerId().equals(passenger.getUUID())
                && authorization.boatId().equals(boat.getUUID())
                && authorization.expiresAt() >= passenger.level().getGameTime();
    }

    private static void restoreAuthorization(MountAuthorization authorization) {
        if (authorization == null) {
            MOUNT_AUTHORIZATION.remove();
        } else {
            MOUNT_AUTHORIZATION.set(authorization);
        }
    }

    private static void cancelInteraction(PlayerInteractEvent.EntityInteract event) {
        event.setCancellationResult(InteractionResult.SUCCESS);
        event.setCanceled(true);
    }

    private record MountAuthorization(java.util.UUID passengerId, java.util.UUID boatId, long expiresAt) {}
}
