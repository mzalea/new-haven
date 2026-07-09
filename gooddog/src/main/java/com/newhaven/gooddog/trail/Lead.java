package com.newhaven.gooddog.trail;

import com.newhaven.gooddog.GoodDogConfig;
import com.newhaven.gooddog.GoodDogMod;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import org.jetbrains.annotations.Nullable;

/**
 * The shared <b>Lead</b> behavior (§5): built once, invoked twice — after a
 * Lead Home find or a Courier delivery, the dog guides a player somewhere.
 * It trots ahead at a readable pace toward the destination, <i>waits</i>
 * when the follower lags, <i>looks back</i> to confirm they're following,
 * and finishes when the follower reaches the waypoint. The single most
 * story-dense behavior in the mod; animation polish is the human pass —
 * this is the server-authoritative pathing underneath it.
 */
@EventBusSubscriber(modid = GoodDogMod.MOD_ID)
public final class Lead {

    private static final int TICK_INTERVAL = 10;

    /** One guide in flight: who follows, to where, and whether we're waiting. */
    public static final class Guide {
        final LivingEntity follower;
        final Vec3 destination;
        final String reason;
        boolean waiting;

        Guide(LivingEntity follower, Vec3 destination, String reason) {
            this.follower = follower;
            this.destination = destination;
            this.reason = reason;
        }

        public LivingEntity follower() {
            return follower;
        }

        public Vec3 destination() {
            return destination;
        }

        public boolean waiting() {
            return waiting;
        }
    }

    private static final Map<Wolf, Guide> GUIDES = new WeakHashMap<>();

    static {
        // A guiding dog owns its legs (see DogWork: owner-offline auto-sit).
        com.newhaven.gooddog.skills.DogWork.registerBusyCheck(dog -> guiding(dog) != null);
    }

    /** Start guiding: the dog trots ahead, the follower is talked through. */
    public static void start(Wolf dog, LivingEntity follower, Vec3 destination, String reason) {
        synchronized (GUIDES) {
            GUIDES.put(dog, new Guide(follower, destination, reason));
        }
        GoodDogMod.LOGGER.info("{} leads {} to ({}, {}, {}) [{}]",
                dog.getName().getString(), follower.getName().getString(),
                (int) destination.x, (int) destination.y, (int) destination.z, reason);
        trotLeg(dog, destination);
    }

    private static void trotLeg(Wolf dog, Vec3 destination) {
        legTo(dog, destination, GoodDogConfig.LEAD_SPEED.get());
    }

    /**
     * Path one leg toward a far destination. A wolf's pathfinder only reaches
     * its follow range (~16 blocks), so long runs walk in ~12-block legs along
     * the line — shared by the guide's trot-ahead, the courier run-in, and the
     * trail find-runs.
     */
    public static void legTo(Wolf dog, Vec3 destination, double speed) {
        Vec3 toGo = destination.subtract(dog.position());
        Vec3 leg = toGo.length() > 12.0
                ? dog.position().add(toGo.normalize().scale(12.0)) : destination;
        dog.getNavigation().moveTo(leg.x, leg.y, leg.z, speed);
    }

    /** Stop guiding (arrived, cancelled, or someone despawned). */
    public static boolean stop(Wolf dog, String why) {
        Guide guide;
        synchronized (GUIDES) {
            guide = GUIDES.remove(dog);
        }
        if (guide == null) {
            return false;
        }
        GoodDogMod.LOGGER.info("{} stops leading {} ({})",
                dog.getName().getString(), guide.follower.getName().getString(), why);
        dog.getNavigation().stop();
        return true;
    }

    @Nullable
    public static Guide guiding(Wolf dog) {
        synchronized (GUIDES) {
            return GUIDES.get(dog);
        }
    }

    @SubscribeEvent
    public static void onEntityTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof Wolf dog) || dog.level().isClientSide
                || dog.tickCount % TICK_INTERVAL != 0) {
            return;
        }
        Guide guide = guiding(dog);
        if (guide == null) {
            return;
        }
        LivingEntity follower = guide.follower;
        if (!dog.isAlive() || !follower.isAlive() || follower.isRemoved()) {
            stop(dog, "party broke up");
            return;
        }

        // Done when the *follower* reaches the waypoint — the dog guided them in.
        double arrive = GoodDogConfig.LEAD_ARRIVE_DISTANCE.get();
        if (follower.position().distanceTo(guide.destination) <= arrive) {
            GoodDogMod.LOGGER.info("{} led {} to the waypoint [{}]",
                    dog.getName().getString(), follower.getName().getString(), guide.reason);
            stop(dog, "arrived");
            return;
        }

        // Readable pace: trot ahead, wait when they lag, look back to confirm.
        double gap = dog.distanceTo(follower);
        if (!guide.waiting && gap > GoodDogConfig.LEAD_LAG_DISTANCE.get()) {
            guide.waiting = true;
            dog.getNavigation().stop();
            GoodDogMod.LOGGER.info("{} waits for {} (lagging {} blocks)",
                    dog.getName().getString(), follower.getName().getString(), (int) gap);
        } else if (guide.waiting && gap <= GoodDogConfig.LEAD_RESUME_DISTANCE.get()) {
            guide.waiting = false;
            GoodDogMod.LOGGER.info("{} trots on ahead of {}",
                    dog.getName().getString(), follower.getName().getString());
        }

        if (guide.waiting) {
            dog.getLookControl().setLookAt(follower);
        } else {
            if (dog.getNavigation().isDone()) {
                trotLeg(dog, guide.destination);
            }
            // The look-back beat: even mid-trot, check on the follower.
            if ((dog.tickCount / TICK_INTERVAL) % 4 == 0) {
                dog.getLookControl().setLookAt(follower);
            }
        }
    }

    private Lead() {}
}
