package com.newhaven.core;

import com.newhaven.core.quests.QuestFirstsIntegration;
import com.newhaven.core.quests.QuestFirstsSyncPayload;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/**
 * Entry point for New Haven Core — the pack's server-side world-behavior mod. Config-gated features:
 * chunk-load growth catch-up (crops + baby animals), empty-server hibernation, snow that falls but only
 * sticks in real snow biomes, lie-down-anytime rest with a Well Rested buff, thrasher boat-hunting, and
 * drops-only-from-a-real-kill (attacker-less deaths drop nothing).
 *
 * <p>Hibernation and snow are Mixins (they cancel vanilla work no event exposes); catch-up, rest,
 * thrasher hunting, and natural-death drop suppression ride NeoForge game-bus events. See
 * {@code newhaven_core.mixins.json}.
 */
@Mod(NewHavenCoreMod.MOD_ID)
public final class NewHavenCoreMod {

    public static final String MOD_ID = "newhaven_core";

    public NewHavenCoreMod(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.COMMON, NewHavenCoreConfig.SPEC);
        NewHavenCoreAttachments.ATTACHMENTS.register(modBus);

        NeoForge.EVENT_BUS.register(CatchupEvents.class);
        NeoForge.EVENT_BUS.register(RestEvents.class);
        NeoForge.EVENT_BUS.register(ThrasherBoatEvents.class);
        NeoForge.EVENT_BUS.register(ThrasherSpawnEvents.class);
        NeoForge.EVENT_BUS.register(NightWolfPackEvents.class);
        NeoForge.EVENT_BUS.register(ClaimedLandIllagerEvents.class);
        NeoForge.EVENT_BUS.register(PredatorAggroEvents.class);
        NeoForge.EVENT_BUS.register(FishPredatorPeaceEvents.class);
        NeoForge.EVENT_BUS.register(BirdScoutEvents.class);
        NeoForge.EVENT_BUS.addListener(PetWhistleEvents::onEntityInteract);
        NeoForge.EVENT_BUS.register(NaturalDeathEvents.class);
        NeoForge.EVENT_BUS.register(SaplingDropEvents.class);
        NeoForge.EVENT_BUS.register(BuffSuppressionEvents.class);
        NeoForge.EVENT_BUS.register(WinemakerTooltipCleanup.class);
        NeoForge.EVENT_BUS.register(TreeLogMigration.class);
        NeoForge.EVENT_BUS.register(TreeArtifactCleanup.class);
        NeoForge.EVENT_BUS.register(WildlifeRepopulation.class);
        NeoForge.EVENT_BUS.register(WildlifeSpawnAuthority.class);
        NeoForge.EVENT_BUS.register(ChunkyAutoPause.class);
        NeoForge.EVENT_BUS.register(CalendarEvents.class);
        NeoForge.EVENT_BUS.register(GrappleCooldownEvents.class);

        // Client sync for quest server-firsts. Registered unconditionally (harmless without FTB — the
        // client mirror it fills is only read by the FTB quest-screen mixin) and optional() so a peer
        // that lacks the channel still connects.
        modBus.addListener(NewHavenCoreMod::registerPayloads);

        // DietDeathReset references the AppleSeed API, so register it only when the mod is present —
        // keeps the AppleSeed-free GameTest server and any pack without it free of NoClassDefFoundError.
        // QuestFirstsIntegration references the FTB Quests + Architectury APIs, so it is likewise only
        // touched when FTB Quests is loaded; absent it, startup is completely unaffected.
        modBus.addListener((FMLCommonSetupEvent event) -> {
            if (ModList.get().isLoaded("appleseed")) {
                event.enqueueWork(() -> NeoForge.EVENT_BUS.register(DietDeathReset.class));
            }
            if (ModList.get().isLoaded("ftbquests")) {
                event.enqueueWork(QuestFirstsIntegration::install);
            }
        });
    }

    private static void registerPayloads(RegisterPayloadHandlersEvent event) {
        event.registrar("1")
                .optional()
                .playToClient(QuestFirstsSyncPayload.TYPE, QuestFirstsSyncPayload.STREAM_CODEC,
                        QuestFirstsSyncPayload::handle);
    }
}
