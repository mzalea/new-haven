package com.newhaven.hearthfolk.gametest;

import com.newhaven.hearthfolk.HearthfolkAttachments;
import com.newhaven.hearthfolk.HearthfolkMod;
import com.newhaven.hearthfolk.economy.Season;
import com.newhaven.hearthfolk.role.RoleInstaller;
import com.newhaven.hearthfolk.role.StockTable;
import com.newhaven.hearthfolk.role.StockTables;
import com.newhaven.hearthfolk.role.butcher.ButcherTheater;
import com.newhaven.hearthfolk.role.butcher.ButcherWork;
import com.newhaven.hearthfolk.role.fisher.FishingSpot;
import com.newhaven.hearthfolk.role.fisher.LocateFishingSpot;
import com.newhaven.hearthfolk.shop.OfferSpec;
import com.newhaven.hearthfolk.shop.VillageShop;
import com.newhaven.hearthfolk.village.Village;
import com.newhaven.hearthfolk.village.VillageRegistry;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;

/**
 * §5.1.4 Butcher acceptance gate: role install, the sell-raw → stores →
 * dishes-in-offers chain, buy volume stopping at the treasury cap, the hearth
 * beat converting for real, and the environment-contract degradations (empty
 * stores, no meeting point). Deterministic — villagers are spawned with no
 * free will and the theater is ticked directly, no pathfinding timing (§9.2).
 *
 * <p>Farmer's Delight is not on the GameTest classpath, so dish offers are
 * asserted at the registry-free {@link OfferSpec} layer (what the shop screen
 * is built from); vanilla raw items assert on real {@link MerchantOffer}s.
 */
@GameTestHolder(HearthfolkMod.MOD_ID)
public class ButcherGameTests {

    private static final String DISH_STEW = "farmersdelight:fish_stew";

    private static Villager butcher(GameTestHelper helper, int x, int y, int z) {
        Villager villager = helper.spawnWithNoFreeWill(EntityType.VILLAGER, new BlockPos(x, y, z));
        villager.setVillagerData(villager.getVillagerData().setProfession(VillagerProfession.BUTCHER));
        return villager;
    }

    private static Villager fisher(GameTestHelper helper, int x, int y, int z) {
        Villager villager = helper.spawnWithNoFreeWill(EntityType.VILLAGER, new BlockPos(x, y, z));
        villager.setVillagerData(villager.getVillagerData().setProfession(VillagerProfession.FISHERMAN));
        return villager;
    }

    /**
     * {@link LocateFishingSpot} scans the whole village leash (radius 48), which
     * reaches into neighbouring GameTest arenas — a Fisher test's dock or the
     * retarget test's pool bleeds in and makes "no spot" unprovable. The market
     * tests own their precondition (same pattern as the Herbalist's
     * {@code clearFloraInLeash}): sweep the leash and drain any water, so no spot
     * qualifies until the test itself places one.
     */
    private static void clearFishingSpotsInLeash(ServerLevel level, Village village) {
        BlockPos center = village.center();
        int r = village.radius();
        int minY = Math.max(level.getMinBuildHeight(), center.getY() - 16);
        int maxY = Math.min(level.getMaxBuildHeight() - 1, center.getY() + 8);
        BlockPos.MutableBlockPos mutable = new BlockPos.MutableBlockPos();
        for (int x = center.getX() - r; x <= center.getX() + r; x++) {
            for (int z = center.getZ() - r; z <= center.getZ() + r; z++) {
                for (int y = minY; y <= maxY; y++) {
                    mutable.set(x, y, z);
                    if (level.getFluidState(mutable).is(net.minecraft.tags.FluidTags.WATER)) {
                        level.setBlockAndUpdate(mutable.immutable(), Blocks.AIR.defaultBlockState());
                    }
                }
            }
        }
    }

    /** Place a smoker and claim it as the butcher's job site (POI untouched, §5.1). */
    private static BlockPos claimSmoker(GameTestHelper helper, Villager butcher, int x, int y, int z) {
        helper.setBlock(new BlockPos(x, y, z), Blocks.SMOKER);
        BlockPos abs = helper.absolutePos(new BlockPos(x, y, z));
        butcher.getBrain().setMemory(MemoryModuleType.JOB_SITE,
                GlobalPos.of(helper.getLevel().dimension(), abs));
        return abs;
    }

    @GameTest(template = "arena")
    public void butcherRoleInstallsOnJoin(GameTestHelper helper) {
        VillageRegistry.get(helper.getLevel()).reset();
        ServerLevel level = helper.getLevel();

        Villager b = butcher(helper, 4, 1, 4);
        RoleInstaller.install(level, b);

        var state = b.getData(HearthfolkAttachments.ROLE_STATE);
        helper.assertTrue(state.isInstalled(RoleInstaller.BUTCHER, RoleInstaller.BUTCHER_VERSION),
                "butcher role flag/version not set");
        helper.assertTrue(VillageRegistry.get(level)
                        .findContaining(b.blockPosition()).isPresent(),
                "no village registered around the installed butcher");
        helper.succeed();
    }

    /**
     * The data-driven cutover (ruling 2026-07-10 §3.2), Butcher edition: the
     * loader counted {@code butcher.json} on datapack reload, so the served
     * tables carry that file's six dishes and twelve raw buys — no compiled
     * table left. Full row-by-row parity against the deleted
     * {@code ButcherStock}/{@code ButcherBuy} constants is the
     * {@code ButcherStockParityTest} JUnit gate; this proves the same file
     * arrives through the real reload path.
     */
    @GameTest(template = "arena")
    public void butcherTablesLoadFromDataFile(GameTestHelper helper) {
        StockTable sells = StockTables.sells(RoleInstaller.BUTCHER.getPath());
        StockTable buys = StockTables.buys(RoleInstaller.BUTCHER.getPath());
        helper.assertValueEqual(sells.entries().size(), 11,
                "butcher.json sells did not load through the datapack reload");
        helper.assertValueEqual(buys.entries().size(), 24,
                "butcher.json buys did not load through the datapack reload");
        helper.assertTrue(sells.entryFor(DISH_STEW).isPresent(),
                "loaded sell table is missing the headline stew");
        helper.assertTrue(buys.entryFor("minecraft:cod").isPresent(),
                "loaded buy table is missing the vanilla cod staple");
        helper.succeed();
    }

    /**
     * The acceptance chain (§5.1.4): player sells raw fish through a real buy
     * offer → raw lands in stores → a hearth day converts it → dishes appear
     * in the rebuilt offers — and the conversion conserved items exactly.
     */
    @GameTest(template = "arena")
    public void sellRawToDishesInOffersEndToEnd(GameTestHelper helper) {
        VillageRegistry.get(helper.getLevel()).reset();
        ServerLevel level = helper.getLevel();
        Villager b = butcher(helper, 3, 1, 3);
        RoleInstaller.install(level, b);
        Village village = VillageRegistry.get(level)
                .findContaining(b.blockPosition()).orElseThrow();

        // 1. The headline faucet is open: a cod buy offer built from treasury.
        VillageShop.refreshOffers(level, b);
        MerchantOffer codBuy = null;
        for (MerchantOffer o : b.getOffers()) {
            if (o.getResult().is(Items.EMERALD) && o.getCostA().is(Items.COD)) {
                codBuy = o;
                break;
            }
        }
        helper.assertTrue(codBuy != null, "no cod buy offer from the treasury budget");

        // 2. Complete it through the real trade path — cod enters the stores.
        int sold = codBuy.getCostA().getCount();
        b.setTradingPlayer(helper.makeMockPlayer(GameType.SURVIVAL));
        b.notifyTrade(codBuy);
        b.setTradingPlayer(null);
        helper.assertValueEqual(village.stores().count("minecraft:cod"), sold,
                "sold cod did not land in stores");

        // 3. One hearth day converts it — conserving items exactly.
        int totalBefore = village.stores().total();
        int cooked = ButcherWork.resolveAsleepDays(village, Season.SPRING, 1, 1);
        helper.assertTrue(cooked > 0, "hearth day cooked nothing from real raw input");
        helper.assertValueEqual(village.stores().total(), totalBefore,
                "conversion changed the stores total (items not conserved)");
        helper.assertValueEqual(village.stores().count("minecraft:cod"), sold - cooked,
                "raw cod not consumed by the conversion");
        helper.assertValueEqual(village.economy().foodStock(), village.stores().total(),
                "ledger aggregate drifted from the per-item stores");

        // 4. Dishes are in the rebuilt offers (OfferSpec layer — FD is not on
        // the test classpath, so the registry-backed MerchantOffer is skipped).
        List<OfferSpec> specs = VillageShop.refreshOffers(level, b);
        boolean dishOffered = specs.stream()
                .anyMatch(s -> !s.buy() && StockTables.sells(RoleInstaller.BUTCHER.getPath())
                        .entryFor(s.itemId()).isPresent());
        helper.assertTrue(dishOffered, "no dish sell offer after the hearth day");
        helper.succeed();
    }

    /** §3.5/§5.1.4: the sum every buy offer can pay out never exceeds the day's budget. */
    @GameTest(template = "arena")
    public void buyVolumeStopsExactlyAtTheTreasuryCap(GameTestHelper helper) {
        VillageRegistry.get(helper.getLevel()).reset();
        ServerLevel level = helper.getLevel();
        Villager b = butcher(helper, 3, 1, 3);
        RoleInstaller.install(level, b);
        Village village = VillageRegistry.get(level)
                .findContaining(b.blockPosition()).orElseThrow();

        int budget = village.buyBudgetToday(com.newhaven.hearthfolk.economy.LedgerConfig.DEFAULT);
        helper.assertTrue(budget > 0, "seed treasury gave no buy budget");

        List<OfferSpec> specs = VillageShop.refreshOffers(level, b);
        int maxPayout = 0;
        for (OfferSpec spec : specs) {
            if (spec.buy()) {
                helper.assertTrue(StockTables.buys(RoleInstaller.BUTCHER.getPath())
                                .entryFor(spec.itemId()).isPresent(),
                        "buy offer for an item not on the butcher buy list: " + spec.itemId());
                maxPayout += spec.emeraldCost() * spec.uses();
            }
        }
        helper.assertTrue(maxPayout > 0, "no buy offers built from a positive budget");
        helper.assertTrue(maxPayout <= budget,
                "buy offers can pay out " + maxPayout + " > budget " + budget);
        helper.succeed();
    }

    /** The hearth beat converts at the claimed smoker with honest held items. */
    @GameTest(template = "arena")
    public void hearthBeatInstallsAndRuns(GameTestHelper helper) {
        VillageRegistry.get(helper.getLevel()).reset();
        ServerLevel level = helper.getLevel();
        Villager b = butcher(helper, 4, 1, 4);
        RoleInstaller.install(level, b);
        Village village = VillageRegistry.get(level)
                .findContaining(b.blockPosition()).orElseThrow();
        claimSmoker(helper, b, 4, 1, 5);
        village.depositToStores("minecraft:cod", 5);

        ButcherTheater theater = new ButcherTheater();
        theater.rollDay(0);
        boolean converted = false;
        for (int i = 0; i < 50 && !converted; i++) {
            converted = theater.tickHearth(level, b, village, Season.SPRING, 10);
        }
        helper.assertTrue(converted, "hearth loop never fired a conversion");
        helper.assertValueEqual(theater.cookedToday(), 1, "cook counter did not track");
        helper.assertTrue(theater.lastDish().isPresent(), "no last-dish recorded");
        helper.assertValueEqual(village.stores().count("minecraft:cod"), 4,
                "raw cod not consumed at the hearth");
        helper.assertValueEqual(village.stores().total(), 5,
                "hearth conversion changed the stores total");
        helper.assertTrue(!b.getItemBySlot(EquipmentSlot.MAINHAND).isEmpty(),
                "hearth beat left the hand empty (held-item honesty)");
        theater.release(b);
        helper.assertTrue(b.getItemBySlot(EquipmentSlot.MAINHAND).isEmpty(),
                "release did not restore the empty hand");
        helper.succeed();
    }

    /** §3.3 degradation: empty stores skip the swings and cook nothing — no error. */
    @GameTest(template = "arena")
    public void emptyStoresSkipHearthSwingsCleanly(GameTestHelper helper) {
        VillageRegistry.get(helper.getLevel()).reset();
        ServerLevel level = helper.getLevel();
        Villager b = butcher(helper, 4, 1, 4);
        RoleInstaller.install(level, b);
        Village village = VillageRegistry.get(level)
                .findContaining(b.blockPosition()).orElseThrow();
        claimSmoker(helper, b, 4, 1, 5);

        ButcherTheater theater = new ButcherTheater();
        theater.rollDay(0);
        for (int i = 0; i < 30; i++) {
            helper.assertTrue(!theater.tickHearth(level, b, village, Season.SPRING, 10),
                    "empty stores still fired a conversion");
        }
        helper.assertValueEqual(theater.cookedToday(), 0, "cooked from nothing");
        helper.assertValueEqual(village.stores().total(), 0, "stores changed from nothing");
        helper.assertTrue(b.getItemBySlot(EquipmentSlot.MAINHAND).isEmpty(),
                "empty larder still dressed the hand");
        helper.succeed();
    }

    /** §3.3 degradation: no meeting point → the display stands beside his own smoker. */
    @GameTest(template = "arena")
    public void mealDisplayFallsBackBesideTheSmokerWithoutAMeetingPoint(GameTestHelper helper) {
        VillageRegistry.get(helper.getLevel()).reset();
        ServerLevel level = helper.getLevel();
        Villager b = butcher(helper, 4, 1, 4);
        RoleInstaller.install(level, b);
        Village village = VillageRegistry.get(level)
                .findContaining(b.blockPosition()).orElseThrow();
        BlockPos smoker = claimSmoker(helper, b, 4, 1, 5);
        village.depositToStores(DISH_STEW, 2);

        ButcherTheater theater = new ButcherTheater();
        theater.rollDay(0);
        helper.assertTrue(theater.hasDishToDisplay(village), "stored dish not displayable");
        theater.tickDisplay(level, b, village, 10);
        helper.assertTrue(smoker.equals(theater.displayTargetForTest()),
                "display did not fall back to the smoker without a meeting point");
        helper.assertTrue(!theater.displayDone(), "fallback display skipped instead of running");

        // And with neither meeting point nor job site: skip cleanly, no error.
        Villager stray = butcher(helper, 6, 1, 4);
        RoleInstaller.install(level, stray);
        ButcherTheater strayTheater = new ButcherTheater();
        strayTheater.rollDay(0);
        strayTheater.tickDisplay(level, stray, village, 10);
        helper.assertTrue(strayTheater.displayDone(),
                "display without any target did not skip cleanly");
        helper.succeed();
    }

    /**
     * MarketWalk retarget (NEEDS-CAPTAIN 2026-07-09 item 5): with a Fisher and a
     * real fishing spot in the village, the dawn walk targets the spot the Fisher
     * works — not the Fisher entity — so the Butcher visits the dock, not the man.
     */
    @GameTest(template = "arena")
    public void marketWalkTargetsTheFishingSpotNotTheFisher(GameTestHelper helper) {
        VillageRegistry.get(helper.getLevel()).reset();
        ServerLevel level = helper.getLevel();
        Villager b = butcher(helper, 4, 1, 4);
        RoleInstaller.install(level, b);
        Village village = VillageRegistry.get(level)
                .findContaining(b.blockPosition()).orElseThrow();
        Villager f = fisher(helper, 6, 1, 3);
        RoleInstaller.install(level, f);
        clearFishingSpotsInLeash(level, village); // own the precondition (cross-arena bleed)

        // A 2-deep pool with a plank dock adjacent (the qualifying FISHING_SPOT).
        helper.setBlock(new BlockPos(5, 2, 5), Blocks.WATER);
        helper.setBlock(new BlockPos(5, 1, 5), Blocks.WATER);
        helper.setBlock(new BlockPos(5, 2, 4), Blocks.OAK_PLANKS);
        FishingSpot spot = LocateFishingSpot.find(level, village).orElseThrow();

        ButcherTheater theater = new ButcherTheater();
        theater.rollDay(0);
        helper.assertTrue(theater.hasMarketTarget(level, village, b),
                "no market target with a Fisher present");
        helper.assertTrue(spot.stand().equals(theater.marketTargetForTest()),
                "market walk did not retarget to the located fishing spot");
        helper.assertTrue(!f.blockPosition().equals(theater.marketTargetForTest()),
                "market walk still targeted the Fisher entity instead of the spot");
        helper.succeed();
    }

    /**
     * Environment-contract fallback: a Fisher but no qualifying water/spot → the
     * dawn walk falls back to the Fisher himself, exactly as before the retarget.
     */
    @GameTest(template = "arena")
    public void marketWalkFallsBackToTheFisherWithoutASpot(GameTestHelper helper) {
        VillageRegistry.get(helper.getLevel()).reset();
        ServerLevel level = helper.getLevel();
        Villager b = butcher(helper, 4, 1, 4);
        RoleInstaller.install(level, b);
        Village village = VillageRegistry.get(level)
                .findContaining(b.blockPosition()).orElseThrow();
        Villager f = fisher(helper, 6, 1, 3);
        RoleInstaller.install(level, f);
        clearFishingSpotsInLeash(level, village); // own the precondition (cross-arena bleed)

        helper.assertTrue(LocateFishingSpot.find(level, village).isEmpty(),
                "test precondition: the dry village must have no fishing spot");

        ButcherTheater theater = new ButcherTheater();
        theater.rollDay(0);
        helper.assertTrue(theater.hasMarketTarget(level, village, b),
                "no market target with a Fisher present");
        helper.assertTrue(f.blockPosition().equals(theater.marketTargetForTest()),
                "no spot did not fall back to the Fisher entity");
        helper.succeed();
    }
}
