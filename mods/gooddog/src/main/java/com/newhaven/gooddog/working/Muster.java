package com.newhaven.gooddog.working;

import com.newhaven.gooddog.GoodDogConfig;
import com.newhaven.gooddog.GoodDogMod;
import com.newhaven.gooddog.ModAttachments;
import com.newhaven.gooddog.RitualLayer;
import com.newhaven.gooddog.signals.DogSignal;
import com.newhaven.gooddog.signals.DogSignals;
import com.newhaven.gooddog.skills.DogWork;
import com.newhaven.gooddog.skills.Skills;
import com.newhaven.gooddog.trail.Lead;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/**
 * W3 ★Muster (§5): the dog autonomously gathers livestock and drives them to
 * the bound pen. Composes {@link Herd#nudgeAnimals} for the gather phase and
 * {@link Lead#legTo} legs toward the pen for the drive phase, so both shared
 * behaviors live exactly once. The pen is the dog's Courier bound point —
 * the same binding used to send packages, reused here as the corral.
 *
 * <p>Phase 1 (GATHERING): dog advances toward pen while nudging animals ahead
 * for {@code herdDurationTicks}. Phase 2 (DRIVING): dog leads animals to the
 * pen and finishes on arrival.
 */
@EventBusSubscriber(modid = GoodDogMod.MOD_ID)
public final class Muster {

    private static final int TICK_INTERVAL = 20;
    private static final double PEN_ARRIVE_DISTANCE = 4.0;

    public enum Phase { GATHERING, DRIVING }

    public static final class Session {
        public Phase phase;
        public final BlockPos pen;
        final long startTick;
        long phaseStart;
        final long gatherDuration;

        Session(BlockPos pen, long now, long gatherDuration) {
            this.pen = pen;
            this.phase = Phase.GATHERING;
            this.startTick = now;
            this.phaseStart = now;
            this.gatherDuration = gatherDuration;
        }
    }

    private static final Map<Wolf, Session> MUSTERS = new WeakHashMap<>();

    public enum Result { STARTED, NOT_TRAINED, NO_PEN, ALREADY_MUSTERING }

    /** The one validated send path — RCON verb and any future UI both land here. */
    public static Result start(Wolf dog) {
        if (!dog.getData(ModAttachments.DOG_TRAINING).hasSkill(Skills.MUSTER)) {
            return Result.NOT_TRAINED;
        }
        var courier = dog.getData(ModAttachments.COURIER);
        if (courier.boundPoint().isEmpty()) {
            return Result.NO_PEN;
        }
        if (!(dog.level() instanceof ServerLevel level)) {
            return Result.NOT_TRAINED;
        }
        BlockPos pen = courier.boundPoint().get();
        synchronized (MUSTERS) {
            if (MUSTERS.containsKey(dog)) {
                return Result.ALREADY_MUSTERING;
            }
            MUSTERS.put(dog, new Session(pen, level.getGameTime(),
                    GoodDogConfig.HERD_DURATION_TICKS.get()));
        }
        DogWork.claim(dog, TICK_INTERVAL * 2);
        GoodDogMod.LOGGER.info("{} muster begins → pen ({}, {}, {})",
                dog.getName().getString(), pen.getX(), pen.getY(), pen.getZ());
        return Result.STARTED;
    }

    public static boolean stop(Wolf dog) {
        synchronized (MUSTERS) {
            if (MUSTERS.remove(dog) != null) {
                dog.getNavigation().stop();
                return true;
            }
            return false;
        }
    }

    public static Session session(Wolf dog) {
        synchronized (MUSTERS) {
            return MUSTERS.get(dog);
        }
    }

    @SubscribeEvent
    public static void onEntityTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof Wolf dog) || dog.level().isClientSide
                || dog.tickCount % TICK_INTERVAL != 0
                || !(dog.level() instanceof ServerLevel level)) {
            return;
        }
        Session session = session(dog);
        if (session == null) {
            return;
        }
        DogWork.claim(dog, TICK_INTERVAL * 2);
        Vec3 pen = Vec3.atBottomCenterOf(session.pen);
        long now = level.getGameTime();

        if (session.phase == Phase.GATHERING) {
            // Advance toward the pen while nudging animals.
            Herd.nudgeAnimals(dog, level, pen);
            if (dog.getNavigation().isDone()) {
                Vec3 towardPen = pen.subtract(dog.position());
                double dist = towardPen.horizontalDistance();
                if (dist > 3.0) {
                    Lead.legTo(dog, pen, 1.1);
                }
            }
            if (now - session.phaseStart >= session.gatherDuration) {
                session.phase = Phase.DRIVING;
                session.phaseStart = now;
                GoodDogMod.LOGGER.info("{} muster: gathering done, driving to pen",
                        dog.getName().getString());
            }
        } else {
            // Drive: keep nudging animals toward pen while walking there.
            Herd.nudgeAnimals(dog, level, pen);
            if (dog.getNavigation().isDone()) {
                Lead.legTo(dog, pen, 1.1);
            }
            if (dog.position().distanceTo(pen) <= PEN_ARRIVE_DISTANCE) {
                GoodDogMod.LOGGER.info("{} muster complete — at the pen",
                        dog.getName().getString());
                DogSignals.emit(dog, DogSignal.ARRIVAL, "muster complete");
                RitualLayer.firstJobComplete(dog, "muster");
                stop(dog);
            }
        }
    }

    private Muster() {}
}
