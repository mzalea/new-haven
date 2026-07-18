package com.newhaven.gooddog.patrol;

import com.newhaven.gooddog.DogTraining;
import com.newhaven.gooddog.GoodDogConfig;
import com.newhaven.gooddog.GoodDogMod;
import com.newhaven.gooddog.ModAttachments;
import com.newhaven.gooddog.signals.DogSignal;
import com.newhaven.gooddog.signals.DogSignals;
import com.newhaven.gooddog.skills.Skills;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/**
 * G1 Alert (§5): posture + bark on threat in three classes; if a warned
 * threat keeps closing, <b>one harassing lunge</b> — knockback + chip damage
 * (the only damage in the mod) — then falls back to heel. Passive mode
 * (the dog ordered to sit) warns but never lunges — the G1 warn-only
 * exception to talents-work-in-passive.
 *
 * <p>A tick system rather than an AI goal on purpose: warning must run even
 * while the dog sits (vanilla's sit goal owns the movement flags), and the
 * spec flags goal-priority fights as the known risk area. Works on the RCON
 * test's NoAI dogs for the same reason.
 */
@EventBusSubscriber(modid = GoodDogMod.MOD_ID)
public final class AlertSystem {

    private static final int SCAN_INTERVAL = 10;
    private static final String LUNGE_COOLDOWN_KEY = "alert_lunge";

    /** Transient per-dog warning memory: signal class → game time last warned. */
    private static final Map<Wolf, Map<DogSignal, Long>> WARNED = new WeakHashMap<>();

    @SubscribeEvent
    public static void onEntityTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof Wolf dog) || dog.level().isClientSide
                || dog.tickCount % SCAN_INTERVAL != 0 || !dog.isTame()) {
            return;
        }
        DogTraining t = dog.getData(ModAttachments.DOG_TRAINING);
        if (!t.hasSkill(Skills.ALERT)) {
            return;
        }
        List<Mob> threats = Threats.scan(dog, GoodDogConfig.ALERT_RADIUS.get());
        if (threats.isEmpty()) {
            return;
        }
        DogSignal posture = Threats.classify(threats);
        long now = dog.level().getGameTime();

        Map<DogSignal, Long> warned = WARNED.computeIfAbsent(dog, d -> new HashMap<>());
        Long lastWarn = warned.get(posture);
        if (lastWarn == null || now - lastWarn >= GoodDogConfig.ALERT_REWARN_TICKS.get()) {
            warned.put(posture, now);
            DogSignals.emit(dog, posture, "threat " + threats.get(0).getType().toShortString()
                    + " x" + threats.size());
        }

        // The single harassing lunge: only past the warning, only closing threats,
        // never in passive mode (sitting), and on its own cooldown.
        Mob nearest = threats.get(0);
        boolean closing = dog.distanceTo(nearest) <= GoodDogConfig.ALERT_CLOSE_DISTANCE.get();
        if (!closing || dog.isOrderedToSit() || t.onCooldown(LUNGE_COOLDOWN_KEY, now)) {
            return;
        }
        lunge(dog, nearest, t, now);
    }

    private static void lunge(Wolf dog, Mob threat, DogTraining t, long now) {
        // Knockback + chip, then heel. Zero further engagement until cooldown.
        Vec3 away = threat.position().subtract(dog.position());
        threat.hurt(dog.damageSources().mobAttack(dog),
                (float) (double) GoodDogConfig.ALERT_CHIP_DAMAGE.get());
        threat.knockback(0.8, -away.x, -away.z);
        dog.setDeltaMovement(away.normalize().scale(0.4).add(0, 0.3, 0));

        long cooldownTicks = GoodDogConfig.ALERT_LUNGE_COOLDOWN_SECONDS.get() * 20L;
        dog.setData(ModAttachments.DOG_TRAINING,
                dog.getData(ModAttachments.DOG_TRAINING)
                        .withCooldown(LUNGE_COOLDOWN_KEY, now + cooldownTicks));
        GoodDogMod.LOGGER.info("{} alert lunge at {} (then heel)",
                dog.getName().getString(), threat.getType().toShortString());

        LivingEntity owner = dog.getOwner();
        if (owner != null) {
            com.newhaven.gooddog.skills.DogWork.claim(dog, 60);
            dog.getNavigation().moveTo(owner, 1.2);
        } else {
            dog.getNavigation().stop();
        }
    }

    private AlertSystem() {}
}
