package com.newhaven.hearthfolk.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.CustomHeadLayer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.layers.VillagerProfessionLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.npc.Villager;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public final class HearthfolkVillagerRenderer extends MobRenderer<Villager, HearthfolkVillagerModel> {
    private static final ResourceLocation VILLAGER_BASE_SKIN =
            ResourceLocation.withDefaultNamespace("textures/entity/villager/villager.png");

    public HearthfolkVillagerRenderer(EntityRendererProvider.Context context) {
        super(context, new HearthfolkVillagerModel(context.bakeLayer(HearthfolkClientEvents.VILLAGER_LAYER)), 0.5F);
        this.addLayer(new CustomHeadLayer<>(this, context.getModelSet(), context.getItemInHandRenderer()));
        this.addLayer(new VillagerProfessionLayer<>(this, context.getResourceManager(), "villager"));
        this.addLayer(new ItemInHandLayer<>(this, context.getItemInHandRenderer()));
    }

    @Override
    public ResourceLocation getTextureLocation(Villager entity) {
        return VILLAGER_BASE_SKIN;
    }

    @Override
    protected void scale(Villager entity, PoseStack poseStack, float partialTick) {
        float f = 0.9375F * entity.getAgeScale();
        poseStack.scale(f, f, f);
    }

    @Override
    protected float getShadowRadius(Villager entity) {
        float f = super.getShadowRadius(entity);
        return entity.isBaby() ? f * 0.5F : f;
    }
}
