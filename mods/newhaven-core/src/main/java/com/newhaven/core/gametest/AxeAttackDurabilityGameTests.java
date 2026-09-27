package com.newhaven.core.gametest;

import com.newhaven.core.NewHavenCoreConfig;
import com.newhaven.core.NewHavenCoreMod;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * GitHub issue #175: an axe entity hit must cost the same durability as a sword (1, not vanilla's 2),
 * while block-breaking wear stays vanilla for every tool. Backs {@link
 * com.newhaven.core.mixin.AxeAttackDurabilityMixin}.
 */
@GameTestHolder(NewHavenCoreMod.MOD_ID)
// Reuse NewHavenCoreGameTests' shipped arena NBT instead of duplicating it.
@PrefixGameTestTemplate(false)
public class AxeAttackDurabilityGameTests {

    @GameTest(template = "newhavencoregametests.arena")
    public void axeEntityHitCostsOneDurabilityLikeASword(GameTestHelper helper) {
        helper.assertTrue(NewHavenCoreConfig.AXE_ATTACK_DURABILITY_ENABLED.get(),
                "this gate assumes axe/sword parity is enabled (the shipped default)");

        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        Cow target = helper.spawn(EntityType.COW, new BlockPos(3, 2, 3));

        ItemStack axe = new ItemStack(Items.IRON_AXE);
        int axeDamageBefore = axe.getDamageValue();
        axe.postHurtEnemy(target, player);
        int axeDamageAfterHit = axe.getDamageValue();
        helper.assertTrue(axeDamageAfterHit - axeDamageBefore == 1,
                "an axe entity hit must cost 1 durability, cost " + (axeDamageAfterHit - axeDamageBefore));

        ItemStack sword = new ItemStack(Items.IRON_SWORD);
        int swordDamageBefore = sword.getDamageValue();
        sword.postHurtEnemy(target, player);
        int swordDamageAfterHit = sword.getDamageValue();
        helper.assertTrue(swordDamageAfterHit - swordDamageBefore == 1,
                "a sword entity hit costs 1 durability (unchanged baseline), cost "
                        + (swordDamageAfterHit - swordDamageBefore));

        // Block-breaking wear is a separate call path (Item.mineBlock, tool.damagePerBlock()) and must
        // stay vanilla (1) regardless of the entity-hit fix above.
        int axeDamageBeforeBlock = axe.getDamageValue();
        BlockState log = Blocks.OAK_LOG.defaultBlockState();
        player.setItemInHand(InteractionHand.MAIN_HAND, axe);
        axe.mineBlock(helper.getLevel(), log, helper.absolutePos(new BlockPos(1, 2, 1)), player);
        int axeDamageAfterBlock = axe.getDamageValue();
        helper.assertTrue(axeDamageAfterBlock - axeDamageBeforeBlock == 1,
                "an axe block break must still cost the vanilla 1 durability, cost "
                        + (axeDamageAfterBlock - axeDamageBeforeBlock));

        target.discard();
        helper.succeed();
    }

    /** With the config toggle off, an axe entity hit reverts to vanilla's 2 durability. */
    @GameTest(template = "newhavencoregametests.arena")
    public void disabledFlagRestoresVanillaAxeCost(GameTestHelper helper) {
        boolean previous = NewHavenCoreConfig.AXE_ATTACK_DURABILITY_ENABLED.get();
        NewHavenCoreConfig.AXE_ATTACK_DURABILITY_ENABLED.set(false);
        try {
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            Cow target = helper.spawn(EntityType.COW, new BlockPos(3, 2, 3));

            ItemStack axe = new ItemStack(Items.IRON_AXE);
            int before = axe.getDamageValue();
            axe.postHurtEnemy(target, player);
            int after = axe.getDamageValue();
            helper.assertTrue(after - before == 2,
                    "with the feature off, an axe entity hit must cost vanilla's 2 durability, cost "
                            + (after - before));

            target.discard();
        } finally {
            NewHavenCoreConfig.AXE_ATTACK_DURABILITY_ENABLED.set(previous);
        }
        helper.succeed();
    }
}
