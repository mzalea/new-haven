package com.newhaven.foodeffects;

import java.util.List;
import java.util.Optional;

/**
 * One item's food-component override: which item, optional nutrition/saturation to write into
 * its {@code minecraft:food} component, and the effects it applies when eaten. Pure data (the
 * item id stays a string) so {@link FoodEffectsData} parses and unit-tests without Minecraft.
 *
 * @param item       item resource location, e.g. {@code "minecraft:apple"}
 * @param nutrition  hunger points restored; empty = leave the item's existing nutrition
 * @param saturation saturation modifier; empty = leave the item's existing saturation
 * @param effects    effects applied on eat (may be empty)
 */
public record FoodEntry(
        String item,
        Optional<Integer> nutrition,
        Optional<Float> saturation,
        List<EffectSpec> effects) {

    public FoodEntry {
        effects = List.copyOf(effects);
    }

    /** True when this entry specifies a nutrition or saturation value to write to the food component. */
    public boolean hasFoodOverride() {
        return nutrition.isPresent() || saturation.isPresent();
    }
}
