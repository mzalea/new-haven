package com.newhaven.foodeffects;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.ModifyDefaultComponentsEvent;

/**
 * Entry point. Food Effects is server-side and data-driven: it reads {@code food_effects.json}
 * once at construction, patches each configured item's {@code minecraft:food} component on the
 * mod bus (post-registration), and applies season-gated effects on eat via a game-bus handler.
 * No mixins — the food component goes through NeoForge's {@link ModifyDefaultComponentsEvent} and
 * the effects through {@code LivingEntityUseItemEvent.Finish}. Ships vanilla-neutral: the JSON is
 * an empty array until the §4 datapack pass fills it.
 */
@Mod(FoodEffectsMod.MOD_ID)
public final class FoodEffectsMod {

    public static final String MOD_ID = "foodeffects";

    public FoodEffectsMod(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.COMMON, FoodEffectsConfig.SPEC);

        // Read the shipped config from the classpath now, so the entries are ready before the
        // component-modify event fires later on this same mod bus.
        FoodEffectsRuntime.loadFromClasspath();

        // Patch item food components after registration (mod bus).
        modBus.addListener((ModifyDefaultComponentsEvent event) -> FoodEffectsComponents.onModifyComponents(event));

        // Apply effects on eat (game bus).
        NeoForge.EVENT_BUS.register(FoodEffectsEvents.class);
    }
}
