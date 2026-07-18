package com.newhaven.foodeffects;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.neoforged.neoforge.common.loot.IGlobalLootModifier;
import net.neoforged.neoforge.common.loot.LootModifier;

/**
 * Global loot modifier that strips any item in {@code #newhaven:loot_firewall} from every loot
 * roll — no {@code loot_table_id} condition, so it covers vanilla, structure, archaeology, and
 * any future mod table automatically. Registered in {@link FoodEffectsMod}.
 */
public final class LootFirewallModifier extends LootModifier {

    static final TagKey<Item> FIREWALL_TAG = TagKey.create(
            Registries.ITEM, ResourceLocation.fromNamespaceAndPath("newhaven", "loot_firewall"));

    public static final MapCodec<LootFirewallModifier> CODEC = RecordCodecBuilder.mapCodec(inst ->
            LootModifier.codecStart(inst).apply(inst, LootFirewallModifier::new));

    public LootFirewallModifier(LootItemCondition[] conditions) {
        super(conditions);
    }

    @Override
    protected ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> generatedLoot, LootContext context) {
        generatedLoot.removeIf(stack -> stack.is(FIREWALL_TAG));
        return generatedLoot;
    }

    @Override
    public MapCodec<? extends IGlobalLootModifier> codec() {
        return CODEC;
    }
}
