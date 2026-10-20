package com.newhaven.core;

import java.util.Set;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Registration for the creative-only Elder Portal interior block and its portal POI. */
public final class ElderPortalBlocks {
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(NewHavenCoreMod.MOD_ID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(NewHavenCoreMod.MOD_ID);
    public static final DeferredRegister<PoiType> POIS =
            DeferredRegister.create(Registries.POINT_OF_INTEREST_TYPE, NewHavenCoreMod.MOD_ID);

    public static final ResourceKey<PoiType> ELDER_PORTAL_POI_KEY = ResourceKey.create(
            Registries.POINT_OF_INTEREST_TYPE,
            ResourceLocation.fromNamespaceAndPath(NewHavenCoreMod.MOD_ID, "elder_portal")
    );

    public static final DeferredBlock<ElderPortalBlock> ELDER_PORTAL = BLOCKS.register(
            "elder_portal",
            () -> new ElderPortalBlock(BlockBehaviour.Properties.of()
                    .noCollission()
                    .strength(-1.0F)
                    .sound(SoundType.GLASS)
                    .lightLevel(state -> 7)
                    .pushReaction(PushReaction.BLOCK))
    );

    public static final DeferredHolder<PoiType, PoiType> ELDER_PORTAL_POI = POIS.register(
            "elder_portal",
            () -> new PoiType(Set.copyOf(ELDER_PORTAL.get().getStateDefinition().getPossibleStates()), 0, 1)
    );

    static {
        ITEMS.registerSimpleBlockItem(ELDER_PORTAL);
    }

    private ElderPortalBlocks() {
    }

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        POIS.register(modBus);
        modBus.addListener(ElderPortalBlocks::creativeTab);
    }

    private static void creativeTab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey().equals(CreativeModeTabs.OP_BLOCKS)) {
            event.accept(ELDER_PORTAL.get());
        }
    }
}
