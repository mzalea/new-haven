package com.newhaven.hearthfolk;

import com.newhaven.hearthfolk.shop.HearthfolkBlockEntities;
import com.newhaven.hearthfolk.shop.HearthfolkBlocks;
import com.newhaven.hearthfolk.shop.HearthfolkItems;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;

/**
 * Entry point. Per Law 6 the client half is content-registration only; all
 * behavior, economy math, and role logic live server-side. Registration of the
 * mod's content (attachments, the shop stand block/BE, memories) is wired here
 * onto the mod bus.
 */
@Mod(HearthfolkMod.MOD_ID)
public final class HearthfolkMod {
    public static final String MOD_ID = "hearthfolk";

    public HearthfolkMod(IEventBus modBus, ModContainer container) {
        HearthfolkAttachments.ATTACHMENTS.register(modBus);
        HearthfolkBlocks.BLOCKS.register(modBus);
        HearthfolkItems.ITEMS.register(modBus);
        HearthfolkBlockEntities.BLOCK_ENTITIES.register(modBus);
    }

    public static ResourceLocation rl(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }
}
