package com.newhaven.gooddog;

import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;

@Mod(GoodDogMod.MOD_ID)
public final class GoodDogMod {
    public static final String MOD_ID = "gooddog";

    public GoodDogMod(IEventBus modBus, ModContainer container) {
        ModAttachments.ATTACHMENTS.register(modBus);
        container.registerConfig(ModConfig.Type.SERVER, GoodDogConfig.SPEC);
    }

    public static ResourceLocation rl(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }
}
