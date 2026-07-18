package com.newhaven.hearthfolk.client;

import com.newhaven.hearthfolk.HearthfolkMod;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.world.entity.EntityType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

@EventBusSubscriber(modid = HearthfolkMod.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class HearthfolkClientEvents {
    public static final ModelLayerLocation VILLAGER_LAYER =
            new ModelLayerLocation(HearthfolkMod.rl("villager"), "main");

    private HearthfolkClientEvents() {
    }

    @SubscribeEvent
    static void onRegisterLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(VILLAGER_LAYER, HearthfolkVillagerModel::createBodyLayer);
    }

    @SubscribeEvent
    static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(EntityType.VILLAGER, HearthfolkVillagerRenderer::new);
    }
}
