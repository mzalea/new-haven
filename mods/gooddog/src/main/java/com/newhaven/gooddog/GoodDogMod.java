package com.newhaven.gooddog;

import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

@Mod(GoodDogMod.MOD_ID)
public final class GoodDogMod {
    public static final String MOD_ID = "gooddog";
    public static final org.slf4j.Logger LOGGER =
            org.slf4j.LoggerFactory.getLogger(MOD_ID);

    public GoodDogMod(IEventBus modBus, ModContainer container) {
        ModAttachments.ATTACHMENTS.register(modBus);
        ModItems.ITEMS.register(modBus);
        container.registerConfig(ModConfig.Type.SERVER, GoodDogConfig.SPEC);
        modBus.addListener(GoodDogMod::registerPayloads);
    }

    private static void registerPayloads(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("1").optional();
        // Bird detection payloads: server → client. Handler references Xaero API directly; only load the
        // handler class when Xaero is present so a server-only or Xaero-free environment stays clean.
        if (ModList.get().isLoaded("xaeros_minimap")) {
            registrar.playToClient(BirdDetectionPayload.TYPE, BirdDetectionPayload.STREAM_CODEC,
                    BirdMinimapHandler::onDetection);
            registrar.playToClient(BirdDetectionClearPayload.TYPE, BirdDetectionClearPayload.STREAM_CODEC,
                    BirdMinimapHandler::onClear);
        } else {
            registrar.playToClient(BirdDetectionPayload.TYPE, BirdDetectionPayload.STREAM_CODEC,
                    (p, c) -> {});
            registrar.playToClient(BirdDetectionClearPayload.TYPE, BirdDetectionClearPayload.STREAM_CODEC,
                    (p, c) -> {});
        }
    }

    public static ResourceLocation rl(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }
}
