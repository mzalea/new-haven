package com.newhaven.core.gametest;

import com.newhaven.core.MossBlocks;
import com.newhaven.core.NewHavenCoreMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Optional;

/** The moss slab as the game sees it: registered, tagged, crafted three-for-six, drops like a slab. */
@GameTestHolder(NewHavenCoreMod.MOD_ID)
@PrefixGameTestTemplate(false)
public class MossSlabGameTests {

    private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(NewHavenCoreMod.MOD_ID, "moss_slab");

    @GameTest(template = "newhavencoregametests.arena")
    public void mossSlabIsASlabWithMossProperties(GameTestHelper helper) {
        Block block = BuiltInRegistries.BLOCK.get(ID);
        helper.assertTrue(block instanceof SlabBlock, "newhaven_core:moss_slab must be a SlabBlock, was " + block);
        BlockState state = block.defaultBlockState();
        helper.assertTrue(state.is(BlockTags.SLABS), "moss slab must carry minecraft:slabs");
        helper.assertTrue(state.is(BlockTags.MINEABLE_WITH_HOE), "moss slab must be hoe-mineable like moss");
        helper.assertTrue(state.getSoundType() == SoundType.MOSS, "moss slab must sound like moss");
        helper.assertTrue(block.asItem().getDefaultInstance().is(ItemTags.SLABS), "moss slab item must carry minecraft:slabs");
        helper.succeed();
    }

    @GameTest(template = "newhavencoregametests.arena")
    public void threeMossBlocksCraftSixSlabs(GameTestHelper helper) {
        Optional<RecipeHolder<?>> recipe = helper.getLevel().getRecipeManager().byKey(ID);
        helper.assertTrue(recipe.isPresent(), "recipe newhaven_core:moss_slab must exist");
        ItemStack result = recipe.get().value().getResultItem(helper.getLevel().registryAccess());
        helper.assertTrue(result.is(MossBlocks.MOSS_SLAB.get().asItem()) && result.getCount() == 6,
                "recipe must yield 6 moss slabs, yielded " + result);
        boolean usesMoss = recipe.get().value().getIngredients().stream()
                .allMatch(i -> i.test(new ItemStack(Items.MOSS_BLOCK)));
        helper.assertTrue(usesMoss, "every ingredient must accept a moss block");
        helper.succeed();
    }

    @GameTest(template = "newhavencoregametests.arena")
    public void doubleMossSlabDropsTwo(GameTestHelper helper) {
        BlockPos pos = new BlockPos(3, 2, 3);
        BlockState dbl = MossBlocks.MOSS_SLAB.get().defaultBlockState().setValue(SlabBlock.TYPE, SlabType.DOUBLE);
        helper.setBlock(pos, dbl);
        List<ItemStack> drops = Block.getDrops(dbl, helper.getLevel(), helper.absolutePos(pos), null);
        int count = drops.stream().filter(s -> s.is(MossBlocks.MOSS_SLAB.get().asItem())).mapToInt(ItemStack::getCount).sum();
        helper.assertTrue(count == 2, "a double moss slab must drop 2 slabs, dropped " + count);
        helper.setBlock(pos, Blocks.AIR);
        helper.succeed();
    }
}
