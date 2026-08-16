package com.newhaven.core;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.AbstractFish;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

/**
 * Keeps predatory mobs in the world but stops them slaughtering the passive fish population, so the
 * pack's rivers and oceans don't fill up with dying fish. Only players and genuine fish-eaters (otters)
 * are left able to kill a fish.
 *
 * <p>Two layers, both server-side and matched by behavior rather than by mod (no compile/runtime
 * dependency on the predator mods — a no-op when they're absent):
 * <ol>
 *   <li><b>Target-goal strip</b> — as a non-otter mob joins the level, any {@link NearestAttackableTargetGoal}
 *       whose target type is a {@link WaterAnimal} (Upgrade Aquatic pike hunts {@code AbstractFish};
 *       Naturalist anglerfish hunts {@code WaterAnimal}) is removed, so the predator no longer even
 *       chases fish. Goals that hunt land mobs or players (e.g. a pike's turtle goal, a guardian's
 *       player goal) target types that are not water animals and are left untouched.</li>
 *   <li><b>Damage backstop</b> — any remaining mob damage to a fish is cancelled outright. This covers
 *       predators whose targeting is too broad to strip safely ({@code LivingEntity}-typed goals such as
 *       Naturalist blobfish, or vanilla axolotls) without disarming them against players.</li>
 * </ol>
 *
 * <p>Otters keep hunting fish (they're the one intended fish-eater); players can always catch fish; and
 * environmental death (suffocation, lava, despawn) is unaffected — only mob predation is neutralized.
 */
public final class FishPredatorPeaceEvents {

    /** The single mob allowed to keep eating fish. Players are handled separately (they aren't Mobs). */
    private static final ResourceLocation OTTER =
            ResourceLocation.fromNamespaceAndPath("crittersandcompanions", "otter");

    /**
     * {@link NearestAttackableTargetGoal}'s {@code targetType} (a Mojmap field), resolved once. If it
     * can't be read the goal-strip is skipped and the damage backstop alone protects the fish.
     */
    private static final Field TARGET_TYPE = resolveTargetTypeField();

    private FishPredatorPeaceEvents() {}

    private static Field resolveTargetTypeField() {
        try {
            Field f = NearestAttackableTargetGoal.class.getDeclaredField("targetType");
            f.setAccessible(true);
            return f;
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }

    private static boolean isOtter(Mob mob) {
        return OTTER.equals(BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()));
    }

    @SubscribeEvent
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide) {
            return;
        }
        if (!NewHavenCoreConfig.FISH_PREDATOR_PEACE_ENABLED.get() || TARGET_TYPE == null) {
            return;
        }
        if (!(event.getEntity() instanceof Mob mob) || isOtter(mob)) {
            return;
        }

        List<Goal> fishHunts = new ArrayList<>();
        for (WrappedGoal wrapped : mob.targetSelector.getAvailableGoals()) {
            if (wrapped.getGoal() instanceof NearestAttackableTargetGoal<?> nat && huntsWaterAnimals(nat)) {
                fishHunts.add(nat);
            }
        }
        for (Goal g : fishHunts) {
            mob.targetSelector.removeGoal(g);
        }
    }

    /** True when this goal's declared target type is a water animal (fish, or the water-animal base). */
    private static boolean huntsWaterAnimals(NearestAttackableTargetGoal<?> goal) {
        try {
            Object targetType = TARGET_TYPE.get(goal);
            return targetType instanceof Class<?> cls && WaterAnimal.class.isAssignableFrom(cls);
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }

    @SubscribeEvent
    public static void onFishIncomingDamage(LivingIncomingDamageEvent event) {
        if (!NewHavenCoreConfig.FISH_PREDATOR_PEACE_ENABLED.get()) {
            return;
        }
        if (!(event.getEntity() instanceof AbstractFish)) {
            return;
        }
        // Only mob predation is blocked. Players (not Mobs) and the environment can still kill fish.
        if (event.getSource().getEntity() instanceof Mob attacker && !isOtter(attacker)) {
            event.setCanceled(true);
        }
    }
}
