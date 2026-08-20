package com.newhaven.core;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;

/**
 * Funnels tree propagation to Dynamic Trees seeds -- the "nuts" (Oak Acorn, Beechnut, Cedar Cone, ...).
 * DT's dynamic leaves already drop those seeds; this strips the competing vanilla-style SAPLING item from
 * every block drop so a felled or decayed tree returns its nut, never a sapling.
 *
 * <p>The discriminator is deliberate: Dynamic Trees registers {@code #dynamictrees:seeds} <em>into</em>
 * {@code #minecraft:saplings}, so the nuts are themselves members of the saplings tag. Removing anything in
 * {@code #minecraft:saplings} would delete the nuts too. The rule is therefore <b>in {@code
 * #minecraft:saplings} AND NOT in {@code #dynamictrees:seeds}</b> -- which keeps every DT nut while removing
 * vanilla, Vinery (apple/cherry), Ecologics (walnut/coconut/azalea), Meadow, Beachparty, and Upgrade Aquatic
 * saplings, plus any future mod sapling that joins the vanilla tag.
 *
 * <p>{@link BlockDropsEvent} is server-side and fires for both player breaks and leaf decay, so this covers
 * "from leaves or anything". Pairs with Dynamic Trees' {@code replaceVanillaSaplings=true}, which makes a
 * stray vanilla sapling that is still somehow planted grow as its dynamic tree. Gated on
 * {@link NewHavenCoreConfig#SAPLING_DROPS_DISABLED}; a no-op if the tags are absent (nothing matches).
 */
public final class SaplingDropEvents {

    private static final TagKey<Item> DYNAMIC_TREES_SEEDS =
            TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("dynamictrees", "seeds"));

    @SubscribeEvent
    public static void onBlockDrops(BlockDropsEvent event) {
        if (!NewHavenCoreConfig.SAPLING_DROPS_DISABLED.get()) {
            return;
        }
        event.getDrops().removeIf(SaplingDropEvents::isStrippedSapling);
    }

    private static boolean isStrippedSapling(ItemEntity entity) {
        ItemStack stack = entity.getItem();
        return stack.is(ItemTags.SAPLINGS) && !stack.is(DYNAMIC_TREES_SEEDS);
    }

    private SaplingDropEvents() {}
}
