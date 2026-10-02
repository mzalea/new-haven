package com.newhaven.followers;

import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;

/**
 * Followers: a player's tamed animals, kept on a per-player roster that outlives
 * the entity. A follower never dies (it runs off and comes home at first light),
 * walks with its owner in {@code PARTY} mode or keeps to an area in {@code STAY}
 * mode, and only party members count toward the cap. Server-side only.
 */
@Mod(NewHavenFollowersMod.MOD_ID)
public final class NewHavenFollowersMod {
    public static final String MOD_ID = "newhaven_followers";
    public static final org.slf4j.Logger LOGGER =
            org.slf4j.LoggerFactory.getLogger(MOD_ID);

    public NewHavenFollowersMod(IEventBus modBus, ModContainer container) {
        FollowerAttachments.ATTACHMENTS.register(modBus);
        LegacyGoodDog.ATTACHMENTS.register(modBus);
        container.registerConfig(ModConfig.Type.SERVER, FollowersConfig.SPEC);
    }

    public static ResourceLocation rl(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }
}
