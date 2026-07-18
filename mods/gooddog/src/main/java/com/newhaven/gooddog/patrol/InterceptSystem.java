package com.newhaven.gooddog.patrol;

import com.newhaven.gooddog.DogTraining;
import com.newhaven.gooddog.GoodDogConfig;
import com.newhaven.gooddog.GoodDogMod;
import com.newhaven.gooddog.ModAttachments;
import com.newhaven.gooddog.skills.Skills;
import java.util.List;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/**
 * G2 Intercept (§5): autonomous, reliable bodyblocking — the dog decides,
 * you don't command it. It interrupts a hostile that is bearing down on the
 * owner: dashes to the line, knocks the approach off-line (zero damage —
 * control, not DPS), then cools down. {@link #interceptNow} is the single
 * validated path; the autonomous scan and the {@code /gooddog intercept}
 * debug verb both call it, so RCON can drive the mechanic deterministically.
 */
@EventBusSubscriber(modid = GoodDogMod.MOD_ID)
public final class InterceptSystem {

    private static final int SCAN_INTERVAL = 10;
    private static final String COOLDOWN_KEY = "intercept";

    public enum Result { INTERCEPTED, ON_COOLDOWN, NOT_TRAINED, PASSIVE_SIT }

    @SubscribeEvent
    public static void onEntityTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof Wolf dog) || dog.level().isClientSide
                || dog.tickCount % SCAN_INTERVAL != 0 || !dog.isTame()
                || dog.isOrderedToSit()) {
            return;
        }
        DogTraining t = dog.getData(ModAttachments.DOG_TRAINING);
        if (!t.hasSkill(Skills.INTERCEPT)
                || t.onCooldown(COOLDOWN_KEY, dog.level().getGameTime())) {
            return;
        }
        LivingEntity owner = dog.getOwner();
        if (owner == null) {
            return;
        }
        // A threat is "charging" when it has picked the owner as its target and
        // is inside the intercept radius, closing.
        List<Mob> threats = Threats.scan(dog, GoodDogConfig.INTERCEPT_RADIUS.get());
        for (Mob threat : threats) {
            if (threat.getTarget() == owner
                    && threat.getDeltaMovement().horizontalDistanceSqr() > 1.0e-4) {
                interceptNow(dog, threat);
                return;
            }
        }
    }

    /**
     * Execute a bodyblock on this threat: dash to the line between it and
     * whatever it is approaching, knock it off-line (zero damage), cool down.
     */
    public static Result interceptNow(Wolf dog, Mob threat) {
        DogTraining t = dog.getData(ModAttachments.DOG_TRAINING);
        if (!t.hasSkill(Skills.INTERCEPT)) {
            return Result.NOT_TRAINED;
        }
        if (dog.isOrderedToSit()) {
            return Result.PASSIVE_SIT;
        }
        long now = dog.level().getGameTime();
        if (t.onCooldown(COOLDOWN_KEY, now)) {
            return Result.ON_COOLDOWN;
        }

        LivingEntity protectee = dog.getOwner() != null ? dog.getOwner() : dog;
        Vec3 line = protectee.position().subtract(threat.position());
        Vec3 blockPoint = threat.position().add(line.scale(0.5));
        com.newhaven.gooddog.skills.DogWork.claim(dog, 60);
        dog.getNavigation().moveTo(blockPoint.x, blockPoint.y, blockPoint.z, 1.5);
        // The knock: off-line, zero damage. Control, not DPS.
        threat.knockback(1.2, line.x, line.z);
        threat.hurtMarked = true;

        dog.setData(ModAttachments.DOG_TRAINING, t.withCooldown(COOLDOWN_KEY,
                now + GoodDogConfig.INTERCEPT_COOLDOWN_SECONDS.get() * 20L));
        GoodDogMod.LOGGER.info("{} intercepted {} (bodyblock, zero damage)",
                dog.getName().getString(), threat.getType().toShortString());
        return Result.INTERCEPTED;
    }

    private InterceptSystem() {}
}
