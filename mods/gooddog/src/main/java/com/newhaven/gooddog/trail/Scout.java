package com.newhaven.gooddog.trail;

import com.newhaven.gooddog.GoodDogConfig;
import com.newhaven.gooddog.GoodDogMod;
import com.newhaven.gooddog.ModAttachments;
import com.newhaven.gooddog.signals.DogSignal;
import com.newhaven.gooddog.signals.DogSignals;
import com.newhaven.gooddog.skills.DogWork;
import com.newhaven.gooddog.skills.Skills;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import org.jetbrains.annotations.Nullable;

/**
 * C1 Scout (§5): ranges ahead along your heading (sampled from your last few
 * seconds of movement), leapfrogging scout points; runs a loose perimeter
 * when you're stationary. Reports in bark language — two sharp = something
 * here, whine = can't path. Always tethered: max radius around the anchor,
 * regular check-ins; v1 stays inside loaded chunks (no chunk loading, ever).
 *
 * <p>The heading normally comes from sampling the owner's movement; the
 * {@code /gooddog scout <dog> heading} debug verb injects one through the
 * same path so RCON can drive the leapfrog without a player.
 */
@EventBusSubscriber(modid = GoodDogMod.MOD_ID)
public final class Scout {

    private static final int TICK_INTERVAL = 20;
    private static final int REPORT_REWARN_TICKS = 200;
    /** Every Nth scout point is a check-in back at the anchor (the tether beat). */
    private static final int CHECKIN_EVERY = 4;

    /** Transient scouting state; scouting is a mode, not identity. */
    public static final class State {
        final Vec3 anchor;
        Vec3 heading = Vec3.ZERO;
        public int pointsVisited;
        long lastReport = -REPORT_REWARN_TICKS;   // MIN_VALUE would overflow the window check
        final java.util.Deque<Vec3> ownerTrack = new java.util.ArrayDeque<>();

        State(Vec3 anchor) {
            this.anchor = anchor;
        }
    }

    private static final Map<Wolf, State> SCOUTING = new WeakHashMap<>();

    public enum Result { OK, NOT_TRAINED, NOT_SCOUTING }

    public static Result start(Wolf dog) {
        if (!dog.getData(ModAttachments.DOG_TRAINING).hasSkill(Skills.SCOUT)) {
            return Result.NOT_TRAINED;
        }
        synchronized (SCOUTING) {
            SCOUTING.put(dog, new State(dog.position()));
        }
        GoodDogMod.LOGGER.info("{} starts scouting", dog.getName().getString());
        return Result.OK;
    }

    public static Result stop(Wolf dog) {
        synchronized (SCOUTING) {
            if (SCOUTING.remove(dog) == null) {
                return Result.NOT_SCOUTING;
            }
        }
        dog.getNavigation().stop();
        GoodDogMod.LOGGER.info("{} stops scouting", dog.getName().getString());
        return Result.OK;
    }

    /** Debug: inject a heading through the same path owner-sampling feeds. */
    public static Result setHeading(Wolf dog, double dx, double dz) {
        State state = state(dog);
        if (state == null) {
            return Result.NOT_SCOUTING;
        }
        state.heading = new Vec3(dx, 0, dz);
        return Result.OK;
    }

    @Nullable
    public static State state(Wolf dog) {
        synchronized (SCOUTING) {
            return SCOUTING.get(dog);
        }
    }

    @SubscribeEvent
    public static void onEntityTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof Wolf dog) || dog.level().isClientSide
                || dog.tickCount % TICK_INTERVAL != 0) {
            return;
        }
        State state = state(dog);
        if (state == null) {
            return;
        }
        Vec3 anchor = sampleAnchorAndHeading(dog, state);
        report(dog, state);

        if (!dog.getNavigation().isDone()) {
            return;                     // still trotting to the current point
        }
        Vec3 point = nextPoint(dog, state, anchor);
        BlockPos target = BlockPos.containing(point);
        // Loaded chunks only — the scout never loads terrain (§5 C1).
        if (!dog.level().isLoaded(target)) {
            whine(dog, state, "unloaded chunks ahead");
            return;
        }
        DogWork.claim(dog, TICK_INTERVAL * 2);
        Lead.legTo(dog, point, 1.2);
        if (dog.getNavigation().isDone()) {
            whine(dog, state, "no path to the scout point");
        } else {
            state.pointsVisited++;
        }
    }

    /** Owner online: anchor follows them and their movement sets the heading. */
    private static Vec3 sampleAnchorAndHeading(Wolf dog, State state) {
        LivingEntity owner = dog.getOwner();
        if (owner == null || owner.level() != dog.level()) {
            return state.anchor;
        }
        state.ownerTrack.addLast(owner.position());
        while (state.ownerTrack.size() > 5) {      // ~the last few seconds
            state.ownerTrack.removeFirst();
        }
        Vec3 drift = owner.position().subtract(state.ownerTrack.peekFirst());
        state.heading = drift.horizontalDistanceSqr() > 1.0 ? drift : Vec3.ZERO;
        return owner.position();
    }

    /** Leapfrog ahead on the heading, perimeter when stationary, tethered always. */
    private static Vec3 nextPoint(Wolf dog, State state, Vec3 anchor) {
        int radius = GoodDogConfig.SCOUT_RADIUS.get();
        if (state.pointsVisited > 0 && state.pointsVisited % CHECKIN_EVERY == 0) {
            return anchor;                          // the regular check-in
        }
        Vec3 point;
        if (state.heading.horizontalDistanceSqr() < 1.0e-4) {
            // Loose perimeter around the stationary anchor.
            double angle = dog.getRandom().nextDouble() * Math.PI * 2;
            double r = radius * (0.5 + 0.3 * dog.getRandom().nextDouble());
            point = anchor.add(Math.cos(angle) * r, 0, Math.sin(angle) * r);
        } else {
            // Leapfrog: the next point ahead of the dog along the heading.
            point = dog.position().add(state.heading.normalize().scale(radius * 0.5));
        }
        // The tether: never past the max radius from the anchor.
        Vec3 fromAnchor = point.subtract(anchor);
        if (fromAnchor.horizontalDistance() > radius) {
            point = anchor.add(fromAnchor.normalize().scale(radius));
        }
        return point;
    }

    /** Two sharp barks: something here (hostiles or dropped goods near the dog). */
    private static void report(Wolf dog, State state) {
        long now = dog.level().getGameTime();
        if (now - state.lastReport < REPORT_REWARN_TICKS) {
            return;
        }
        int radius = GoodDogConfig.SCOUT_DETECT_RADIUS.get();
        AABB box = new AABB(dog.blockPosition()).inflate(radius);
        boolean found = !dog.level().getEntitiesOfClass(Mob.class, box,
                        m -> m.isAlive() && m instanceof Enemy).isEmpty()
                || !dog.level().getEntitiesOfClass(ItemEntity.class, box,
                        ItemEntity::isAlive).isEmpty();
        if (found) {
            state.lastReport = now;
            DogSignals.emit(dog, DogSignal.FOUND, "scout report");
        }
    }

    private static void whine(Wolf dog, State state, String why) {
        long now = dog.level().getGameTime();
        if (now - state.lastReport < REPORT_REWARN_TICKS) {
            return;
        }
        state.lastReport = now;
        DogSignals.emit(dog, DogSignal.CANNOT_PATH, why);
    }

    private Scout() {}
}
