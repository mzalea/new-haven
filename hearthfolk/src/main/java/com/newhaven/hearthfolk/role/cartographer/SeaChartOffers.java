package com.newhaven.hearthfolk.role.cartographer;

import com.newhaven.hearthfolk.village.Village;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.saveddata.maps.MapDecorationType;
import net.minecraft.world.level.saveddata.maps.MapDecorationTypes;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

/**
 * Builds the Cartographer's sea-chart sell offers at interact time (spec §5.5,
 * behaviors §3.8) with the vanilla exploration-map machinery — the same
 * {@code findNearestMapStructure} → {@link MapItem#create} → target-decoration
 * chain vanilla's own explorer-map trade uses, so the result is a real,
 * player-usable map with no custom rendering (rulings §3: first-class, no hacks).
 *
 * <p>The {@code /locate} scan is the lane's watch item (§5.5.2): it can stall the
 * server tick against the pack's widened structure spacing, so it runs through a
 * per-village {@link ChartLocateCache} — a structure is located at most once per
 * village per target, and a "nothing in range" result is cached as an omitted
 * offer rather than re-scanned every interact. A chart the village can't find is
 * cleanly dropped — never a hang, never a broken offer.
 *
 * <p>The cache memoizes the <em>built chart stack</em>, not just the position:
 * {@link MapItem#renderBiomePreviewMap} costs ~150 ms per chart on the server
 * thread (measured on :25900) and {@link MapItem#create} mints a new map id into
 * world storage — both must run once per village per target, not per interact.
 * Each rebuilt offer sells a copy of the one cached map.
 *
 * <p>The world locate is injected as a {@link Locator} so the decoration and
 * caching logic GameTests against a synthetic structure position without needing
 * real worldgen in the test arena.
 */
public final class SeaChartOffers {

    /** Map scale byte — 1:4 like vanilla explorer maps (covers a wide search). */
    private static final byte MAP_SCALE = 2;
    /** Charts restock a small run per interact rebuild; a service, not bulk stock. */
    private static final int CHART_USES = 4;
    private static final int VILLAGER_XP = 5;

    /** Session-lived cache shared by the interact hook; keyed by village + tag. */
    private static final ChartLocateCache<CacheKey, ItemStack> SESSION_CACHE = new ChartLocateCache<>();

    private SeaChartOffers() {}

    /** Cache key: one located structure per village per chart target. */
    public record CacheKey(UUID villageId, String structureTag) {}

    /** The world-scan step, injectable so tests skip real worldgen. */
    @FunctionalInterface
    public interface Locator {
        Optional<BlockPos> locate(TagKey<Structure> tag, BlockPos origin, int searchChunks, boolean skipKnown);
    }

    /**
     * The interact-time entry point used by {@code VillageShop}: build every
     * resolvable chart offer for this cartographer, locating through the shared
     * session cache and the real world scan.
     */
    public static List<MerchantOffer> build(ServerLevel level, Villager villager, Village village) {
        return build(level, villager.blockPosition(), village.id(), ChartTargets.all(),
                SESSION_CACHE, worldLocator(level));
    }

    /**
     * Pure-of-worldgen core: for each target, resolve its structure tag, locate
     * and render the chart (cached together — one locate, one map, per village
     * per target), and sell a copy of the cached map. Targets whose tag is
     * malformed or resolves to no in-range structure are omitted, never errored.
     */
    public static List<MerchantOffer> build(ServerLevel level, BlockPos origin, UUID villageId,
                                            List<ChartTarget> targets,
                                            ChartLocateCache<CacheKey, ItemStack> cache, Locator locator) {
        List<MerchantOffer> offers = new ArrayList<>();
        for (ChartTarget target : targets) {
            ResourceLocation tagId = ResourceLocation.tryParse(target.structureTag());
            if (tagId == null) {
                continue; // malformed tag id — omit cleanly (codec already logged shape)
            }
            TagKey<Structure> tag = TagKey.create(Registries.STRUCTURE, tagId);
            Optional<ItemStack> chart = cache.getOrLocate(
                    new CacheKey(villageId, target.structureTag()),
                    () -> locator.locate(tag, origin, target.searchChunks(), target.skipKnown())
                            .map(pos -> buildChartStack(level, pos, target)));
            chart.ifPresent(map -> offers.add(new MerchantOffer(
                    new ItemCost(Items.EMERALD, target.emeraldCost()),
                    map.copy(), CHART_USES, VILLAGER_XP, 0.0f)));
        }
        return offers;
    }

    /**
     * The vanilla exploration-map build: a filled map centered on {@code pos},
     * biome-preview rendered, target-decorated with the row's icon, and named.
     * Static and world-only (no offer plumbing) so a GameTest can assert the map
     * itself against a synthetic structure position.
     */
    public static ItemStack buildChartStack(ServerLevel level, BlockPos pos, ChartTarget target) {
        ItemStack map = MapItem.create(level, pos.getX(), pos.getZ(), MAP_SCALE, true, true);
        MapItem.renderBiomePreviewMap(level, map);
        MapItemSavedData.addTargetDecoration(map, pos, "+", decorationFor(target.decoration()));
        map.set(DataComponents.ITEM_NAME, Component.translatable(target.nameKey()));
        return map;
    }

    /** Resolve a decoration id, falling back to a plain target point if unknown. */
    private static Holder<MapDecorationType> decorationFor(String decorationId) {
        ResourceLocation id = ResourceLocation.tryParse(decorationId);
        if (id != null) {
            Optional<Holder.Reference<MapDecorationType>> found =
                    BuiltInRegistries.MAP_DECORATION_TYPE.getHolder(id);
            if (found.isPresent()) {
                return found.get();
            }
        }
        return MapDecorationTypes.TARGET_POINT;
    }

    /**
     * Pre-warm at most one uncached target for this village. The cold build costs
     * ~1 s on the server thread (3 locates + 3 renders, measured on :25900) —
     * a visible freeze if paid at trade-screen open. {@link CartographerDriver}
     * calls this once per sample while a player is in wake radius, so the cost
     * amortizes into per-target hitches during approach and the first interact
     * finds a hot cache. Returns true if a locate actually ran.
     */
    public static boolean prewarmOne(ServerLevel level, BlockPos origin, UUID villageId) {
        return prewarmOne(level, origin, villageId, ChartTargets.all(), SESSION_CACHE, worldLocator(level));
    }

    /** Injectable core of {@link #prewarmOne(ServerLevel, BlockPos, UUID)}. */
    public static boolean prewarmOne(ServerLevel level, BlockPos origin, UUID villageId,
                                     List<ChartTarget> targets,
                                     ChartLocateCache<CacheKey, ItemStack> cache, Locator locator) {
        for (ChartTarget target : targets) {
            CacheKey key = new CacheKey(villageId, target.structureTag());
            if (cache.isCached(key)) {
                continue;
            }
            ResourceLocation tagId = ResourceLocation.tryParse(target.structureTag());
            if (tagId == null) {
                continue; // malformed rows never cache; build() skips them the same way
            }
            TagKey<Structure> tag = TagKey.create(Registries.STRUCTURE, tagId);
            cache.getOrLocate(key,
                    () -> locator.locate(tag, origin, target.searchChunks(), target.skipKnown())
                            .map(pos -> buildChartStack(level, pos, target)));
            return true;
        }
        return false;
    }

    /** The production locator: a real {@code findNearestMapStructure} scan. */
    private static Locator worldLocator(ServerLevel level) {
        return (tag, origin, chunks, skip) ->
                Optional.ofNullable(level.findNearestMapStructure(tag, origin, chunks, skip));
    }

    /** Forget a village's cached locates (e.g. on unload). */
    public static void invalidateVillage(UUID villageId) {
        for (ChartTarget target : ChartTargets.all()) {
            SESSION_CACHE.invalidate(new CacheKey(villageId, target.structureTag()));
        }
    }
}
