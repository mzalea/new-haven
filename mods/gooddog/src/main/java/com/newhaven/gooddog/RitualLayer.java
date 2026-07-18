package com.newhaven.gooddog;

import com.newhaven.gooddog.patrol.Threats;
import com.newhaven.gooddog.signals.DogSignal;
import com.newhaven.gooddog.signals.DogSignals;
import com.newhaven.gooddog.skills.Skills;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Ritual layer (§5 Phase 4 step 7): cross-cutting ceremonies that sit above
 * the career systems. Three behaviors live here: the first-job broadcast
 * (fires once per dog per session when a career job completes), the
 * retraining keepsake drop (see {@link Retraining#retireNow}), and Pack Howl
 * (★ pack trigger — scatter + audiovisual, NO buffs).
 */
public final class RitualLayer {

    /** Dogs that have already had their first-job broadcast this session. */
    private static final Set<UUID> ANNOUNCED = ConcurrentHashMap.newKeySet();

    /** Per-owner howl cooldown: ownerUUID → game tick when it expires. */
    private static final java.util.Map<UUID, Long> HOWL_COOLDOWNS = new ConcurrentHashMap<>();

    /** Cooldown between pack howls for the same owner's pack (30 s). */
    private static final int HOWL_COOLDOWN_TICKS = 600;
    /** Radius (blocks) of the scatter effect. */
    private static final double HOWL_SCATTER_RADIUS = 16.0;
    /**
     * Mobs at or below this max-health threshold count as "weak" for scatter
     * (zombies 20, skeletons 20, creepers 20, spiders 16 all qualify; iron
     * golems 100 and bosses never do).
     */
    private static final double HOWL_MAX_HEALTH = 24.0;
    /** Horizontal impulse applied to each scattered mob. */
    private static final double HOWL_KNOCKBACK = 1.8;

    public enum HowlResult { HOWLED, NO_PACK_STAR, ON_COOLDOWN, NOT_TRAINED }

    /**
     * Called at every career-job completion point. Broadcasts a server-wide
     * message the first time this dog finishes a career job (once per session
     * per dog). Returns true if the announcement fired.
     */
    public static boolean firstJobComplete(Wolf dog, String jobDescription) {
        if (!ANNOUNCED.add(dog.getUUID())) {
            return false;
        }
        DogTraining t = dog.getData(ModAttachments.DOG_TRAINING);
        String career = t.career().map(c -> c.key()).orElse("working");
        String msg = String.format("★ %s finished their first %s — a trained %s dog!",
                dog.getName().getString(), jobDescription, career);
        if (dog.level() instanceof ServerLevel level) {
            level.getServer().getPlayerList().broadcastSystemMessage(
                    Component.literal(msg), false);
        }
        GoodDogMod.LOGGER.info("ritual: {}", msg);
        return true;
    }

    /**
     * Pack Howl: requires 2+ ★-tier (TAKE_HOLD / MUSTER / LEAD_HOME) dogs in
     * the same owner's party. Scatters nearby weak hostiles (max health ≤ 24)
     * and plays the HOWL signal on all ★ party dogs. NO buffs — audiovisual
     * flourish only.
     */
    public static HowlResult tryHowl(Wolf dog) {
        DogTraining t = dog.getData(ModAttachments.DOG_TRAINING);
        if (!hasStarSkill(t)) {
            return HowlResult.NOT_TRAINED;
        }
        UUID ownerUUID = dog.getOwnerUUID();
        if (ownerUUID == null || !(dog.level() instanceof ServerLevel level)) {
            return HowlResult.NO_PACK_STAR;
        }
        long now = level.getGameTime();
        Long expires = HOWL_COOLDOWNS.get(ownerUUID);
        if (expires != null && now < expires) {
            return HowlResult.ON_COOLDOWN;
        }
        List<? extends Wolf> mates = PackRoster.partyDogs(level, ownerUUID, dog);
        boolean hasMate = mates.stream().anyMatch(
                w -> hasStarSkill(w.getData(ModAttachments.DOG_TRAINING)));
        if (!hasMate) {
            return HowlResult.NO_PACK_STAR;
        }
        HOWL_COOLDOWNS.put(ownerUUID, now + HOWL_COOLDOWN_TICKS);
        int scattered = scatterHostiles(dog, level);
        DogSignals.emit(dog, DogSignal.HOWL, "pack howl");
        for (Wolf mate : mates) {
            if (hasStarSkill(mate.getData(ModAttachments.DOG_TRAINING))) {
                DogSignals.emit(mate, DogSignal.HOWL, "pack howl");
            }
        }
        GoodDogMod.LOGGER.info("pack howl: {} leads — {} companion(s) join, {} hostile(s) scattered",
                dog.getName().getString(), mates.size(), scattered);
        return HowlResult.HOWLED;
    }

    private static boolean hasStarSkill(DogTraining t) {
        return t.hasSkill(Skills.TAKE_HOLD)
                || t.hasSkill(Skills.MUSTER)
                || t.hasSkill(Skills.LEAD_HOME);
    }

    /** Returns the count of mobs scattered. */
    private static int scatterHostiles(Wolf dog, ServerLevel level) {
        Vec3 origin = dog.position();
        List<Mob> targets = level.getEntitiesOfClass(Mob.class,
                new AABB(dog.blockPosition()).inflate(HOWL_SCATTER_RADIUS),
                e -> e instanceof Enemy && e.isAlive()
                        && e.getMaxHealth() <= HOWL_MAX_HEALTH
                        && !Threats.isBoss(e));
        for (Mob mob : targets) {
            Vec3 away = mob.position().subtract(origin);
            Vec3 push = (away.horizontalDistanceSqr() < 1e-4
                    ? new Vec3(1, 0, 0) : away.normalize())
                    .scale(HOWL_KNOCKBACK);
            mob.setDeltaMovement(push.x, 0.4, push.z);
            mob.hurtMarked = true;
        }
        return targets.size();
    }

    private RitualLayer() {}
}
