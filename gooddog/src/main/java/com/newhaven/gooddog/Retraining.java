package com.newhaven.gooddog;

import com.newhaven.gooddog.skills.Skill;
import com.newhaven.gooddog.skills.SkillTree;
import java.util.Optional;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/**
 * The retraining ceremony (§5): Biscuit + one night's sleep at home. Feeding
 * the Retraining Biscuit only <i>requests</i> the change; it completes on the
 * first day rollover the dog spends home (bonded, not in the party). Career
 * points are then refunded and the career cleared while learned cross-line
 * commands persist — see {@link SkillTree#retrain}. The old career collar
 * tag keepsake drop lands with the ritual layer (Phase 4 step 7).
 */
@EventBusSubscriber(modid = GoodDogMod.MOD_ID)
public final class Retraining {

    /** Same day arithmetic as the care loop's daily caps. */
    private static final long TICKS_PER_DAY = 24000L;

    /** How often (ticks) a pending retraining checks for completion. */
    private static final int CHECK_INTERVAL = 100;

    public enum RequestResult { REQUESTED, NO_CAREER, ALREADY_PENDING }

    /** Feed-the-biscuit entry point: mark the dog as sleeping on it. */
    public static RequestResult request(Wolf dog) {
        DogTraining t = dog.getData(ModAttachments.DOG_TRAINING);
        if (t.career().isEmpty()) {
            return RequestResult.NO_CAREER;
        }
        if (t.retrainPending()) {
            return RequestResult.ALREADY_PENDING;
        }
        dog.setData(ModAttachments.DOG_TRAINING,
                t.withRetrainRequestedDay(currentDay(dog)));
        return RequestResult.REQUESTED;
    }

    /**
     * Complete a pending retraining if the night has passed and the dog is
     * home. Returns the retired career when it completed this call.
     */
    public static Optional<Skill.Line> tryComplete(Wolf dog) {
        DogTraining t = dog.getData(ModAttachments.DOG_TRAINING);
        if (!t.retrainPending()
                || currentDay(dog) <= t.retrainRequestedDay()
                || !t.bonded() || t.inParty()) {
            return Optional.empty();
        }
        return retireNow(dog);
    }

    /**
     * Retire the dog's career immediately: captures the keepsake collar while
     * the career is still recorded, calls {@link SkillTree#retrain}, then drops
     * the collar at the dog's position. Used by {@link #tryComplete} and the
     * debug {@code /gooddog retrain now} command.
     */
    public static Optional<Skill.Line> retireNow(Wolf dog) {
        ItemStack keepsake = Revival.keepsakeFor(dog);
        Optional<Skill.Line> old = SkillTree.retrain(dog);
        old.ifPresent(career -> dropTag(dog, keepsake, career));
        return old;
    }

    private static void dropTag(Wolf dog, ItemStack keepsake, Skill.Line career) {
        ItemEntity drop = new ItemEntity(dog.level(),
                dog.getX(), dog.getY(), dog.getZ(), keepsake);
        drop.setDefaultPickUpDelay();
        dog.level().addFreshEntity(drop);
        GoodDogMod.LOGGER.info("{} retired its {} career — collar tag dropped",
                dog.getName().getString(), career.key());
    }

    @SubscribeEvent
    public static void onEntityTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof Wolf dog) || dog.level().isClientSide
                || dog.tickCount % CHECK_INTERVAL != 0 || !dog.isTame()) {
            return;
        }
        tryComplete(dog);
    }

    private static long currentDay(Wolf dog) {
        return dog.level().getDayTime() / TICKS_PER_DAY;
    }

    private Retraining() {}
}
