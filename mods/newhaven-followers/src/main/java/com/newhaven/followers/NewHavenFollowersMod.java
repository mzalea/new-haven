package com.newhaven.followers;

import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;

@Mod(NewHavenFollowersMod.MOD_ID)
public final class NewHavenFollowersMod {
    public static final String MOD_ID = "newhaven_followers";
    public static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger(MOD_ID);

    public NewHavenFollowersMod(IEventBus modBus, ModContainer container) {
        FollowerAttachments.ATTACHMENTS.register(modBus);
        container.registerConfig(ModConfig.Type.SERVER, FollowersConfig.SPEC);

        IEventBus game = NeoForge.EVENT_BUS;
        game.addListener(Party::onTame);
        game.addListener(FollowerGoals::onJoin);
        game.addListener(Interactions::onInteract);
        game.addListener(NeverDieEvents::onDeath);
        game.addListener(Homecoming::onLogin);
        game.addListener(Homecoming::onServerTick);
    }

    public static ResourceLocation rl(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }
}
