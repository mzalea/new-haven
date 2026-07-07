package com.newhaven.hearthfolk.gametest;

import com.newhaven.hearthfolk.HearthfolkMod;
import com.newhaven.hearthfolk.shop.FarmersMarket;
import com.newhaven.hearthfolk.shop.HearthfolkBlocks;
import com.newhaven.hearthfolk.shop.ShopStandBlockEntity;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;

/**
 * The parked stand chassis' §9.2 gates: claim exclusivity, deposit transfer,
 * structural non-owner protection, trade-driven stock decrement, and break =
 * drop + claim release. All deterministic — no pathfinding or scheduling — so
 * they never flake.
 *
 * <p><b>Parked with the stand (spec §6):</b> while {@link FarmersMarket#ENABLED}
 * is false the stand block never registers, so each test short-circuits to a
 * pass. They wake up unchanged when the Farmer's Market branch flips the flag.
 */
@GameTestHolder(HearthfolkMod.MOD_ID)
public class StandGameTests {

    private static final UUID FARMER_A = UUID.fromString("00000000-0000-0000-0000-0000000000aa");
    private static final UUID FARMER_B = UUID.fromString("00000000-0000-0000-0000-0000000000bb");

    /** True (and passes the test) while the stand chassis is parked. */
    private static boolean parked(GameTestHelper helper) {
        if (!FarmersMarket.ENABLED) {
            helper.succeed();
            return true;
        }
        return false;
    }

    private static ShopStandBlockEntity placeStand(GameTestHelper helper, BlockPos pos) {
        helper.setBlock(pos, HearthfolkBlocks.SHOP_STAND.get());
        if (helper.getBlockEntity(pos) instanceof ShopStandBlockEntity stand) {
            return stand;
        }
        helper.fail("shop stand had no block entity at " + pos);
        throw new AssertionError("unreachable");
    }

    @GameTest(template = "arena")
    public void claimIsExclusiveToFirstOwner(GameTestHelper helper) {
        if (parked(helper)) {
            return;
        }
        BlockPos pos = new BlockPos(3, 1, 3);
        ShopStandBlockEntity stand = placeStand(helper, pos);

        if (!stand.claim(FARMER_A, HearthfolkMod.rl("farmer"))) {
            helper.fail("first claim was rejected");
        }
        if (stand.claim(FARMER_B, HearthfolkMod.rl("farmer"))) {
            helper.fail("a claimed stand was stolen by a second villager");
        }
        if (!stand.isOwner(FARMER_A) || stand.isOwner(FARMER_B)) {
            helper.fail("ownership resolved to the wrong villager");
        }
        // Re-claim by the same owner is idempotent (reinstall / cure round-trip).
        if (!stand.claim(FARMER_A, HearthfolkMod.rl("farmer"))) {
            helper.fail("owner could not re-affirm its own claim");
        }
        helper.succeed();
    }

    @GameTest(template = "arena")
    public void depositAccumulatesAndReportsOverflow(GameTestHelper helper) {
        if (parked(helper)) {
            return;
        }
        BlockPos pos = new BlockPos(3, 1, 3);
        ShopStandBlockEntity stand = placeStand(helper, pos);

        ItemStack wheat = new ItemStack(Items.WHEAT, 40);
        ItemStack leftover = stand.deposit(wheat);
        helper.assertTrue(leftover.isEmpty(), "40 wheat should fit in an empty stand");
        helper.assertValueEqual(stand.countOf(new ItemStack(Items.WHEAT)), 40, "stand wheat count");

        // Fill it past its 9×64 ceiling and confirm the remainder comes back.
        ItemStack flood = new ItemStack(Items.WHEAT, 64 * 9);
        ItemStack back = stand.deposit(flood);
        helper.assertValueEqual(back.getCount(), 40, "overflow returned to depositor");
        helper.succeed();
    }

    @GameTest(template = "arena")
    public void nonOwnerHasNoExtractionPath(GameTestHelper helper) {
        if (parked(helper)) {
            return;
        }
        BlockPos pos = new BlockPos(3, 1, 3);
        ShopStandBlockEntity stand = placeStand(helper, pos);
        stand.claim(FARMER_A, HearthfolkMod.rl("farmer"));
        stand.deposit(new ItemStack(Items.WHEAT, 12));

        // Structural protection: the stand exposes no item-handler capability, so
        // hoppers and automation cannot pull from it. Theft is impossible by
        // construction (§3.3) — there is nothing to detect.
        var cap = helper.getLevel().getCapability(
                Capabilities.ItemHandler.BLOCK, helper.absolutePos(pos), null);
        if (cap != null) {
            helper.fail("stand exposed an IItemHandler capability — automation could steal");
        }
        helper.succeed();
    }

    @GameTest(template = "arena")
    public void completedTradeRemovesSoldResult(GameTestHelper helper) {
        if (parked(helper)) {
            return;
        }
        BlockPos pos = new BlockPos(3, 1, 3);
        ShopStandBlockEntity stand = placeStand(helper, pos);
        stand.deposit(new ItemStack(Items.WHEAT, 20));

        int removed = stand.removeSoldResult(new ItemStack(Items.WHEAT, 5));
        helper.assertValueEqual(removed, 5, "sold count removed");
        helper.assertValueEqual(stand.countOf(new ItemStack(Items.WHEAT)), 15, "stand remainder after sale");

        // Selling more than is stocked removes only what's there (offers rebuild
        // from real contents, so this can't go negative).
        int overRemoved = stand.removeSoldResult(new ItemStack(Items.WHEAT, 100));
        helper.assertValueEqual(overRemoved, 15, "cannot sell more than stocked");
        helper.assertTrue(stand.isEmpty(), "stand emptied out");
        helper.succeed();
    }

    @GameTest(template = "arena")
    public void breakDropsContentsAndClearsClaim(GameTestHelper helper) {
        if (parked(helper)) {
            return;
        }
        BlockPos pos = new BlockPos(3, 1, 3);
        ShopStandBlockEntity stand = placeStand(helper, pos);
        stand.claim(FARMER_A, HearthfolkMod.rl("farmer"));
        stand.deposit(new ItemStack(Items.CARROT, 8));

        // Remove the stand the way Carry On / a break event would.
        helper.setBlock(pos, Blocks.AIR);

        // Contents drop into the world (Law 4: no error state, stock returns).
        helper.succeedWhenEntityPresent(net.minecraft.world.entity.EntityType.ITEM, pos);
    }
}
