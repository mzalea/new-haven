package com.newhaven.gooddog;

import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FollowOwnerGoal;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.animal.Wolf;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

/**
 * Applies the configured travel attributes and anticipating follow goal to
 * registered Good Dogs. Plain wolves are left unchanged.
 *
 * <p>Registration tunes an existing wolf in place. The join hook retunes loaded
 * and homecoming wolves from their persisted {@code DOG_ID}. Both paths are
 * idempotent.
 */
@EventBusSubscriber(modid = GoodDogMod.MOD_ID)
public final class FollowBehavior {

    private static final ResourceLocation SPEED_MODIFIER = GoodDogMod.rl("follow_speed");
    private static final ResourceLocation RANGE_MODIFIER = GoodDogMod.rl("follow_range");
    private static final ResourceLocation STEP_MODIFIER = GoodDogMod.rl("follow_step_height");
    private static final int VANILLA_FOLLOW_PRIORITY = 6;

    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide()
                && event.getEntity() instanceof Wolf wolf
                && wolf.getData(ModAttachments.DOG_ID).isPresent()) {
            tune(wolf);
        }
    }

    /** Bring a Good Dog's travel attributes and follow goal up to spec (idempotent). */
    public static void tune(Wolf dog) {
        applyAttributes(dog);
        swapFollowGoal(dog);
    }

    /** Remove Good Dog-specific behavior without replacing the wolf entity. */
    public static void restore(Wolf dog) {
        removeModifier(dog, Attributes.MOVEMENT_SPEED, SPEED_MODIFIER);
        removeModifier(dog, Attributes.FOLLOW_RANGE, RANGE_MODIFIER);
        removeModifier(dog, Attributes.STEP_HEIGHT, STEP_MODIFIER);
        restoreFollowGoal(dog);
    }

    private static void applyAttributes(Wolf dog) {
        setValue(dog, Attributes.MOVEMENT_SPEED, SPEED_MODIFIER, GoodDogConfig.FOLLOW_SPEED.get());
        setValue(dog, Attributes.FOLLOW_RANGE, RANGE_MODIFIER, GoodDogConfig.FOLLOW_RANGE.get());
        setValue(dog, Attributes.STEP_HEIGHT, STEP_MODIFIER, GoodDogConfig.STEP_HEIGHT.get());
    }

    private static void setValue(Wolf dog, Holder<Attribute> attribute,
                                 ResourceLocation modifierId, double value) {
        AttributeInstance instance = dog.getAttribute(attribute);
        if (instance != null) {
            instance.addOrReplacePermanentModifier(new AttributeModifier(modifierId,
                    value - instance.getBaseValue(), AttributeModifier.Operation.ADD_VALUE));
        }
    }

    private static void removeModifier(Wolf dog, Holder<Attribute> attribute, ResourceLocation modifierId) {
        AttributeInstance instance = dog.getAttribute(attribute);
        if (instance != null) {
            instance.removeModifier(modifierId);
        }
    }

    /**
     * Replace the goal in Wolf's vanilla follow slot. Goals added by other mods
     * at different priorities are left alone.
     */
    private static void swapFollowGoal(Wolf dog) {
        WrappedGoal vanilla = null;
        int vanillaGoals = 0;
        for (WrappedGoal wrapped : dog.goalSelector.getAvailableGoals()) {
            if (wrapped.getGoal() instanceof AnticipatingFollowOwnerGoal) {
                return; // already tuned
            }
            if (wrapped.getPriority() == VANILLA_FOLLOW_PRIORITY
                    && wrapped.getGoal().getClass() == FollowOwnerGoal.class) {
                vanilla = wrapped;
                vanillaGoals++;
            }
        }
        if (vanillaGoals != 1) {
            return;
        }
        int priority = vanilla.getPriority();
        dog.goalSelector.removeGoal(vanilla.getGoal());
        // speed 1.0, stop 2 match vanilla. startDistance 4 (vs vanilla 10) lets the
        // goal re-engage once the owner is 4+ blocks away rather than 10, cutting the
        // dead zone from ~8 blocks to 2.
        dog.goalSelector.addGoal(priority,
                new AnticipatingFollowOwnerGoal(dog, 1.0, 4.0F, 2.0F,
                        (FollowOwnerGoal) vanilla.getGoal()));
    }

    private static void restoreFollowGoal(Wolf dog) {
        WrappedGoal anticipating = null;
        for (WrappedGoal wrapped : dog.goalSelector.getAvailableGoals()) {
            if (wrapped.getGoal() instanceof AnticipatingFollowOwnerGoal) {
                anticipating = wrapped;
            }
        }
        if (anticipating == null) {
            return;
        }
        int priority = anticipating.getPriority();
        FollowOwnerGoal replaced = ((AnticipatingFollowOwnerGoal) anticipating.getGoal()).replacedGoal();
        dog.goalSelector.removeGoal(anticipating.getGoal());
        dog.goalSelector.addGoal(priority, replaced);
    }

    private FollowBehavior() {}
}
