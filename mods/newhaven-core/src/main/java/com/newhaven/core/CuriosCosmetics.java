package com.newhaven.core;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.client.CuriosRendererRegistry;
import top.theillusivec4.curios.api.client.ICurioRenderer;

import java.util.Map;

/**
 * Registers Curios slot renderers for items whose buffs are neutralised by the suppress-mixin package
 * but which are not natively Curios-aware: Vinery Winemaker armour (4 pieces) and the C&amp;C Acorn
 * Hat. Beachparty items already ship full Curios integration (their own ICurioRenderers + slot tags)
 * in their own jar, so they are NOT touched here.
 *
 * <p>Why this is needed at all: an item worn in a Curios slot is rendered by {@code CuriosLayer},
 * which calls {@link CuriosRendererRegistry#getRenderer} and only draws the item if a renderer is
 * registered. Vanilla {@code ArmorItem}s (Winemaker armour, Acorn Hat) have no such renderer, so they
 * sit invisible in a Curios slot. Their armour-slot rendering is unrelated — that path is vanilla's
 * {@code HumanoidArmorLayer}, which always draws any {@code ArmorItem} regardless of Curios. This class
 * closes the gap by registering a renderer that draws each item as its 3-D item model.
 *
 * <p>Helmet-type items use {@link ItemDisplayContext#HEAD} so the item model's head-display transform
 * is honoured (sits on the head); everything else uses {@link ItemDisplayContext#NONE} for a plain
 * floating 3-D model at the slot's world position.
 *
 * <p>Client-side only ({@code @EventBusSubscriber(value = Dist.CLIENT, bus = Bus.MOD)}), so none of
 * this loads on a dedicated server. Curios is always present at runtime (hard dep of Beachparty), so
 * the {@code compileOnly} dependency is always satisfied and no explicit mods.toml dependency is added.
 */
@EventBusSubscriber(value = Dist.CLIENT, modid = NewHavenCoreMod.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
public final class CuriosCosmetics {

    /**
     * Items to register Curios renderers for, mapped to the display context used when drawing the item
     * model: {@link ItemDisplayContext#HEAD} for helmet-type items, {@link ItemDisplayContext#NONE}
     * for the rest.
     */
    private static final Map<ResourceLocation, ItemDisplayContext> ITEMS = Map.of(
            ResourceLocation.parse("vinery:winemaker_helmet"),         ItemDisplayContext.HEAD,
            ResourceLocation.parse("vinery:winemaker_chestplate"),     ItemDisplayContext.NONE,
            ResourceLocation.parse("vinery:winemaker_leggings"),       ItemDisplayContext.NONE,
            ResourceLocation.parse("vinery:winemaker_boots"),          ItemDisplayContext.NONE,
            ResourceLocation.parse("crittersandcompanions:acorn_hat"), ItemDisplayContext.HEAD
    );

    private CuriosCosmetics() {}

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            for (var entry : ITEMS.entrySet()) {
                Item item = BuiltInRegistries.ITEM.get(entry.getKey());
                if (item == null) continue; // mod absent — no-op
                final ItemDisplayContext ctx = entry.getValue();
                CuriosRendererRegistry.register(item, () -> new ItemModelRenderer(ctx));
            }
        });
    }

    /** Renders the curio as its 3-D item model at the slot's world position. */
    private record ItemModelRenderer(ItemDisplayContext displayContext) implements ICurioRenderer {

        @Override
        public <T extends LivingEntity, M extends EntityModel<T>> void render(
                ItemStack stack, SlotContext slotContext, PoseStack poseStack,
                RenderLayerParent<T, M> renderLayerParent, MultiBufferSource multiBufferSource,
                int packedLight, float limbSwing, float limbSwingAmount, float partialTicks,
                float ageInTicks, float netHeadYaw, float headPitch) {

            Minecraft.getInstance().getItemRenderer().renderStatic(
                    stack, displayContext, packedLight, OverlayTexture.NO_OVERLAY,
                    poseStack, multiBufferSource, slotContext.entity().level(), 0);
        }
    }
}
