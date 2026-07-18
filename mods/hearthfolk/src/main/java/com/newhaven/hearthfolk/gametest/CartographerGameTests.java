package com.newhaven.hearthfolk.gametest;

import com.newhaven.hearthfolk.HearthfolkAttachments;
import com.newhaven.hearthfolk.HearthfolkMod;
import com.newhaven.hearthfolk.economy.LedgerConfig;
import com.newhaven.hearthfolk.economy.VillageEconomy;
import com.newhaven.hearthfolk.role.RoleInstaller;
import com.newhaven.hearthfolk.role.cartographer.ChartLocateCache;
import com.newhaven.hearthfolk.role.cartographer.ChartTarget;
import com.newhaven.hearthfolk.role.cartographer.DistanceTier;
import com.newhaven.hearthfolk.role.cartographer.SeaChartOffers;
import com.newhaven.hearthfolk.role.cartographer.SurveyIdle;
import com.newhaven.hearthfolk.village.Village;
import com.newhaven.hearthfolk.village.VillageRegistry;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.item.component.MapDecorations;
import net.minecraft.world.level.saveddata.maps.MapDecorationTypes;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.neoforged.neoforge.gametest.GameTestHolder;

/**
 * §5.5 Cartographer acceptance gate: the cartographer profession installs the
 * role, a chart offer decorates a real player-usable map to a located structure,
 * the per-village cache bounds repeat locates (the §5.5.2 watch item), a
 * missing/malformed structure set degrades to an omitted offer (environment
 * contract — never an error), and the SurveyIdle predicate chain resolves
 * waterside → job-site perch → clean skip. Deterministic — the world-scan step
 * is injected, so no real worldgen locate runs in the arena (§9.2).
 */
@GameTestHolder(HearthfolkMod.MOD_ID)
public class CartographerGameTests {

    private static Villager cartographer(GameTestHelper helper, int x, int y, int z) {
        Villager villager = helper.spawnWithNoFreeWill(EntityType.VILLAGER, new BlockPos(x, y, z));
        villager.setVillagerData(villager.getVillagerData()
                .setProfession(VillagerProfession.CARTOGRAPHER));
        return villager;
    }

    private static ChartTarget target(int order, String tag) {
        return new ChartTarget(order, tag, 8, DistanceTier.NEAR,
                DistanceTier.NEAR.defaultSearchChunks(), true,
                "minecraft:target_point", "item.hearthfolk.sea_chart.shipwreck");
    }

    /** §5.5: the vanilla cartographer profession carries the Hearthfolk role. */
    @GameTest(template = "arena")
    public void cartographerInstallsTheRole(GameTestHelper helper) {
        VillageRegistry.get(helper.getLevel()).reset();
        ServerLevel level = helper.getLevel();
        Villager c = cartographer(helper, 3, 1, 3);
        RoleInstaller.install(level, c);
        helper.assertTrue(c.getData(HearthfolkAttachments.ROLE_STATE)
                        .isInstalled(RoleInstaller.CARTOGRAPHER, RoleInstaller.CARTOGRAPHER_VERSION),
                "cartographer profession did not install the Cartographer role");
        helper.assertTrue(VillageRegistry.get(level).count() > 0,
                "no village registered around the installed cartographer");
        helper.succeed();
    }

    /**
     * A located structure becomes a real sell offer: a filled, target-decorated,
     * named map priced in emeralds — the vanilla exploration-map chain end to end
     * against a synthetic structure position.
     */
    @GameTest(template = "arena")
    public void chartOfferDecoratesMapToLocatedStructure(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos origin = helper.absolutePos(new BlockPos(4, 1, 4));
        BlockPos structure = origin.offset(96, 0, 96);

        List<MerchantOffer> offers = SeaChartOffers.build(level, origin, UUID.randomUUID(),
                List.of(target(0, "hearthfolk:chart_shipwrecks")),
                new ChartLocateCache<>(), (tag, from, chunks, skip) -> Optional.of(structure));

        helper.assertValueEqual(offers.size(), 1, "one resolvable target must build one offer");
        MerchantOffer offer = offers.get(0);
        helper.assertTrue(offer.getCostA().is(Items.EMERALD), "charts are sold for emeralds (Law 5)");
        helper.assertValueEqual(offer.getCostA().getCount(), 8, "chart price from the target row");

        ItemStack map = offer.getResult();
        helper.assertTrue(map.is(Items.FILLED_MAP), "the chart must be a real filled map");
        helper.assertTrue(map.has(DataComponents.ITEM_NAME), "the chart must carry its target name");
        MapItemSavedData data = MapItem.getSavedData(map, level);
        helper.assertTrue(data != null, "the chart carries no map data");
        // The target marker rides the stack's map_decorations component (how
        // vanilla explorer maps carry it until the map is first held).
        MapDecorations decorations = map.get(DataComponents.MAP_DECORATIONS);
        helper.assertTrue(decorations != null && !decorations.decorations().isEmpty(),
                "no target decoration stamped on the chart");
        MapDecorations.Entry marker = decorations.decorations().values().iterator().next();
        helper.assertTrue(marker.type().equals(MapDecorationTypes.TARGET_POINT),
                "the decoration must use the target row's icon");
        helper.assertValueEqual(BlockPos.containing(marker.x(), 0, marker.z()),
                new BlockPos(structure.getX(), 0, structure.getZ()),
                "the decoration must sit on the located structure");
        helper.succeed();
    }

    /**
     * The §5.5.2 watch item: however many times the trade screen rebuilds, the
     * world scan — and the map render behind it — runs at most once per village
     * per target. Found and not-found results are both memoized (the repeat
     * offers all sell copies of the one cached map, same map id), and a second
     * village scans independently.
     */
    @GameTest(template = "arena")
    public void cacheBoundsRepeatLocates(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos origin = helper.absolutePos(new BlockPos(4, 1, 4));
        UUID village = UUID.randomUUID();
        List<ChartTarget> targets = List.of(
                target(0, "hearthfolk:chart_shipwrecks"),
                target(1, "hearthfolk:chart_monuments"));

        ChartLocateCache<SeaChartOffers.CacheKey, ItemStack> cache = new ChartLocateCache<>();
        SeaChartOffers.Locator locator = (tag, from, chunks, skip) ->
                tag.location().getPath().contains("shipwrecks")
                        ? Optional.of(origin.offset(64, 0, 0))
                        : Optional.empty(); // monument out of range — the miss memoizes too

        MapId firstMapId = null;
        for (int interact = 0; interact < 3; interact++) {
            List<MerchantOffer> offers =
                    SeaChartOffers.build(level, origin, village, targets, cache, locator);
            helper.assertValueEqual(offers.size(), 1, "only the resolvable target offers a chart");
            MapId mapId = offers.get(0).getResult().get(DataComponents.MAP_ID);
            if (firstMapId == null) {
                firstMapId = mapId;
            }
            helper.assertValueEqual(mapId, firstMapId,
                    "repeat interacts must resell the one cached map, not mint new map ids");
        }
        helper.assertValueEqual(cache.locateCount(), targets.size(),
                "repeat interacts must not re-run the world scan");

        SeaChartOffers.build(level, origin, UUID.randomUUID(), targets, cache, locator);
        helper.assertValueEqual(cache.locateCount(), targets.size() * 2,
                "a second village locates independently, once per target");
        helper.succeed();
    }

    /**
     * Environment contract (behaviors §1b): a structure set the world can't
     * resolve — nothing in range, or a malformed tag id — omits the offer
     * cleanly. No error, no broken trade, and the malformed row never even
     * reaches the world scan.
     */
    @GameTest(template = "arena")
    public void missingStructureSetOmitsOfferCleanly(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos origin = helper.absolutePos(new BlockPos(4, 1, 4));
        ChartLocateCache<SeaChartOffers.CacheKey, ItemStack> cache = new ChartLocateCache<>();

        List<MerchantOffer> offers = SeaChartOffers.build(level, origin, UUID.randomUUID(),
                List.of(target(0, "hearthfolk:chart_nowhere"), target(1, "not a valid tag id!")),
                cache, (tag, from, chunks, skip) -> Optional.empty());

        helper.assertValueEqual(offers.size(), 0, "unresolvable targets must omit, not error");
        helper.assertValueEqual(cache.locateCount(), 1,
                "the malformed tag row must be dropped before the world scan");
        helper.succeed();
    }

    /**
     * §5.5.2 pre-warm: each call warms exactly one uncached target (the driver's
     * per-sample amortization of the cold build), returns false once everything
     * is memoized, and leaves nothing for the interact-time build to locate.
     */
    @GameTest(template = "arena")
    public void prewarmAmortizesOneTargetPerCall(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos origin = helper.absolutePos(new BlockPos(4, 1, 4));
        UUID village = UUID.randomUUID();
        List<ChartTarget> targets = List.of(
                target(0, "hearthfolk:chart_shipwrecks"),
                target(1, "hearthfolk:chart_monuments"));
        ChartLocateCache<SeaChartOffers.CacheKey, ItemStack> cache = new ChartLocateCache<>();
        SeaChartOffers.Locator locator = (tag, from, chunks, skip) -> Optional.of(origin.offset(64, 0, 0));

        helper.assertTrue(SeaChartOffers.prewarmOne(level, origin, village, targets, cache, locator),
                "first pre-warm call must warm a target");
        helper.assertValueEqual(cache.locateCount(), 1, "pre-warm runs exactly one locate per call");
        helper.assertTrue(SeaChartOffers.prewarmOne(level, origin, village, targets, cache, locator),
                "second pre-warm call must warm the remaining target");
        helper.assertTrue(!SeaChartOffers.prewarmOne(level, origin, village, targets, cache, locator),
                "a fully warmed village must report nothing left to warm");
        helper.assertValueEqual(cache.locateCount(), 2, "no locate may run once everything is cached");

        List<MerchantOffer> offers = SeaChartOffers.build(level, origin, village, targets, cache, locator);
        helper.assertValueEqual(offers.size(), 2, "the warmed cache must serve every offer");
        helper.assertValueEqual(cache.locateCount(), 2, "interact after pre-warm must locate nothing");
        helper.succeed();
    }

    /** SurveyIdle (a): a standable block beside water is the survey spot. */
    @GameTest(template = "arena")
    public void surveySpotPrefersWaterside(GameTestHelper helper) {
        VillageRegistry.get(helper.getLevel()).reset();
        ServerLevel level = helper.getLevel();
        Villager c = cartographer(helper, 5, 1, 3);
        RoleInstaller.install(level, c);
        Village village = VillageRegistry.get(level)
                .findContaining(c.blockPosition()).orElseThrow();

        helper.setBlock(new BlockPos(5, 1, 5), Blocks.WATER);
        helper.setBlock(new BlockPos(5, 1, 4), Blocks.DIRT);

        Optional<BlockPos> spot = SurveyIdle.findStandingSpot(level, village, c);
        helper.assertTrue(spot.isPresent(), "a standable block beside water must yield a spot");
        helper.assertValueEqual(spot.get(), helper.absolutePos(new BlockPos(5, 1, 4)),
                "the waterside block must win the predicate chain");
        helper.succeed();
    }

    /** SurveyIdle (b): no water in the leash → the claimed job-site block is the perch. */
    @GameTest(template = "arena")
    public void surveySpotFallsBackToJobSitePerch(GameTestHelper helper) {
        VillageRegistry.get(helper.getLevel()).reset();
        ServerLevel level = helper.getLevel();
        Villager c = cartographer(helper, 3, 1, 3);
        RoleInstaller.install(level, c);
        // Small direct village for the same cross-arena-bleed reason as the
        // skip test: (b) only wins when the whole leash is genuinely dry.
        Village village = new Village(UUID.randomUUID(), c.blockPosition(), 3,
                VillageEconomy.seed(LedgerConfig.DEFAULT, 0));

        helper.setBlock(new BlockPos(3, 1, 4), Blocks.CARTOGRAPHY_TABLE.defaultBlockState());
        BlockPos table = helper.absolutePos(new BlockPos(3, 1, 4));
        c.getBrain().setMemory(MemoryModuleType.JOB_SITE, GlobalPos.of(level.dimension(), table));

        Optional<BlockPos> spot = SurveyIdle.findStandingSpot(level, village, c);
        helper.assertTrue(spot.isPresent(), "a claimed job site must serve as the fallback perch");
        helper.assertValueEqual(spot.get(), table, "the perch must be the claimed job-site block");
        helper.succeed();
    }

    /**
     * SurveyIdle (c): no water and no claimed job site → clean skip, and the
     * beat's hand discipline holds — tick equips the map at the spot, release
     * always clears it (never an orphaned held item).
     */
    @GameTest(template = "arena")
    public void surveySkipsCleanlyAndNeverOrphansTheMap(GameTestHelper helper) {
        VillageRegistry.get(helper.getLevel()).reset();
        ServerLevel level = helper.getLevel();
        Villager c = cartographer(helper, 4, 1, 4);
        RoleInstaller.install(level, c);
        // A small direct village keeps the waterside scan inside this arena —
        // the registry default radius reaches neighbouring arenas' water (the
        // documented cross-arena bleed) and would flake this dry-village case.
        Village village = new Village(UUID.randomUUID(), c.blockPosition(), 3,
                VillageEconomy.seed(LedgerConfig.DEFAULT, 0));

        helper.assertTrue(SurveyIdle.findStandingSpot(level, village, c).isEmpty(),
                "no water and no job site must skip the band, not invent a spot");

        // The beat itself: ticking at a stand equips the map; release clears it.
        SurveyIdle.tick(c, c.blockPosition().below());
        helper.assertTrue(c.getItemBySlot(EquipmentSlot.MAINHAND).is(Items.MAP),
                "surveying cartographer must hold a map");
        SurveyIdle.release(c);
        helper.assertTrue(c.getItemBySlot(EquipmentSlot.MAINHAND).isEmpty(),
                "released cartographer kept the survey map in hand");
        helper.succeed();
    }
}
