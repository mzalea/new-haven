package com.newhaven.foodeffects.gametest;

import com.newhaven.foodeffects.EffectSpec;
import com.newhaven.foodeffects.FoodEffectsEvents;
import com.newhaven.foodeffects.FoodEffectsMod;
import com.newhaven.foodeffects.FoodEffectsRuntime;
import com.newhaven.foodeffects.FoodEntry;
import com.newhaven.foodeffects.Season;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;

/**
 * Integration gate for Food Effects. These prove what the pure {@code SeasonFilterTest} /
 * {@code FoodEffectsDataTest} cannot reach: a configured entry flows through
 * {@link FoodEffectsRuntime} into the live {@code LivingEntityUseItemEvent.Finish} handler,
 * resolves a real {@code MobEffect} from the registry, and applies it to a real entity — with the
 * seasonal gate consulting the live (Serene-Seasons-absent → spring) season path.
 *
 * <p>Each test installs its own runtime config, then eats and asserts <em>synchronously</em>
 * (no {@code runAfterDelay} between install and assert), so the process-global runtime is never
 * observed mid-swap by a sibling test.
 */
@GameTestHolder(FoodEffectsMod.MOD_ID)
public class FoodEffectsGameTests {

    /** Drive the real eat handler for {@code stack} being finished by {@code cow}. */
    private static void eat(Cow cow, ItemStack stack) {
        FoodEffectsEvents.onFinishUsing(new LivingEntityUseItemEvent.Finish(cow, stack, 0, stack));
    }

    /** Smoke: an ungated effect on a configured item fires when the item finishes being eaten. */
    @GameTest(template = "arena")
    public void configuredFoodAppliesUngatedEffectOnEat(GameTestHelper helper) {
        FoodEffectsRuntime.install(List.of(new FoodEntry(
                "minecraft:apple", Optional.empty(), Optional.empty(),
                List.of(new EffectSpec("minecraft:speed", 200, 0, null, null)))));

        Cow cow = helper.spawn(EntityType.COW, new BlockPos(2, 2, 2));
        eat(cow, new ItemStack(Items.APPLE));

        helper.assertTrue(cow.hasEffect(MobEffects.MOVEMENT_SPEED),
                "eating a configured food should apply its ungated effect");
        helper.succeed();
    }

    /**
     * Seasonal gate, both directions in one test: with Serene Seasons absent the season resolves
     * to spring, so a {@code season_only=spring} effect fires while a {@code season_only=winter}
     * effect is skipped.
     */
    @GameTest(template = "arena")
    public void seasonalEffectRespectsCurrentSeason(GameTestHelper helper) {
        FoodEffectsRuntime.install(List.of(new FoodEntry(
                "minecraft:apple", Optional.empty(), Optional.empty(),
                List.of(
                        new EffectSpec("minecraft:regeneration", 200, 0, Season.SPRING, null),
                        new EffectSpec("minecraft:poison", 200, 0, Season.WINTER, null)))));

        Cow cow = helper.spawn(EntityType.COW, new BlockPos(2, 2, 2));
        eat(cow, new ItemStack(Items.APPLE));

        helper.assertTrue(cow.hasEffect(MobEffects.REGENERATION),
                "spring-only effect should fire when the season is spring");
        helper.assertFalse(cow.hasEffect(MobEffects.POISON),
                "winter-only effect should be skipped when the season is spring");
        helper.succeed();
    }
}
