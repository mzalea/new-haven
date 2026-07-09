package com.newhaven.gooddog.working;

import com.newhaven.gooddog.GoodDogConfig;
import com.newhaven.gooddog.GoodDogMod;
import com.newhaven.gooddog.ModAttachments;
import com.newhaven.gooddog.skills.DogWork;
import com.newhaven.gooddog.skills.Skills;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/**
 * W2 Herd (§5): the dog gathers passive animals in a radius toward a target
 * point (the owner or a marked post), nudging strays back for
 * {@code herdDurationTicks}. The {@link #nudgeAnimals} entry is also shared by
 * Muster's gather phase so the gather logic lives exactly once.
 */
@EventBusSubscriber(modid = GoodDogMod.MOD_ID)
public final class Herd {

    private static final int TICK_INTERVAL = 20;
    private static final double FLANK_BACK = 3.0;

    public static final class Session {
        public final Vec3 target;
        final long startTick;

        Session(Vec3 target, long startTick) {
            this.target = target;
            this.startTick = startTick;
        }
    }

    private static final Map<Wolf, Session> HERDING = new WeakHashMap<>();

    public enum Result { HERDING, NOT_TRAINED, ALREADY_HERDING }

    public static Result start(Wolf dog, Vec3 target) {
        if (!dog.getData(ModAttachments.DOG_TRAINING).hasSkill(Skills.HERD)) {
            return Result.NOT_TRAINED;
        }
        if (!(dog.level() instanceof ServerLevel level)) {
            return Result.NOT_TRAINED;
        }
        synchronized (HERDING) {
            if (HERDING.containsKey(dog)) {
                return Result.ALREADY_HERDING;
            }
            HERDING.put(dog, new Session(target, level.getGameTime()));
        }
        GoodDogMod.LOGGER.info("{} herds toward ({}, {}, {})",
                dog.getName().getString(), (int) target.x, (int) target.y, (int) target.z);
        return Result.HERDING;
    }

    public static boolean stop(Wolf dog) {
        synchronized (HERDING) {
            if (HERDING.remove(dog) != null) {
                dog.getNavigation().stop();
                return true;
            }
            return false;
        }
    }

    public static Session session(Wolf dog) {
        synchronized (HERDING) {
            return HERDING.get(dog);
        }
    }

    /**
     * Shared gather kernel: nudges all nearby passive animals toward {@code target}.
     * Called every tick interval by both Herd and Muster.
     */
    public static void nudgeAnimals(Wolf dog, ServerLevel level, Vec3 target) {
        int radius = GoodDogConfig.HERD_RADIUS.get();
        double nudge = GoodDogConfig.HERD_NUDGE_STRENGTH.get();
        List<Animal> animals = level.getEntitiesOfClass(Animal.class,
                new AABB(dog.blockPosition()).inflate(radius),
                a -> !(a instanceof Wolf) && a.isAlive());
        for (Animal a : animals) {
            Vec3 toward = target.subtract(a.position()).normalize().scale(nudge);
            a.setDeltaMovement(toward.x, 0.08, toward.z);
            a.hurtMarked = true;
            if (!a.isNoAi()) {
                a.getNavigation().moveTo(target.x, target.y, target.z, 1.0);
            }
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
        long now = level.getGameTime();
        if (now - session.startTick >= GoodDogConfig.HERD_DURATION_TICKS.get()) {
            stop(dog);
            GoodDogMod.LOGGER.info("{} herd session ended", dog.getName().getString());
            return;
        }
        DogWork.claim(dog, TICK_INTERVAL * 2);
        nudgeAnimals(dog, level, session.target);
        // Dog flanks between the herd and the target to shepherd from behind.
        if (dog.getNavigation().isDone()) {
            Vec3 toTarget = session.target.subtract(dog.position());
            double dist = toTarget.horizontalDistance();
            if (dist > FLANK_BACK) {
                Vec3 flank = dog.position().add(
                        toTarget.normalize().scale(Math.min(dist - FLANK_BACK, 8.0)));
                dog.getNavigation().moveTo(flank.x, flank.y, flank.z, 1.1);
            }
        }
    }

    private Herd() {}
}
