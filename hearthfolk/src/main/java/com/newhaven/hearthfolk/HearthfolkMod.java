package com.newhaven.hearthfolk;

import com.newhaven.hearthfolk.shop.FarmersMarket;
import com.newhaven.hearthfolk.shop.HearthfolkBlockEntities;
import com.newhaven.hearthfolk.shop.HearthfolkBlocks;
import com.newhaven.hearthfolk.shop.HearthfolkItems;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;

/**
 * Entry point. v1 is fully server-side (Law 6): the only registered content is
 * the data attachment; all behavior, economy math, and offer logic ride vanilla.
 * The shop-stand block/item/BE registrations are parked behind
 * {@link FarmersMarket#ENABLED} for the Farmer's Market branch (spec §6).
 */
@Mod(HearthfolkMod.MOD_ID)
public final class HearthfolkMod {
    public static final String MOD_ID = "hearthfolk";

    public HearthfolkMod(IEventBus modBus, ModContainer container) {
        HearthfolkAttachments.ATTACHMENTS.register(modBus);
        if (FarmersMarket.ENABLED) {
            HearthfolkBlocks.BLOCKS.register(modBus);
            HearthfolkItems.ITEMS.register(modBus);
            HearthfolkBlockEntities.BLOCK_ENTITIES.register(modBus);
        }
    }

    public static ResourceLocation rl(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }
}
