package com.newhaven.foodeffects;

import javax.annotation.Nullable;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;

/**
 * The game-bus handler that applies a configured food's effects when it finishes being eaten.
 * Each effect is gated by {@link SeasonFilter}: an ungated effect always fires, a
 * {@code season_only}/{@code season_exclude} effect consults the current season (read via
 * {@link SeasonBridge}) only when {@code seasonal_effects_enabled} is on.
 *
 * <p>Server-side only. Nutrition/saturation come from the food component wired at load by
 * {@link FoodEffectsComponents}; this handler is purely the effect surface, so the two never
 * double-apply an effect.
 */
public final class FoodEffectsEvents {

    private FoodEffectsEvents() {}

    @SubscribeEvent
    public static void onFinishUsing(LivingEntityUseItemEvent.Finish event) {
        LivingEntity entity = event.getEntity();
        if (!(entity.level() instanceof ServerLevel level)) {
            return;
        }
        ItemStack stack = event.getItem();
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        FoodEntry entry = FoodEffectsRuntime.forItem(id);
        if (entry == null || entry.effects().isEmpty()) {
            return;
        }
        Season current = resolveSeason(level);
        for (EffectSpec spec : entry.effects()) {
            if (SeasonFilter.shouldApply(spec, current)) {
                applyEffect(entity, spec);
            }
        }
    }

    /**
     * The current season for gating, or {@code null} when seasonal effects are disabled (so a
     * {@code season_only} effect is skipped and ungated effects still fire).
     */
    @Nullable
    private static Season resolveSeason(ServerLevel level) {
        if (!FoodEffectsConfig.SEASONAL_EFFECTS_ENABLED.get()) {
            return null;
        }
        return SeasonBridge.current(level);
    }

    private static void applyEffect(LivingEntity entity, EffectSpec spec) {
        ResourceLocation effectId = ResourceLocation.tryParse(spec.effect());
        if (effectId == null) {
            return;
        }
        BuiltInRegistries.MOB_EFFECT.getHolder(effectId).ifPresent(holder ->
                entity.addEffect(new MobEffectInstance(holder, spec.durationTicks(), spec.amplifier())));
    }
}
