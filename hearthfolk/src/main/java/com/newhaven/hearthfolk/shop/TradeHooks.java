package com.newhaven.hearthfolk.shop;

import com.newhaven.hearthfolk.HearthfolkAttachments;
import com.newhaven.hearthfolk.HearthfolkMod;
import com.newhaven.hearthfolk.VillagerRoleState;
import com.newhaven.hearthfolk.village.Village;
import com.newhaven.hearthfolk.village.VillageRegistry;
import java.util.Optional;
import net.minecraft.core.BlockPos;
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
 * trade we drain the sold result from the villager's claimed stand and credit
 * the emeralds the player paid to the village treasury (§3.4/§3.5).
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
            return; // wandering traders have no stand
        }
        if (!(villager.level() instanceof ServerLevel level)) {
            return;
        }
        VillagerRoleState state = villager.getData(HearthfolkAttachments.ROLE_STATE);
        Optional<BlockPos> claimed = state.claimedStand();
        if (claimed.isEmpty()) {
            return; // vanilla-only villager; nothing to reconcile
        }
        BlockPos standPos = claimed.get();
        if (!level.isLoaded(standPos)
                || !(level.getBlockEntity(standPos) instanceof ShopStandBlockEntity stand)) {
            return; // stand unloaded or gone — Law 4, no error state
        }

        MerchantOffer offer = event.getMerchantOffer();
        ItemStack result = offer.getResult();
        int sold = stand.removeSoldResult(result);
        int emeralds = emeraldsPaid(offer);

        VillageRegistry registry = VillageRegistry.get(level);
        Village village = registry.findContaining(standPos).orElse(null);
        if (village != null) {
            village.setEconomy(village.economy().withTrade(sold, emeralds));
            registry.setDirty();
        }
    }

    /** Emeralds the player handed over across both cost slots. */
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
}
