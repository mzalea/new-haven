package com.newhaven.hearthfolk.gametest;

import com.newhaven.hearthfolk.HearthfolkAttachments;
import com.newhaven.hearthfolk.HearthfolkMod;
import com.newhaven.hearthfolk.economy.Season;
import com.newhaven.hearthfolk.role.RoleInstaller;
import com.newhaven.hearthfolk.role.herbalist.HerbalistFlora;
import com.newhaven.hearthfolk.role.herbalist.HerbalistTheater;
import com.newhaven.hearthfolk.role.herbalist.HerbalistWork;
import com.newhaven.hearthfolk.shop.StoreItems;
import com.newhaven.hearthfolk.village.Village;
import com.newhaven.hearthfolk.village.VillageRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CaveVines;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.neoforged.neoforge.gametest.GameTestHolder;

/**
 * §5.3 Herbalist acceptance gate: role install, the berry round picking real
 * berries (and the bush regrowing to age 1), the brew loop crediting a
 * flora-gated batch to the stores, the no-flora degradation, and the potion
 * offers serving night-vision / water-breathing through the real trade path
 * with the store-id round-trip intact. Deterministic — villagers spawn with no
 * free will and the theater is ticked directly, no pathfinding timing (§9.2).
 */
@GameTestHolder(HearthfolkMod.MOD_ID)
public class HerbalistGameTests {

    private static final String NIGHT_VISION = "minecraft:potion#minecraft:night_vision";

    /**
     * The no-flora test's precondition is a property of the whole village leash,
     * which is much larger than this arena — berry bushes and flowers planted by
     * neighboring GameTest arenas fall inside it, and the batch layout (and so
     * the neighbors) varies with class-scan order. The test owns its
     * precondition instead of assuming isolation: sweep the same bounds
     * {@code HerbalistFlora.scan} reads (center ± radius, y ± 16) and clear
     * anything that would count — bushes, flowers, and the berrying cave vines
     * the glow-berry test plants (they persist and would bleed into a neighbor's
     * exact-zero assertion otherwise).
     */
    private static void clearFloraInLeash(ServerLevel level, Village village) {
        BlockPos center = village.center();
        int r = village.radius();
        int minY = Math.max(level.getMinBuildHeight(), center.getY() - 16);
        int maxY = Math.min(level.getMaxBuildHeight() - 1, center.getY() + 16);
        BlockPos.MutableBlockPos mutable = new BlockPos.MutableBlockPos();
        for (int x = center.getX() - r; x <= center.getX() + r; x++) {
            for (int z = center.getZ() - r; z <= center.getZ() + r; z++) {
                for (int y = minY; y <= maxY; y++) {
                    mutable.set(x, y, z);
                    BlockState state = level.getBlockState(mutable);
                    if (state.is(Blocks.SWEET_BERRY_BUSH) || state.is(BlockTags.FLOWERS)
                            || state.is(Blocks.CAVE_VINES) || state.is(Blocks.CAVE_VINES_PLANT)) {
                        level.setBlockAndUpdate(mutable.immutable(), Blocks.AIR.defaultBlockState());
                    }
                }
            }
        }
    }

    private static Villager herbalist(GameTestHelper helper, int x, int y, int z) {
        Villager villager = helper.spawnWithNoFreeWill(EntityType.VILLAGER, new BlockPos(x, y, z));
        villager.setVillagerData(villager.getVillagerData().setProfession(VillagerProfession.CLERIC));
        return villager;
    }

    /** Place a brewing stand and claim it as the herbalist's job site (POI untouched, §5.3). */
    private static BlockPos claimStand(GameTestHelper helper, Villager herbalist, int x, int y, int z) {
        helper.setBlock(new BlockPos(x, y, z), Blocks.BREWING_STAND);
        BlockPos abs = helper.absolutePos(new BlockPos(x, y, z));
        herbalist.getBrain().setMemory(MemoryModuleType.JOB_SITE,
                GlobalPos.of(helper.getLevel().dimension(), abs));
        return abs;
    }

    /** Place a ripe sweet-berry bush (age 3). */
    private static BlockPos ripeBush(GameTestHelper helper, int x, int y, int z) {
        helper.setBlock(new BlockPos(x, y, z),
                Blocks.SWEET_BERRY_BUSH.defaultBlockState().setValue(SweetBerryBushBlock.AGE, 3));
        return new BlockPos(x, y, z);
    }

    /** Hang a berrying cave vine under a stone ceiling (so it survives the block update). */
    private static BlockPos berryingVine(GameTestHelper helper, int x, int y, int z) {
        helper.setBlock(new BlockPos(x, y + 1, z), Blocks.STONE);
        helper.setBlock(new BlockPos(x, y, z),
                Blocks.CAVE_VINES.defaultBlockState().setValue(CaveVines.BERRIES, true));
        return new BlockPos(x, y, z);
    }

    @GameTest(template = "arena")
    public void herbalistRoleInstallsOnJoin(GameTestHelper helper) {
        VillageRegistry.get(helper.getLevel()).reset();
        ServerLevel level = helper.getLevel();

        Villager h = herbalist(helper, 4, 1, 4);
        RoleInstaller.install(level, h);

        var state = h.getData(HearthfolkAttachments.ROLE_STATE);
        helper.assertTrue(state.isInstalled(RoleInstaller.HERBALIST, RoleInstaller.HERBALIST_VERSION),
                "herbalist role flag/version not set");
        helper.assertTrue(VillageRegistry.get(level)
                        .findContaining(h.blockPosition()).isPresent(),
                "no village registered around the installed herbalist");
        helper.succeed();
    }

    /** §5.3.1: the round picks a ripe bush for real — berries banked, bush drops to age 1. */
    @GameTest(template = "arena")
    public void berryRoundPicksAndBushRegrows(GameTestHelper helper) {
        VillageRegistry.get(helper.getLevel()).reset();
        ServerLevel level = helper.getLevel();
        Villager h = herbalist(helper, 4, 1, 4);
        RoleInstaller.install(level, h);
        Village village = VillageRegistry.get(level)
                .findContaining(h.blockPosition()).orElseThrow();
        // Own the leash precondition (see clearFloraInLeash): the round must
        // have exactly this arena's bush as its target, not a neighbor's.
        clearFloraInLeash(level, village);
        BlockPos bush = ripeBush(helper, 4, 1, 5);
        BlockPos absBush = helper.absolutePos(bush);

        HerbalistTheater theater = new HerbalistTheater();
        theater.rollDay(0);
        helper.assertTrue(theater.hasBerryTargets(level, village), "ripe bush not found as a round target");
        boolean picked = false;
        for (int i = 0; i < 20 && !theater.roundDone(); i++) {
            picked |= theater.tickBerryRound(level, h, village, 10);
        }
        helper.assertTrue(picked, "round never picked the ripe bush");
        helper.assertTrue(theater.roundDone(), "round did not complete");
        helper.assertValueEqual(level.getBlockState(absBush).getValue(SweetBerryBushBlock.AGE),
                HerbalistFlora.PICKED_AGE, "picked bush age");
        helper.assertValueEqual(village.stores().count(HerbalistWork.SWEET_BERRIES),
                HerbalistWork.BERRIES_PER_BUSH, "berries banked");
        helper.assertValueEqual(village.economy().foodStock(), village.stores().total(),
                "ledger aggregate drifted from the per-item stores");
        helper.succeed();
    }

    /**
     * §5.3.1 second regrowing target: the round picks a berrying cave vine for
     * real — glow berries banked, {@code CaveVines.BERRIES} flipped false, the
     * vine block still there to re-berry (a clean mirror of the bush path).
     */
    @GameTest(template = "arena")
    public void berryRoundPicksGlowBerriesAndVineStays(GameTestHelper helper) {
        VillageRegistry.get(helper.getLevel()).reset();
        ServerLevel level = helper.getLevel();
        Villager h = herbalist(helper, 4, 1, 4);
        RoleInstaller.install(level, h);
        Village village = VillageRegistry.get(level)
                .findContaining(h.blockPosition()).orElseThrow();
        // Own the leash precondition: only this arena's vine is the round target.
        clearFloraInLeash(level, village);
        BlockPos vine = berryingVine(helper, 4, 1, 5);
        BlockPos absVine = helper.absolutePos(vine);

        HerbalistTheater theater = new HerbalistTheater();
        theater.rollDay(0);
        helper.assertTrue(theater.hasBerryTargets(level, village),
                "berrying cave vine not found as a round target");
        boolean picked = false;
        for (int i = 0; i < 20 && !theater.roundDone(); i++) {
            picked |= theater.tickBerryRound(level, h, village, 10);
        }
        helper.assertTrue(picked, "round never picked the berrying vine");
        helper.assertTrue(theater.roundDone(), "round did not complete");

        BlockState after = level.getBlockState(absVine);
        helper.assertTrue(after.is(Blocks.CAVE_VINES) || after.is(Blocks.CAVE_VINES_PLANT),
                "picking removed the vine block instead of just the berries");
        helper.assertTrue(!after.getValue(CaveVines.BERRIES),
                "vine still carries berries after being picked");
        helper.assertValueEqual(village.stores().count(HerbalistWork.GLOW_BERRIES),
                HerbalistWork.GLOW_BERRIES_PER_VINE, "glow berries banked");
        helper.assertValueEqual(village.economy().foodStock(), village.stores().total(),
                "ledger aggregate drifted from the per-item stores");
        helper.succeed();
    }

    /** §3.6 degradation: no qualifying flora → the round has no targets and takes nothing. */
    @GameTest(template = "arena")
    public void noFloraSkipsTheRoundCleanly(GameTestHelper helper) {
        VillageRegistry.get(helper.getLevel()).reset();
        ServerLevel level = helper.getLevel();
        Villager h = herbalist(helper, 4, 1, 4);
        RoleInstaller.install(level, h);
        Village village = VillageRegistry.get(level)
                .findContaining(h.blockPosition()).orElseThrow();
        clearFloraInLeash(level, village);

        HerbalistTheater theater = new HerbalistTheater();
        theater.rollDay(0);
        helper.assertTrue(!theater.hasBerryTargets(level, village),
                "empty village still reported round targets");
        helper.assertValueEqual(village.stores().total(), 0, "stores changed with no flora");
        helper.succeed();
    }

    /** §5.3.2: the brew loop credits a flora-gated batch at the claimed stand. */
    @GameTest(template = "arena")
    public void brewLoopCreditsStores(GameTestHelper helper) {
        VillageRegistry.get(helper.getLevel()).reset();
        ServerLevel level = helper.getLevel();
        Villager h = herbalist(helper, 4, 1, 4);
        RoleInstaller.install(level, h);
        Village village = VillageRegistry.get(level)
                .findContaining(h.blockPosition()).orElseThrow();
        claimStand(helper, h, 4, 1, 5);
        ripeBush(helper, 4, 1, 6); // one flora unit → non-zero brew capacity

        HerbalistTheater theater = new HerbalistTheater();
        theater.rollDay(0);
        boolean brewed = false;
        for (int i = 0; i < 60 && !brewed; i++) {
            brewed = theater.tickBrew(level, h, village, Season.SPRING, 10);
        }
        helper.assertTrue(brewed, "brew loop never credited a batch");
        helper.assertValueEqual(theater.brewedToday(), 1, "brew counter did not track");
        helper.assertTrue(theater.lastBrew().isPresent(), "no last-brew recorded");
        helper.assertTrue(village.stores().total() > 0, "no brew landed in the stores");
        helper.assertValueEqual(village.economy().foodStock(), village.stores().total(),
                "ledger aggregate drifted from the per-item stores");
        helper.assertTrue(!h.getItemBySlot(EquipmentSlot.MAINHAND).isEmpty(),
                "brew beat left the hand empty (held-item honesty)");
        theater.release(h);
        helper.assertTrue(h.getItemBySlot(EquipmentSlot.MAINHAND).isEmpty(),
                "release did not restore the empty hand");
        helper.succeed();
    }

    /** §3.6: no flora → the brew loop stands and stirs but credits nothing. */
    @GameTest(template = "arena")
    public void noFloraBrewsNothing(GameTestHelper helper) {
        VillageRegistry.get(helper.getLevel()).reset();
        ServerLevel level = helper.getLevel();
        Villager h = herbalist(helper, 4, 1, 4);
        RoleInstaller.install(level, h);
        Village village = VillageRegistry.get(level)
                .findContaining(h.blockPosition()).orElseThrow();
        claimStand(helper, h, 4, 1, 5);
        clearFloraInLeash(level, village);

        HerbalistTheater theater = new HerbalistTheater();
        theater.rollDay(0);
        for (int i = 0; i < 60; i++) {
            helper.assertTrue(!theater.tickBrew(level, h, village, Season.SPRING, 10),
                    "flora-less stand still credited a brew");
        }
        helper.assertValueEqual(theater.brewedToday(), 0, "brewed from nothing");
        helper.assertValueEqual(village.stores().total(), 0, "stores changed from nothing");
        helper.succeed();
    }

    /**
     * The acceptance chain (§5.3): brewed potions in stores → a real night-vision
     * sell offer (component intact) → a completed trade decrements the exact
     * store variant, proving the id round-trips through {@link StoreItems}.
     */
    @GameTest(template = "arena")
    public void brewOffersServeAndTradeBackCleanly(GameTestHelper helper) {
        VillageRegistry.get(helper.getLevel()).reset();
        ServerLevel level = helper.getLevel();
        Villager h = herbalist(helper, 3, 1, 3);
        RoleInstaller.install(level, h);
        Village village = VillageRegistry.get(level)
                .findContaining(h.blockPosition()).orElseThrow();

        village.depositToStores(NIGHT_VISION, 3);
        com.newhaven.hearthfolk.shop.VillageShop.refreshOffers(level, h);

        MerchantOffer nvOffer = null;
        for (MerchantOffer o : h.getOffers()) {
            ItemStack result = o.getResult();
            if (result.is(Items.POTION)) {
                PotionContents pc = result.get(DataComponents.POTION_CONTENTS);
                if (pc != null && NIGHT_VISION.equals(StoreItems.toStoreId(result))) {
                    nvOffer = o;
                    break;
                }
            }
        }
        helper.assertTrue(nvOffer != null, "no night-vision potion sell offer with its brew intact");

        int sold = nvOffer.getResult().getCount();
        int before = village.stores().count(NIGHT_VISION);
        h.setTradingPlayer(helper.makeMockPlayer(GameType.SURVIVAL));
        h.notifyTrade(nvOffer);
        h.setTradingPlayer(null);
        helper.assertValueEqual(village.stores().count(NIGHT_VISION), before - sold,
                "night-vision store not decremented by the trade");
        helper.assertValueEqual(village.economy().foodStock(), village.stores().total(),
                "trade drifted the ledger from the stores");
        helper.succeed();
    }

    /** {@link StoreItems} round-trips a potion store id through a real stack. */
    @GameTest(template = "arena")
    public void potionStoreIdRoundTrips(GameTestHelper helper) {
        for (String brew : com.newhaven.hearthfolk.role.herbalist.HerbalistBrew.BREWS) {
            ItemStack stack = StoreItems.toStack(brew, 1);
            helper.assertTrue(!stack.isEmpty(), "brew id built an empty stack: " + brew);
            helper.assertValueEqual(StoreItems.toStoreId(stack), brew, "store id round-trip");
        }
        helper.succeed();
    }
}
