package com.newhaven.gooddog.patrol;

import com.newhaven.gooddog.GoodDogConfig;
import com.newhaven.gooddog.GoodDogMod;
import com.newhaven.gooddog.ModAttachments;
import com.newhaven.gooddog.RitualLayer;
import com.newhaven.gooddog.skills.Skills;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import org.jetbrains.annotations.Nullable;

/**
 * G3 ★Take Hold (§5): a <i>commanded</i> single-target pin — the held mob
 * can't move or attack, takes <b>zero damage</b>, and stays pinned until the
 * owner releases the dog or the dog is hit {@code holdBreakHits} times. One
 * hold at a time; no bosses, ever. Group-PvE crowd control: "my dog is
 * holding the vindicator, focus the evoker."
 *
 * <p>The {@code /gooddog hold|release} debug verbs drive this same validated
 * path the whistle/GUI will call.
 */
@EventBusSubscriber(modid = GoodDogMod.MOD_ID)
public final class HoldManager {

    public enum StartResult { HELD, NOT_TRAINED, ALREADY_HOLDING, NO_BOSSES, NOT_HOSTILE, DEAD }

    /** A live pin: the target, its anchor point, and hits the dog has taken. */
    public static final class Hold {
        final Mob target;
        final Vec3 anchor;
        int hitsTaken;

        Hold(Mob target) {
            this.target = target;
            this.anchor = target.position();
        }

        public Mob target() {
            return target;
        }

        public int hitsTaken() {
            return hitsTaken;
        }
    }

    private static final Map<Wolf, Hold> HOLDS = new WeakHashMap<>();

    static {
        // A pinning dog owns its legs (see DogWork: owner-offline auto-sit).
        com.newhaven.gooddog.skills.DogWork.registerBusyCheck(dog -> holding(dog) != null);
    }

    /** Start a pin. Validations mirror §5 G3 exactly. */
    public static StartResult start(Wolf dog, Mob target) {
        if (!dog.getData(ModAttachments.DOG_TRAINING).hasSkill(Skills.TAKE_HOLD)) {
            return StartResult.NOT_TRAINED;
        }
        synchronized (HOLDS) {
            if (HOLDS.containsKey(dog)) {
                return StartResult.ALREADY_HOLDING;
            }
        }
        if (Threats.isBoss(target)) {
            return StartResult.NO_BOSSES;
        }
        if (!(target instanceof Enemy)) {
            return StartResult.NOT_HOSTILE;
        }
        if (!target.isAlive() || !dog.isAlive()) {
            return StartResult.DEAD;
        }
        synchronized (HOLDS) {
            HOLDS.put(dog, new Hold(target));
        }
        dog.getNavigation().moveTo(target, 1.4);
        RitualLayer.firstJobComplete(dog, "take hold");
        GoodDogMod.LOGGER.info("{} takes hold of {} (pin, zero damage)",
                dog.getName().getString(), target.getType().toShortString());
        return StartResult.HELD;
    }

    /** Release the dog's pin (owner command, or the pin broke). */
    public static boolean release(Wolf dog, String reason) {
        Hold hold;
        synchronized (HOLDS) {
            hold = HOLDS.remove(dog);
        }
        if (hold == null) {
            return false;
        }
        GoodDogMod.LOGGER.info("{} released its hold on {} ({})",
                dog.getName().getString(), hold.target.getType().toShortString(), reason);
        dog.getNavigation().stop();
        return true;
    }

    @Nullable
    public static Hold holding(Wolf dog) {
        synchronized (HOLDS) {
            return HOLDS.get(dog);
        }
    }

    /** The pin itself: each dog tick, the held mob stays put and disengaged. */
    @SubscribeEvent
    public static void onEntityTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof Wolf dog) || dog.level().isClientSide) {
            return;
        }
        Hold hold = holding(dog);
        if (hold == null) {
            return;
        }
        Mob target = hold.target;
        if (!target.isAlive() || target.isRemoved() || !dog.isAlive()) {
            release(dog, target.isAlive() ? "dog down" : "target down");
            return;
        }
        // Pinned: can't move (anchored), can't attack (target cleared), zero damage.
        target.setTarget(null);
        target.getNavigation().stop();
        target.setDeltaMovement(Vec3.ZERO);
        if (target.position().distanceToSqr(hold.anchor) > 0.25) {
            target.teleportTo(hold.anchor.x, hold.anchor.y, hold.anchor.z);
        }
        // The dog stays latched at the target's side.
        if (dog.distanceToSqr(target) > 4.0) {
            dog.getNavigation().moveTo(target, 1.4);
        }
    }

    /** Two hits on the dog break the pin (§5 G3). */
    @SubscribeEvent
    public static void onDogDamaged(LivingDamageEvent.Post event) {
        if (!(event.getEntity() instanceof Wolf dog) || event.getNewDamage() <= 0) {
            return;
        }
        Hold hold = holding(dog);
        if (hold == null) {
            return;
        }
        hold.hitsTaken++;
        if (hold.hitsTaken >= GoodDogConfig.HOLD_BREAK_HITS.get()) {
            release(dog, "pin broken — dog hit " + hold.hitsTaken + " times");
        }
    }

    private HoldManager() {}
}
