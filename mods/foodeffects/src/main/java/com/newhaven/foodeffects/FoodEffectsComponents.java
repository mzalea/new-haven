package com.newhaven.foodeffects;

import java.util.List;
import java.util.Optional;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.ModifyDefaultComponentsEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Writes each configured item's {@code minecraft:food} component from {@link FoodEffectsRuntime}
 * via NeoForge's {@link ModifyDefaultComponentsEvent} (the mod-bus surface for patching an item's
 * default components after registration). Only nutrition/saturation are written here; effects are
 * applied on eat by {@link FoodEffectsEvents}, so seasonal gating stays dynamic.
 *
 * <p>An entry with neither nutrition nor saturation is left alone (its effects still fire on eat
 * as long as the item is already edible). An unknown item id is warned and skipped.
 */
public final class FoodEffectsComponents {

    private static final Logger LOGGER = LoggerFactory.getLogger(FoodEffectsComponents.class);

    private FoodEffectsComponents() {}

    public static void onModifyComponents(ModifyDefaultComponentsEvent event) {
        for (FoodEntry entry : FoodEffectsRuntime.entries()) {
            if (!entry.hasFoodOverride()) {
                continue;
            }
            ResourceLocation id = ResourceLocation.tryParse(entry.item());
            if (id == null) {
                continue; // already syntax-checked at parse time, but stay defensive
            }
            Optional<Item> item = net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(id);
            if (item.isEmpty()) {
                LOGGER.warn("Food Effects: item '{}' not found; skipping food-component override", id);
                continue;
            }
            FoodProperties food = buildFood(item.get(), entry);
            event.modify(item.get(), patch -> patch.set(DataComponents.FOOD, food));
            LOGGER.info("Food Effects: attached food (nutrition={}, saturation={}) to {}",
                    food.nutrition(), food.saturation(), id);
        }
    }

    /**
     * Build the item's new food component: override nutrition/saturation where the entry supplies
     * them, otherwise preserve the item's existing food values (or vanilla defaults for a
     * non-food item). Existing eat time / effects / convert-to are preserved untouched.
     */
    private static FoodProperties buildFood(Item item, FoodEntry entry) {
        FoodProperties existing = item.components().get(DataComponents.FOOD);
        int nutrition = entry.nutrition().orElse(existing != null ? existing.nutrition() : 0);
        float saturation = entry.saturation().orElse(existing != null ? existing.saturation() : 0.0F);
        boolean canAlwaysEat = existing != null && existing.canAlwaysEat();
        float eatSeconds = existing != null ? existing.eatSeconds() : 1.6F;
        Optional<ItemStack> convertsTo = existing != null ? existing.usingConvertsTo() : Optional.empty();
        List<FoodProperties.PossibleEffect> effects = existing != null ? existing.effects() : List.of();
        return new FoodProperties(nutrition, saturation, canAlwaysEat, eatSeconds, convertsTo, effects);
    }
}
