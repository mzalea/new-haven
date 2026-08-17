package com.newhaven.villagers.client;

import com.newhaven.villagers.NewhavenVillagersMod;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.world.entity.EntityType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** Swaps the vanilla villager renderer for the humanoid-armed one. */
@EventBusSubscriber(modid = NewhavenVillagersMod.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class VillagerArmClientEvents {
    public static final ModelLayerLocation VILLAGER_LAYER =
            new ModelLayerLocation(NewhavenVillagersMod.rl("villager"), "main");

    private VillagerArmClientEvents() {
    }

    @SubscribeEvent
    static void onRegisterLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(VILLAGER_LAYER, ArmedVillagerModel::createBodyLayer);
    }

    @SubscribeEvent
    static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(EntityType.VILLAGER, ArmedVillagerRenderer::new);
    }
}
