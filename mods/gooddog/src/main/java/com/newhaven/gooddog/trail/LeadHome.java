package com.newhaven.gooddog.trail;

import com.newhaven.gooddog.GoodDogConfig;
import com.newhaven.gooddog.GoodDogMod;
import com.newhaven.gooddog.ModAttachments;
import com.newhaven.gooddog.signals.DogSignal;
import com.newhaven.gooddog.signals.DogSignals;
import com.newhaven.gooddog.skills.DogWork;
import com.newhaven.gooddog.skills.Skills;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import org.jetbrains.annotations.Nullable;

/**
 * C3 ★Lead Home (§5): consent-gated find-and-guide. Trails to (a) the
 * owner's last death point, (b) the owner's own lost dogs, (c) any player
 * who blew a <b>rescue whistle</b>. By request only — never by pursuit;
 * <b>tracking is consent-only, dogs never hunt players.</b> When the
 * requester is online the dog guides them there (the shared {@link Lead});
 * otherwise it runs the trail alone (the find-run) and calls the find in
 * bark language. Includes the water-tow: a rescue target found in water is
 * pulled to shore before anything else.
 */
@EventBusSubscriber(modid = GoodDogMod.MOD_ID)
public final class LeadHome {

    private static final int TICK_INTERVAL = 10;
    private static final double FOUND_DISTANCE = 3.0;

    /** A blown whistle: where and when. Consent expires (whistleFreshTicks). */
    public record WhistleCall(BlockPos pos, long gameTime) {}

    private static final Map<UUID, WhistleCall> WHISTLES = new HashMap<>();

    /** A find-run in flight: the trail's endpoint + optional rescue target. */
    public static final class Trail {
        final Vec3 target;
        final String kind;
        @Nullable
        final UUID rescueTarget;
        boolean towing;

        Trail(Vec3 target, String kind, @Nullable UUID rescueTarget) {
            this.target = target;
            this.kind = kind;
            this.rescueTarget = rescueTarget;
        }
    }

    private static final Map<Wolf, Trail> TRAILS = new WeakHashMap<>();

    static {
        DogWork.registerBusyCheck(dog -> trailing(dog) != null);
    }

    public enum Result {
        STARTED, GUIDING, NOT_TRAINED, NO_DEATH_POINT, OWNER_OFFLINE,
        NOT_YOUR_DOG, NOT_LOST, NO_CONSENT, ALREADY_ON_A_TRAIL
    }

    /** The rescue whistle's flag path — the item and the debug verb both land here. */
    public static void blowWhistle(UUID player, BlockPos where, long gameTime) {
        synchronized (WHISTLES) {
            WHISTLES.put(player, new WhistleCall(where, gameTime));
        }
        GoodDogMod.LOGGER.info("rescue whistle blown by {} at ({}, {}, {})",
                player, where.getX(), where.getY(), where.getZ());
    }

    @Nullable
    public static WhistleCall freshWhistle(UUID player, long now) {
        synchronized (WHISTLES) {
            WhistleCall call = WHISTLES.get(player);
            if (call == null || now - call.gameTime() > GoodDogConfig.WHISTLE_FRESH_TICKS.get()) {
                return null;
            }
            return call;
        }
    }

    public static void clearWhistle(UUID player) {
        synchronized (WHISTLES) {
            WHISTLES.remove(player);
        }
    }

    /** Trail (a): the owner's last death point. */
    public static Result trailDeathPoint(Wolf dog) {
        Result gate = gate(dog);
        if (gate != null) {
            return gate;
        }
        if (!(dog.getOwner() instanceof ServerPlayer owner)) {
            return Result.OWNER_OFFLINE;
        }
        var death = owner.getLastDeathLocation();
        if (death.isEmpty() || death.get().dimension() != dog.level().dimension()) {
            return Result.NO_DEATH_POINT;
        }
        return begin(dog, owner, Vec3.atBottomCenterOf(death.get().pos()), "death point", null);
    }

    /** Trail (b): one of the owner's own lost dogs. */
    public static Result trailLostDog(Wolf dog, Wolf lost) {
        Result gate = gate(dog);
        if (gate != null) {
            return gate;
        }
        if (!lost.isTame() || lost.getOwnerUUID() == null
                || !lost.getOwnerUUID().equals(dog.getOwnerUUID())) {
            return Result.NOT_YOUR_DOG;
        }
        if (lost == dog) {
            return Result.NOT_LOST;
        }
        LivingEntity owner = dog.getOwner();
        return begin(dog, owner instanceof ServerPlayer p ? p : null,
                lost.position(), "lost dog", null);
    }

    /** Trail (c): a rescue-whistle player. Consent-only — no whistle, no trail. */
    public static Result trailRescue(Wolf dog, UUID player) {
        Result gate = gate(dog);
        if (gate != null) {
            return gate;
        }
        WhistleCall call = freshWhistle(player, dog.level().getGameTime());
        if (call == null) {
            return Result.NO_CONSENT;
        }
        return begin(dog, null, Vec3.atBottomCenterOf(call.pos()), "rescue", player);
    }

    @Nullable
    private static Result gate(Wolf dog) {
        if (!dog.getData(ModAttachments.DOG_TRAINING).hasSkill(Skills.LEAD_HOME)) {
            return Result.NOT_TRAINED;
        }
        if (trailing(dog) != null || Lead.guiding(dog) != null) {
            return Result.ALREADY_ON_A_TRAIL;
        }
        return null;
    }

    private static Result begin(Wolf dog, @Nullable ServerPlayer requester,
                                Vec3 target, String kind, @Nullable UUID rescueTarget) {
        if (requester != null) {
            // Find-and-guide: the requester is here, so the dog leads them in.
            Lead.start(dog, requester, target, "lead home: " + kind);
            return Result.GUIDING;
        }
        synchronized (TRAILS) {
            TRAILS.put(dog, new Trail(target, kind, rescueTarget));
        }
        GoodDogMod.LOGGER.info("{} runs the {} trail to ({}, {}, {})",
                dog.getName().getString(), kind,
                (int) target.x, (int) target.y, (int) target.z);
        return Result.STARTED;
    }

    @Nullable
    public static Trail trailing(Wolf dog) {
        synchronized (TRAILS) {
            return TRAILS.get(dog);
        }
    }

    public static boolean cancel(Wolf dog) {
        synchronized (TRAILS) {
            if (TRAILS.remove(dog) == null) {
                return false;
            }
        }
        dog.getNavigation().stop();
        return true;
    }

    @SubscribeEvent
    public static void onEntityTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof Wolf dog) || dog.level().isClientSide
                || dog.tickCount % TICK_INTERVAL != 0) {
            return;
        }
        Trail trail = trailing(dog);
        if (trail == null || !(dog.level() instanceof ServerLevel level)) {
            return;
        }
        if (trail.towing) {
            tow(dog, level, trail);
            return;
        }
        if (dog.position().distanceTo(trail.target) <= FOUND_DISTANCE) {
            arrive(dog, level, trail);
            return;
        }
        if (dog.getNavigation().isDone()) {
            Lead.legTo(dog, trail.target, 1.25);
        }
    }

    private static void arrive(Wolf dog, ServerLevel level, Trail trail) {
        DogSignals.emit(dog, DogSignal.FOUND, "lead home: " + trail.kind + " found");
        // Rescue: if the target is here and in water, tow them to shore first.
        if (trail.rescueTarget != null) {
            LivingEntity target = findRescueTarget(dog, level, trail.rescueTarget);
            if (target != null && target.isInWater()) {
                trail.towing = true;
                GoodDogMod.LOGGER.info("{} begins the water-tow of {}",
                        dog.getName().getString(), target.getName().getString());
                return;
            }
            clearWhistle(trail.rescueTarget);
        }
        GoodDogMod.LOGGER.info("{} finished the {} trail",
                dog.getName().getString(), trail.kind);
        cancel(dog);
    }

    /** The water-tow: pull the found swimmer shoreward until they're on land. */
    private static void tow(Wolf dog, ServerLevel level, Trail trail) {
        LivingEntity target = findRescueTarget(dog, level, trail.rescueTarget);
        if (target == null || !target.isInWater()) {
            if (target != null) {
                GoodDogMod.LOGGER.info("{} towed {} to shore",
                        dog.getName().getString(), target.getName().getString());
            }
            if (trail.rescueTarget != null) {
                clearWhistle(trail.rescueTarget);
            }
            cancel(dog);
            return;
        }
        // Shore = the nearest dry surface column around the swimmer.
        Vec3 shore = nearestShore(level, target.blockPosition());
        Vec3 pull = shore.subtract(target.position()).normalize().scale(0.35);
        target.setDeltaMovement(pull.x, Math.max(0.05, pull.y), pull.z);
        target.hurtMarked = true;
        DogWork.claim(dog, TICK_INTERVAL * 2);
        dog.getNavigation().moveTo(target, 1.1);
    }

    @Nullable
    private static LivingEntity findRescueTarget(Wolf dog, ServerLevel level, @Nullable UUID id) {
        if (id == null) {
            return null;
        }
        ServerPlayer player = level.getServer().getPlayerList().getPlayer(id);
        if (player != null) {
            return player;
        }
        // RCON/test path: any living entity with that UUID near the trail end.
        return level.getEntitiesOfClass(LivingEntity.class,
                        new AABB(dog.blockPosition()).inflate(16), e -> e.getUUID().equals(id))
                .stream().findFirst().orElse(null);
    }

    private static Vec3 nearestShore(ServerLevel level, BlockPos from) {
        for (int r = 1; r <= 16; r++) {
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != r) {
                        continue;
                    }
                    BlockPos column = from.offset(dx, 0, dz);
                    BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, column);
                    if (!level.getBlockState(top.below()).getFluidState().isSource()
                            && level.getBlockState(top.below()).isSolid()) {
                        return Vec3.atBottomCenterOf(top);
                    }
                }
            }
        }
        return Vec3.atBottomCenterOf(from);
    }

    private LeadHome() {}
}
