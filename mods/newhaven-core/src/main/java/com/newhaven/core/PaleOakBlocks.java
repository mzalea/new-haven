package com.newhaven.core;

import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.FireBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.PressurePlateBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockSetType;
import net.minecraft.world.level.block.state.properties.WoodType;
import net.minecraft.world.item.context.UseOnContext;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.common.ItemAbility;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.Supplier;

/**
 * The pale oak wood set from Minecraft 1.21.4, so the world can hold a pale oak tree (grown by Dynamic Trees through
 * the treepack) on 1.21.1. Blocks only: no Pale Garden biome, no Creaking. Vanilla block classes throughout; the
 * textures and models are the 1.21.4 ones as shipped by the MIT Pale Garden Backport.
 */
public final class PaleOakBlocks {
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(NewHavenCoreMod.MOD_ID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(NewHavenCoreMod.MOD_ID);

    static final BlockSetType SET_TYPE = BlockSetType.register(new BlockSetType(NewHavenCoreMod.MOD_ID + ":pale_oak"));
    static final WoodType WOOD_TYPE = WoodType.register(new WoodType(NewHavenCoreMod.MOD_ID + ":pale_oak", SET_TYPE));

    public static final DeferredBlock<Block> STRIPPED_LOG = block("stripped_pale_oak_log", () -> new RotatedPillarBlock(copy(Blocks.STRIPPED_DARK_OAK_LOG)));
    public static final DeferredBlock<Block> STRIPPED_WOOD = block("stripped_pale_oak_wood", () -> new RotatedPillarBlock(copy(Blocks.STRIPPED_DARK_OAK_WOOD)));
    public static final DeferredBlock<Block> LOG = block("pale_oak_log", () -> new StrippableLog(copy(Blocks.DARK_OAK_LOG), STRIPPED_LOG));
    public static final DeferredBlock<Block> WOOD = block("pale_oak_wood", () -> new StrippableLog(copy(Blocks.DARK_OAK_WOOD), STRIPPED_WOOD));
    public static final DeferredBlock<Block> PLANKS = block("pale_oak_planks", () -> new Block(copy(Blocks.DARK_OAK_PLANKS)));
    public static final DeferredBlock<Block> LEAVES = block("pale_oak_leaves", () -> new LeavesBlock(copy(Blocks.DARK_OAK_LEAVES)));
    public static final DeferredBlock<Block> SLAB = block("pale_oak_slab", () -> new SlabBlock(copy(Blocks.DARK_OAK_SLAB)));
    public static final DeferredBlock<Block> STAIRS = block("pale_oak_stairs", () -> new StairBlock(PLANKS.get().defaultBlockState(), copy(Blocks.DARK_OAK_STAIRS)));
    public static final DeferredBlock<Block> FENCE = block("pale_oak_fence", () -> new FenceBlock(copy(Blocks.DARK_OAK_FENCE)));
    public static final DeferredBlock<Block> FENCE_GATE = block("pale_oak_fence_gate", () -> new FenceGateBlock(WOOD_TYPE, copy(Blocks.DARK_OAK_FENCE_GATE)));
    public static final DeferredBlock<Block> BUTTON = block("pale_oak_button", () -> new ButtonBlock(SET_TYPE, 30, copy(Blocks.DARK_OAK_BUTTON)));
    public static final DeferredBlock<Block> PRESSURE_PLATE = block("pale_oak_pressure_plate", () -> new PressurePlateBlock(SET_TYPE, copy(Blocks.DARK_OAK_PRESSURE_PLATE)));
    public static final DeferredBlock<Block> DOOR = block("pale_oak_door", () -> new DoorBlock(SET_TYPE, copy(Blocks.DARK_OAK_DOOR)));
    public static final DeferredBlock<Block> TRAPDOOR = block("pale_oak_trapdoor", () -> new TrapDoorBlock(SET_TYPE, copy(Blocks.DARK_OAK_TRAPDOOR)));

    private static final List<DeferredBlock<Block>> ALL = List.of(LOG, WOOD, STRIPPED_LOG, STRIPPED_WOOD, PLANKS, LEAVES, SLAB, STAIRS, FENCE,
            FENCE_GATE, BUTTON, PRESSURE_PLATE, DOOR, TRAPDOOR);

    private PaleOakBlocks() {
    }

    private static BlockBehaviour.Properties copy(Block vanilla) {
        return BlockBehaviour.Properties.ofFullCopy(vanilla);
    }

    private static DeferredBlock<Block> block(String name, Supplier<Block> block) {
        DeferredBlock<Block> b = BLOCKS.register(name, block);
        ITEMS.registerSimpleBlockItem(b);
        return b;
    }

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        modBus.addListener(PaleOakBlocks::creativeTab);
        modBus.addListener(PaleOakBlocks::commonSetup);
    }

    private static void creativeTab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey().equals(CreativeModeTabs.BUILDING_BLOCKS)) {
            for (DeferredBlock<Block> b : ALL) event.accept(b.get());
        }
    }

    private static void commonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            // burns like the other woods
            FireBlock fire = (FireBlock) Blocks.FIRE;
            for (DeferredBlock<Block> b : List.of(LOG, WOOD, STRIPPED_LOG, STRIPPED_WOOD)) fire.setFlammable(b.get(), 5, 5);
            for (DeferredBlock<Block> b : List.of(PLANKS, SLAB, STAIRS, FENCE, FENCE_GATE)) fire.setFlammable(b.get(), 5, 20);
            fire.setFlammable(LEAVES.get(), 30, 60);
        });
    }

    /** A log an axe strips to its stripped twin. */
    static final class StrippableLog extends RotatedPillarBlock {
        private final Supplier<Block> stripped;

        StrippableLog(Properties properties, Supplier<Block> stripped) {
            super(properties);
            this.stripped = stripped;
        }

        @Override
        public @Nullable BlockState getToolModifiedState(BlockState state, UseOnContext context, ItemAbility ability, boolean simulate) {
            if (ability == ItemAbilities.AXE_STRIP) {
                return stripped.get().defaultBlockState().setValue(AXIS, state.getValue(AXIS));
            }
            return super.getToolModifiedState(state, context, ability, simulate);
        }
    }
}
