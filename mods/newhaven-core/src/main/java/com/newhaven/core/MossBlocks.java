package com.newhaven.core;

import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Moss slab: the one slab vanilla never gave moss. Same block properties as the moss block
 * (soft, hoe-mineable, moss sounds), vanilla moss texture, crafts three-for-six like every other
 * slab. Built for turf on floating islands: with slab light on it lets the sky through.
 */
public final class MossBlocks {
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(NewHavenCoreMod.MOD_ID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(NewHavenCoreMod.MOD_ID);

    public static final DeferredBlock<Block> MOSS_SLAB = BLOCKS.register("moss_slab",
            () -> new SlabBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.MOSS_BLOCK)));

    static {
        ITEMS.registerSimpleBlockItem(MOSS_SLAB);
    }

    private MossBlocks() {
    }

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        modBus.addListener(MossBlocks::creativeTab);
    }

    private static void creativeTab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey().equals(CreativeModeTabs.NATURAL_BLOCKS)) {
            event.insertAfter(Blocks.MOSS_BLOCK.asItem().getDefaultInstance(), MOSS_SLAB.get().asItem().getDefaultInstance(),
                    net.minecraft.world.item.CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS);
        }
    }
}
