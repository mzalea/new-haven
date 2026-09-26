package com.newhaven.villagers;

import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;

/**
 * New Haven Villagers — an intentionally hollow villager mod.
 *
 * <p>For now villagers are ambient scenery only: no economy, no shops, no
 * schedules. This mod does exactly three things, and no more:
 * <ul>
 *   <li>gives villagers articulated humanoid arms so they visibly hold tools
 *       (client-only renderer swap, see {@link com.newhaven.villagers.client}),</li>
 *   <li>blocks the vanilla trade screen ({@link VillagerTradeBlock}) so players
 *       don't build villager halls expecting an economy we haven't shipped,</li>
 *   <li>stops villagers summoning iron golems ({@link VillagerGolemBlock}), so a
 *       villager pen is not an infinite iron farm.</li>
 * </ul>
 *
 * <p>No registered content, attachments, brains, or data — both behaviors ride
 * NeoForge events via {@code @EventBusSubscriber}, so the constructor is bare.
 */
@Mod(NewhavenVillagersMod.MOD_ID)
public final class NewhavenVillagersMod {
    public static final String MOD_ID = "newhaven_villagers";

    public NewhavenVillagersMod(IEventBus modBus, ModContainer container) {
        // Nothing to register: the arm renderer subscribes on the mod bus
        // (Dist.CLIENT); the trade and golem blocks subscribe on the game bus.
    }

    public static ResourceLocation rl(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }
}
