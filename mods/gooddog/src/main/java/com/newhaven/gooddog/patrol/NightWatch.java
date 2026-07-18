package com.newhaven.gooddog.patrol;

import com.newhaven.gooddog.DogTraining;
import com.newhaven.gooddog.GoodDogConfig;
import com.newhaven.gooddog.GoodDogMod;
import com.newhaven.gooddog.ModAttachments;
import com.newhaven.gooddog.signals.DogSignals;
import com.newhaven.gooddog.skills.DogWork;
import com.newhaven.gooddog.skills.Skill;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/**
 * The stationed-at-home night watch (§5 G line): the old Night Watch fantasy
 * isn't a node you buy — it's where you <i>station</i> your patrol dog. A
 * patrol-career dog left home (bonded, not in the party) patrols the camp
 * edge at night, warns in the threat posture language when something crosses
 * the watch radius, and wakes sleepers before it reaches them.
 */
@EventBusSubscriber(modid = GoodDogMod.MOD_ID)
public final class NightWatch {

    private static final int SCAN_INTERVAL = 20;
    /** Transient per-dog re-warn gate so one intruder isn't barked at every second. */
    private static final Map<Wolf, Long> LAST_WARN = new WeakHashMap<>();

    @SubscribeEvent
    public static void onEntityTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof Wolf dog) || dog.level().isClientSide
                || dog.tickCount % SCAN_INTERVAL != 0 || !dog.isTame()) {
            return;
        }
        DogTraining t = dog.getData(ModAttachments.DOG_TRAINING);
        // On watch = patrol career + stationed at home + night.
        if (t.career().orElse(null) != Skill.Line.PATROL
                || !t.bonded() || t.inParty() || t.home().isEmpty()
                || !dog.level().isNight()) {
            return;
        }
        BlockPos home = t.home().get();
        int radius = GoodDogConfig.NIGHT_WATCH_RADIUS.get();
        List<Mob> intruders = dog.level().getEntitiesOfClass(Mob.class,
                new AABB(home).inflate(radius),
                m -> m.isAlive() && m instanceof Enemy);

        if (intruders.isEmpty()) {
            patrolEdge(dog, home, radius);
            return;
        }
        long now = dog.level().getGameTime();
        Long last = LAST_WARN.get(dog);
        if (last == null || now - last >= GoodDogConfig.ALERT_REWARN_TICKS.get()) {
            LAST_WARN.put(dog, now);
            DogSignals.emit(dog, Threats.classify(intruders),
                    "night watch intruder " + intruders.get(0).getType().toShortString());
            wakeSleepers(dog, home, radius);
        }
        // Move to meet the intruder at the edge; Alert (if trained) handles the
        // warning escalation from here — the watch never adds damage of its own.
        Mob nearest = intruders.get(0);
        DogWork.claim(dog, SCAN_INTERVAL * 2);
        dog.getNavigation().moveTo(nearest.getX(), nearest.getY(), nearest.getZ(), 1.2);
    }

    private static void patrolEdge(Wolf dog, BlockPos home, int radius) {
        if (!dog.getNavigation().isDone()) {
            return;
        }
        // Amble between points on the camp edge (~radius out from home).
        double angle = dog.getRandom().nextDouble() * Math.PI * 2;
        double r = radius * (0.6 + 0.3 * dog.getRandom().nextDouble());
        Vec3 point = Vec3.atCenterOf(home).add(Math.cos(angle) * r, 0, Math.sin(angle) * r);
        DogWork.claim(dog, SCAN_INTERVAL * 2);
        dog.getNavigation().moveTo(point.x, point.y, point.z, 0.8);
    }

    private static void wakeSleepers(Wolf dog, BlockPos home, int radius) {
        if (!(dog.level() instanceof ServerLevel level)) {
            return;
        }
        for (ServerPlayer player : level.players()) {
            if (player.isSleeping() && player.blockPosition().closerThan(home, radius * 2)) {
                player.stopSleepInBed(true, true);
                GoodDogMod.LOGGER.info("{} woke {} (night watch)",
                        dog.getName().getString(), player.getName().getString());
            }
        }
    }

    private NightWatch() {}
}
