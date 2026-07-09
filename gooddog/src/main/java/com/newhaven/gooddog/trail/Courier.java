package com.newhaven.gooddog.trail;

import com.newhaven.gooddog.GoodDogConfig;
import com.newhaven.gooddog.GoodDogMod;
import com.newhaven.gooddog.ModAttachments;
import com.newhaven.gooddog.RitualLayer;
import com.newhaven.gooddog.signals.DogSignal;
import com.newhaven.gooddog.signals.DogSignals;
import com.newhaven.gooddog.skills.DogWork;
import com.newhaven.gooddog.skills.Skills;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/**
 * C2 Courier (§5): a saddlebag dog sent to a bound point (bed/bell) or bound
 * player. <b>Travel is off-screen</b>: the dog enters a traveling state
 * (invisible, tucked away at the origin), ETA = distance ÷ {@code
 * courierSpeed}, then spawns ~{@code courierSpawnInDistance} blocks from the
 * recipient along the bearing from the sender and <i>visibly runs in</i>,
 * announced by distant barks. Fallbacks: recipient underground → nearest
 * surface point; offline → waits briefly, then home. State persists on the
 * dog, so a run survives a restart.
 */
@EventBusSubscriber(modid = GoodDogMod.MOD_ID)
public final class Courier {

    private static final int TICK_INTERVAL = 10;
    private static final double DELIVER_DISTANCE = 2.5;

    public enum SendResult { SENT, WAITING_OFFLINE, NOT_TRAINED, NO_BINDING, ALREADY_OUT }

    /** Dispatch the courier to its binding. The one validated send path. */
    public static SendResult send(Wolf dog) {
        if (!dog.getData(ModAttachments.DOG_TRAINING).hasSkill(Skills.COURIER)) {
            return SendResult.NOT_TRAINED;
        }
        CourierState state = dog.getData(ModAttachments.COURIER);
        if (state.traveling() || state.waitingOffline()) {
            return SendResult.ALREADY_OUT;
        }
        if (!(dog.level() instanceof ServerLevel level)) {
            return SendResult.NO_BINDING;
        }

        // Player binding wins when resolvable; offline players start the wait.
        if (state.boundPlayer().isPresent()) {
            ServerPlayer recipient = level.getServer().getPlayerList()
                    .getPlayer(state.boundPlayer().get());
            if (recipient != null) {
                depart(dog, level, surfacePoint(level, recipient.blockPosition(), "recipient"));
                return SendResult.SENT;
            }
            if (state.boundPoint().isEmpty()) {
                long until = level.getGameTime() + GoodDogConfig.COURIER_OFFLINE_WAIT_TICKS.get();
                dog.setData(ModAttachments.COURIER, state.waitingUntil(until));
                GoodDogMod.LOGGER.info("{} courier: recipient offline, waiting before heading home",
                        dog.getName().getString());
                return SendResult.WAITING_OFFLINE;
            }
            // Fall through to the bound point (the bell) as the offline fallback.
            GoodDogMod.LOGGER.info("{} courier: recipient offline, delivering to the bound bell",
                    dog.getName().getString());
        }
        if (state.boundPoint().isPresent()) {
            depart(dog, level, state.boundPoint().get());
            return SendResult.SENT;
        }
        return SendResult.NO_BINDING;
    }

    /** Recipient underground → nearest surface point above them (§5 C2 fallback). */
    private static BlockPos surfacePoint(ServerLevel level, BlockPos at, String who) {
        BlockPos surface = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, at);
        if (surface.getY() > at.getY() + 2) {
            GoodDogMod.LOGGER.info("courier: {} is underground, delivering to the surface point above", who);
            return surface;
        }
        return at;
    }

    private static void depart(Wolf dog, ServerLevel level, BlockPos dest) {
        CourierState state = dog.getData(ModAttachments.COURIER);
        BlockPos origin = dog.blockPosition();
        double distance = Math.sqrt(origin.distSqr(dest));
        long eta = (long) Math.ceil(distance / GoodDogConfig.COURIER_SPEED.get() * 20.0);
        dog.setData(ModAttachments.COURIER,
                state.departing(origin, dest, level.getGameTime() + eta));
        // Off-screen: tucked away at the origin until the ETA lands.
        dog.setInvisible(true);
        dog.setInvulnerable(true);
        dog.getNavigation().stop();
        GoodDogMod.LOGGER.info("{} courier departs ({} blocks, ETA {} ticks)",
                dog.getName().getString(), (int) distance, eta);
    }

    @SubscribeEvent
    public static void onEntityTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof Wolf dog) || dog.level().isClientSide
                || dog.tickCount % TICK_INTERVAL != 0) {
            return;
        }
        CourierState state = dog.getData(ModAttachments.COURIER);
        if (!(dog.level() instanceof ServerLevel level)) {
            return;
        }
        long now = level.getGameTime();

        if (state.waitingOffline()) {
            DogWork.claim(dog, TICK_INTERVAL * 2);
            if (now >= state.waitUntil()) {
                // Offline fallback: give up and head home (§5 C2).
                Optional<BlockPos> home = dog.getData(ModAttachments.DOG_TRAINING).home();
                home.ifPresent(pos -> dog.teleportTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5));
                dog.setData(ModAttachments.COURIER, state.idle());
                GoodDogMod.LOGGER.info("{} courier: recipient never showed, went home",
                        dog.getName().getString());
            }
            return;
        }

        if (!state.traveling()) {
            return;
        }
        DogWork.claim(dog, TICK_INTERVAL * 2);

        if (dog.isInvisible()) {
            if (now < state.arriveAt()) {
                return;         // still off-screen
            }
            spawnIn(dog, level, state);
            return;
        }

        // The visible run-in.
        BlockPos dest = state.destination().orElseThrow();
        Vec3 target = Vec3.atBottomCenterOf(dest);
        if (dog.position().distanceTo(target) <= DELIVER_DISTANCE) {
            dog.setData(ModAttachments.COURIER, state.idle());
            RitualLayer.firstJobComplete(dog, "courier delivery");
            GoodDogMod.LOGGER.info("{} courier delivered at ({}, {}, {}) — saddlebag: {}",
                    dog.getName().getString(), dest.getX(), dest.getY(), dest.getZ(),
                    Saddlebag.items(dog));
            return;
        }
        if (dog.getNavigation().isDone()) {
            Lead.legTo(dog, target, 1.3);
        }
    }

    /** ETA landed: appear ~spawn-in distance out on the sender bearing, bark, run in. */
    private static void spawnIn(Wolf dog, ServerLevel level, CourierState state) {
        BlockPos dest = state.destination().orElseThrow();
        BlockPos origin = state.origin().orElse(dest);
        Vec3 bearing = Vec3.atCenterOf(origin).subtract(Vec3.atCenterOf(dest));
        double distance = bearing.length();
        double out = Math.min(GoodDogConfig.COURIER_SPAWN_IN_DISTANCE.get(),
                Math.max(0.0, distance - 2.0));
        Vec3 point = Vec3.atCenterOf(dest).add(
                distance < 1.0e-3 ? Vec3.ZERO : bearing.normalize().scale(out));
        BlockPos ground = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING,
                BlockPos.containing(point));
        dog.teleportTo(ground.getX() + 0.5, ground.getY(), ground.getZ() + 0.5);
        dog.setInvisible(false);
        dog.setInvulnerable(false);
        DogSignals.emit(dog, DogSignal.ARRIVAL, "courier run-in");
        GoodDogMod.LOGGER.info("{} courier spawns in {} blocks out and runs in",
                dog.getName().getString(), (int) out);
    }

    private Courier() {}
}
