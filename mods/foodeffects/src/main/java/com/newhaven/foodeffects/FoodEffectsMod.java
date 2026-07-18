package com.newhaven.foodeffects;

import com.mojang.serialization.MapCodec;
import java.util.function.Supplier;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.loot.IGlobalLootModifier;
import net.neoforged.neoforge.event.ModifyDefaultComponentsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * Entry point. Food Effects is server-side and data-driven: it reads {@code food_effects.json}
 * once at construction, patches each configured item's {@code minecraft:food} component on the
 * mod bus (post-registration), and applies season-gated effects on eat via a game-bus handler.
 * No mixins — the food component goes through NeoForge's {@link ModifyDefaultComponentsEvent} and
 * the effects through {@code LivingEntityUseItemEvent.Finish}. Ships vanilla-neutral: the JSON is
 * an empty array until the §4 datapack pass fills it.
 *
 * <p>Also registers the {@link LootFirewallModifier} GLM serializer so the datapack's
 * {@code global_loot_modifiers.json} can reference {@code foodeffects:loot_firewall}.
 */
@Mod(FoodEffectsMod.MOD_ID)
public final class FoodEffectsMod {

    public static final String MOD_ID = "foodeffects";

    public static final DeferredRegister<MapCodec<? extends IGlobalLootModifier>> GLM_SERIALIZERS =
            DeferredRegister.create(NeoForgeRegistries.GLOBAL_LOOT_MODIFIER_SERIALIZERS, MOD_ID);

    @SuppressWarnings("unused")
    private static final Supplier<MapCodec<LootFirewallModifier>> LOOT_FIREWALL_CODEC =
            GLM_SERIALIZERS.register("loot_firewall", () -> LootFirewallModifier.CODEC);

    public FoodEffectsMod(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.COMMON, FoodEffectsConfig.SPEC);

        GLM_SERIALIZERS.register(modBus);

        // Read the shipped config from the classpath now, so the entries are ready before the
        // component-modify event fires later on this same mod bus.
        FoodEffectsRuntime.loadFromClasspath();
        CatchWrapperConfig.loadFromClasspath();

        // Patch item food components after registration (mod bus).
        modBus.addListener((ModifyDefaultComponentsEvent event) -> FoodEffectsComponents.onModifyComponents(event));

        // Apply effects on eat and lockbox supplement on fish (game bus).
        NeoForge.EVENT_BUS.register(FoodEffectsEvents.class);
        NeoForge.EVENT_BUS.register(CatchWrapperHandler.class);
    }
}
