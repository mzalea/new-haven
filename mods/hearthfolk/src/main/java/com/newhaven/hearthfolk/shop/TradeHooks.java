package com.newhaven.hearthfolk.shop;

import com.newhaven.hearthfolk.HearthfolkAttachments;
import com.newhaven.hearthfolk.HearthfolkMod;
import com.newhaven.hearthfolk.VillagerRoleState;
import com.newhaven.hearthfolk.village.Village;
import com.newhaven.hearthfolk.village.VillageRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.MerchantOffer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.TradeWithVillagerEvent;

/**
 * The trade-completion hook resolved in the §8.1 spike: NeoForge's
 * {@link TradeWithVillagerEvent} (server bus, fired from
 * {@code AbstractVillager#notifyTrade}) is sufficient — no mixin. On a completed
 * trade we pull the sold result from the village stores and credit the emeralds
 * the player paid to the village treasury (§3.4/§3.5). The vanilla offer's uses
 * already ticked up, so stock and remaining uses stay in step until the next
 * interact rebuilds the offers from the stores anyway.
 *
 * <p>The village can only ever hold emeralds players actually put in, which is
 * the structural kill of the villager-emerald-printing exploit.
 */
@EventBusSubscriber(modid = HearthfolkMod.MOD_ID)
public final class TradeHooks {

    private TradeHooks() {}

    @SubscribeEvent
    public static void onTrade(TradeWithVillagerEvent event) {
        if (!(event.getAbstractVillager() instanceof Villager villager)) {
            return; // wandering traders sell nothing of ours
        }
        if (!(villager.level() instanceof ServerLevel level)) {
            return;
        }
        VillagerRoleState state = villager.getData(HearthfolkAttachments.ROLE_STATE);
        if (state.role().isEmpty()) {
            return; // vanilla-only villager; its trades are its own business
        }
        VillageRegistry registry = VillageRegistry.get(level);
        Village village = registry.findContaining(villager.blockPosition()).orElse(null);
        if (village == null) {
            return; // villager wandered out of any village — Law 4, no error state
        }

        MerchantOffer offer = event.getMerchantOffer();
        ItemStack result = offer.getResult();
        if (result.is(Items.EMERALD)) {
            // Buy-offer (§3.4/§4.1.1): the player sold crops to the village.
            // The crops arrive as resellable stock; the treasury pays out the
            // emeralds the offer promised.
            ItemStack crop = cropCost(offer);
            if (!crop.isEmpty()) {
                String itemId = BuiltInRegistries.ITEM.getKey(crop.getItem()).toString();
                village.applyBuy(itemId, crop.getCount(), result.getCount());
            }
        } else {
            // Sell-offer: the player bought goods from the stores. Map back
            // through StoreItems so a potion variant (§5.3) credits the exact
            // store entry it was sold from, not the shared potion item.
            String itemId = StoreItems.toStoreId(result);
            village.applyTrade(itemId, result.getCount(), emeraldsPaid(offer));
        }
        registry.setDirty();
    }

    /** Emeralds the player handed over across both cost slots (a sell). */
    private static int emeraldsPaid(MerchantOffer offer) {
        int total = 0;
        if (offer.getCostA().is(Items.EMERALD)) {
            total += offer.getCostA().getCount();
        }
        if (offer.getCostB().is(Items.EMERALD)) {
            total += offer.getCostB().getCount();
        }
        return total;
    }

    /** The non-emerald cost slot of a buy offer — the crops the player brings. */
    private static ItemStack cropCost(MerchantOffer offer) {
        if (!offer.getCostA().isEmpty() && !offer.getCostA().is(Items.EMERALD)) {
            return offer.getCostA();
        }
        return offer.getCostB();
    }
}
