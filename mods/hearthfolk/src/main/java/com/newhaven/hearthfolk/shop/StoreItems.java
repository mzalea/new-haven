package com.newhaven.hearthfolk.shop;

import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;

/**
 * The one place that turns a store item-id string into a real {@link ItemStack}
 * and back (spec §3.4). Everything upstream — the stores, the stock tables, the
 * pure {@link OfferBuilder} — keeps items as opaque registry-id strings so the
 * economy stays Minecraft-free and unit-testable. Only here, at the trading
 * screen boundary, does an id become a concrete stack.
 *
 * <p>Plain items are {@code namespace:path}. A <b>potion variant</b> carries the
 * brew after a {@code #}: {@code minecraft:potion#night_vision} is the potion
 * item with a {@code night_vision} {@link PotionContents} component. This lets
 * the Herbalist (spec §5.3) sell night-vision and water-breathing as two
 * distinct store entries even though both are the single {@code minecraft:potion}
 * item — the suffix is the only thing that keeps them apart in the stores,
 * offers, and trade-completion mapping. The suffix round-trips exactly:
 * {@code toStoreId(toStack(id)) == id}.
 */
public final class StoreItems {

    /** Separates the base item id from its potion-variant suffix. */
    public static final char VARIANT_SEP = '#';

    private StoreItems() {}

    /**
     * Build a stack of {@code count} for a store id, applying a potion-variant
     * suffix as a {@link PotionContents} component. Empty if the base id names
     * no real item or the suffix names no real potion (the caller logs + skips).
     */
    public static ItemStack toStack(String storeId, int count) {
        int sep = storeId.indexOf(VARIANT_SEP);
        String baseId = sep < 0 ? storeId : storeId.substring(0, sep);
        String variant = sep < 0 ? null : storeId.substring(sep + 1);

        Item item = resolveItem(baseId);
        if (item == Items.AIR) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = new ItemStack(item, count);
        if (variant != null) {
            Optional<Holder.Reference<Potion>> potion = resolvePotion(variant);
            if (potion.isEmpty()) {
                return ItemStack.EMPTY; // unknown brew — skip rather than sell a water bottle
            }
            stack.set(DataComponents.POTION_CONTENTS, new PotionContents(potion.get()));
        }
        return stack;
    }

    /**
     * The inverse of {@link #toStack}: the store id a traded stack maps back to,
     * appending the potion-variant suffix when the stack carries a
     * {@link PotionContents} naming a specific brew. Keeps trade-completion
     * crediting the exact store entry the offer was built from.
     */
    public static String toStoreId(ItemStack stack) {
        String baseId = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        PotionContents contents = stack.get(DataComponents.POTION_CONTENTS);
        if (contents != null) {
            Optional<String> variant = contents.potion()
                    .flatMap(Holder::unwrapKey)
                    .map(key -> key.location().toString());
            if (variant.isPresent()) {
                return baseId + VARIANT_SEP + variant.get();
            }
        }
        return baseId;
    }

    private static Item resolveItem(String baseId) {
        ResourceLocation rl = ResourceLocation.tryParse(baseId);
        return rl == null ? Items.AIR : BuiltInRegistries.ITEM.get(rl);
    }

    private static Optional<Holder.Reference<Potion>> resolvePotion(String variant) {
        ResourceLocation rl = ResourceLocation.tryParse(variant);
        return rl == null ? Optional.empty() : BuiltInRegistries.POTION.getHolder(rl);
    }
}
