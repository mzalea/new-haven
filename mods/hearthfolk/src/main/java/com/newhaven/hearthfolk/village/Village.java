package com.newhaven.hearthfolk.village;

import com.newhaven.hearthfolk.economy.EnvironmentSurvey;
import com.newhaven.hearthfolk.economy.Ledger;
import com.newhaven.hearthfolk.economy.LedgerConfig;
import com.newhaven.hearthfolk.economy.Season;
import com.newhaven.hearthfolk.economy.VillageEconomy;
import com.newhaven.hearthfolk.resident.ResidentRoster;
import com.newhaven.hearthfolk.role.StockTable;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

/**
 * One village record (spec §3.1): a center, a radius, its conserved
 * {@link VillageEconomy}, and the per-item {@link VillageStores} the trading
 * screen sells from (§3.3). Mutable holder owned by {@link VillageRegistry};
 * the economy itself is swapped immutably so the ledger stays the single source
 * of truth (§3.5). Invariant: {@code stores().total() == economy().foodStock()}
 * — the per-item stores are the concrete reading of the ledger's aggregate.
 *
 * <p>Stand claims are carried but unused in v1 — they wake up with the Farmer's
 * Market branch (§6).
 */
public final class Village {

    private final UUID id;
    private BlockPos center;
    private int radius;
    private VillageEconomy economy;
    private final VillageStores stores = new VillageStores();
    private final Map<BlockPos, ShopClaim> claims = new HashMap<>();

    /**
     * The persistent cast (residents design §1): working-role villagers
     * enrolled at role install. Authoritative over the entities — the census
     * heals drift toward this roster every dawn.
     */
    private final ResidentRoster roster = new ResidentRoster();

    /** Ledger day of the last completed resident census (design §3). */
    private long lastCensusDay = Long.MIN_VALUE;

    /**
     * Emeralds already spent buying player crops on {@link #buyTrackingDay}
     * (§3.4 daily volume cap). Reset whenever the ledger day advances, so the
     * cap is per-day, not per-visit. Ephemeral relative to the conserved
     * economy but persisted so it survives a save mid-day.
     */
    private int buySpentToday;
    private long buyTrackingDay = Long.MIN_VALUE;

    /**
     * Cached environment survey (§3.5): refreshed on village wake and every
     * {@value #SURVEY_INTERVAL_DAYS} days. Null until the first scan runs.
     */
    @Nullable
    private EnvironmentSurvey cachedSurvey;
    private long lastSurveyDay = Long.MIN_VALUE;

    /** Days between scheduled re-surveys (weekly, spec §3.5). */
    public static final int SURVEY_INTERVAL_DAYS = 7;

    /**
     * True while the village is at theater fidelity (§3.6): a player is inside
     * the wake bubble and the deposit beat is banking real harvests, so day
     * rollovers must not add closed-form production on top. Deliberately not
     * persisted — after a restart the downtime is reconciled as a hibernation
     * gap, which is the honest reading (no theater ran while the server was
     * down).
     */
    private boolean awake;

    public Village(UUID id, BlockPos center, int radius, VillageEconomy economy) {
        this.id = id;
        this.center = center;
        this.radius = radius;
        this.economy = economy;
    }

    public UUID id() {
        return id;
    }

    public BlockPos center() {
        return center;
    }

    public int radius() {
        return radius;
    }

    public VillageEconomy economy() {
        return economy;
    }

    public VillageStores stores() {
        return stores;
    }

    public ResidentRoster roster() {
        return roster;
    }

    public long lastCensusDay() {
        return lastCensusDay;
    }

    public void setLastCensusDay(long day) {
        this.lastCensusDay = day;
    }

    public void setEconomy(VillageEconomy economy) {
        this.economy = economy;
    }

    /** True if a position is within this village's leash (horizontal distance). */
    public boolean contains(BlockPos pos) {
        int dx = pos.getX() - center.getX();
        int dz = pos.getZ() - center.getZ();
        return (long) dx * dx + (long) dz * dz <= (long) radius * radius;
    }

    // --- claims (parked for the Farmer's Market branch, §6) ----------------

    public ShopClaim registerClaim(BlockPos stand, UUID owner, net.minecraft.resources.ResourceLocation role) {
        ShopClaim claim = new ShopClaim(stand, owner, role);
        claims.put(stand.immutable(), claim);
        // A claimed stand outside the current leash widens it (clamped 32–96).
        if (!contains(stand)) {
            growToInclude(stand);
        }
        return claim;
    }

    public void releaseClaim(BlockPos stand) {
        claims.remove(stand);
    }

    @Nullable
    public ShopClaim claimAt(BlockPos stand) {
        return claims.get(stand);
    }

    public Optional<ShopClaim> claimOwnedBy(UUID owner) {
        return claims.values().stream().filter(c -> c.owner().equals(owner)).findFirst();
    }

    public int claimCount() {
        return claims.size();
    }

    void growToInclude(BlockPos stand) {
        int dx = stand.getX() - center.getX();
        int dz = stand.getZ() - center.getZ();
        int dist = (int) Math.ceil(Math.sqrt((double) dx * dx + (double) dz * dz));
        radius = Math.min(96, Math.max(radius, dist + 16));
    }

    // --- economy + stores --------------------------------------------------

    /**
     * Advance the ledger to {@code targetDay} in closed form (§3.6 wake
     * reconciliation), then settle the per-item stores to match. No-op if
     * already current or ahead.
     */
    public void reconcileTo(long targetDay, EnvironmentSurvey survey, Season season,
                            LedgerConfig config, StockTable table) {
        long behind = targetDay - economy.lastSimulatedDay();
        if (behind > 0) {
            economy = Ledger.resolveDays(economy, survey, season, config, (int) Math.min(behind, Integer.MAX_VALUE));
            settleStores(table);
        }
    }

    /**
     * Advance the ledger to {@code targetDay} at theater fidelity (§3.6): a
     * player has been watching, so production was banked live by the deposit
     * beat ({@link #depositToStores}) and each rolled day settles only the
     * trickle, consumption, imports, and caps — no closed-form production
     * (that would double-count the real harvest). No-op if already current.
     */
    public void reconcileAwakeTo(long targetDay, EnvironmentSurvey survey,
                                 LedgerConfig config, StockTable table) {
        long behind = targetDay - economy.lastSimulatedDay();
        for (long i = 0; i < behind; i++) {
            economy = Ledger.resolveTheaterDay(economy, survey, config).economy();
        }
        if (behind > 0) {
            settleStores(table);
        }
    }

    /** See {@link #awake} — theater-fidelity flag maintained by the driver. */
    public boolean isAwake() {
        return awake;
    }

    public void setAwake(boolean awake) {
        this.awake = awake;
    }

    /**
     * Make the per-item stores agree with the ledger's aggregate food stock:
     * surplus is distributed into items by the role's table, deficit is drained
     * deepest-pile-first. Conservation: after this, {@code stores.total() ==
     * economy.foodStock()} exactly.
     */
    public void settleStores(StockTable table) {
        int delta = economy.foodStock() - stores.total();
        if (delta > 0) {
            stores.distribute(delta, table);
        } else if (delta < 0) {
            stores.drain(-delta);
        }
    }

    /**
     * A worker (or debug command) deposits concrete items into the stores; the
     * ledger's aggregate moves with it so the two never drift.
     */
    public void depositToStores(String itemId, int count) {
        stores.add(itemId, count);
        economy = economy.withDeposit(count);
    }

    /**
     * A worker draws concrete items back out of the stores for a production input
     * — the Shepherd spending banked wheat as breeding feed (behaviors §3.4). The
     * ledger's aggregate drops with the items (no treasury change, unlike a sale),
     * so {@code stores.total() == foodStock} still holds. Returns the count
     * actually removed (may be less than asked if stock ran low).
     */
    public int consumeFromStores(String itemId, int count) {
        int removed = stores.remove(itemId, count);
        if (removed > 0) {
            economy = economy.withTrade(removed, 0);
        }
        return removed;
    }

    /**
     * The Butcher's hearth conversion (§5.1.2): up to {@code n} units of a raw
     * item become the same number of dish items, in place. The stores' total —
     * and with it the ledger's aggregate food stock — never moves, so the
     * conversion conserves items by construction; only the composition (and
     * thus the emerald value the stock table assigns it) changes. Returns the
     * count actually converted, limited by the raw units on hand — no raw
     * input, no dishes.
     */
    public int convertInStores(String rawId, String dishId, int n) {
        int removed = stores.remove(rawId, n);
        if (removed > 0) {
            stores.add(dishId, removed);
        }
        return removed;
    }

    /**
     * A completed player trade (§3.4): pull the sold items from the stores and
     * credit the emeralds paid to the treasury. Returns the count actually
     * removed (less than asked if stock ran low — offers self-correct on the
     * next rebuild, Law 4).
     */
    public int applyTrade(String itemId, int count, int emeraldsPaid) {
        int removed = stores.remove(itemId, count);
        economy = economy.withTrade(removed, emeraldsPaid);
        return removed;
    }

    /**
     * A completed buy-offer trade (§3.4/§4.1.1): the player's crops enter the
     * stores as resellable stock and the treasury pays out. The payout is
     * clamped to the treasury (the offer uses were sized so it never bites) and
     * charged against today's buy budget. Returns the emeralds actually paid.
     */
    public int applyBuy(String itemId, int count, int emeraldsPaid) {
        rollBuyDayIfNeeded();
        int paid = Math.min(Math.max(0, emeraldsPaid), economy.treasury());
        if (count > 0) {
            stores.add(itemId, count);
        }
        economy = economy.withBuy(count, paid);
        buySpentToday += paid;
        return paid;
    }

    /**
     * Emeralds this village can still spend buying crops today (§3.4 daily
     * volume cap): the treasury balance, capped by the configured daily volume
     * and by what today's buying has already spent. Never negative.
     */
    public int buyBudgetToday(LedgerConfig config) {
        rollBuyDayIfNeeded();
        int capRemaining = config.dailyBuyCap() - buySpentToday;
        return Math.max(0, Math.min(economy.treasury(), capRemaining));
    }

    // --- environment survey (§3.5) ------------------------------------------

    /** True if the cached survey is absent or more than {@value #SURVEY_INTERVAL_DAYS} days old. */
    public boolean isSurveyStale(long currentDay) {
        return cachedSurvey == null || currentDay - lastSurveyDay >= SURVEY_INTERVAL_DAYS;
    }

    /** Store a freshly-scanned survey and record the day it was taken. */
    public void updateSurvey(EnvironmentSurvey survey, long day) {
        this.cachedSurvey = survey;
        this.lastSurveyDay = day;
    }

    @Nullable
    public EnvironmentSurvey cachedSurvey() {
        return cachedSurvey;
    }

    // --- internal helpers ---------------------------------------------------

    /** Zero the daily buy spend when the ledger has rolled to a new day. */
    private void rollBuyDayIfNeeded() {
        long day = economy.lastSimulatedDay();
        if (day != buyTrackingDay) {
            buyTrackingDay = day;
            buySpentToday = 0;
        }
    }

    // --- persistence -----------------------------------------------------

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putUUID("id", id);
        tag.putLong("center", center.asLong());
        tag.putInt("radius", radius);
        tag.putInt("treasury", economy.treasury());
        tag.putInt("food", economy.foodStock());
        tag.putLong("lastDay", economy.lastSimulatedDay());
        tag.putInt("buySpent", buySpentToday);
        tag.putLong("buyDay", buyTrackingDay);
        if (cachedSurvey != null) {
            CompoundTag s = new CompoundTag();
            s.putInt("capacity", cachedSurvey.producerCapacity());
            s.putInt("workers", cachedSurvey.workers());
            s.putInt("population", cachedSurvey.population());
            tag.put("survey", s);
            tag.putLong("surveyDay", lastSurveyDay);
        }
        CompoundTag storesTag = new CompoundTag();
        for (Map.Entry<String, Integer> e : stores.view().entrySet()) {
            storesTag.putInt(e.getKey(), e.getValue());
        }
        tag.put("stores", storesTag);
        ListTag claimList = new ListTag();
        for (ShopClaim claim : claims.values()) {
            claimList.add(claim.save());
        }
        tag.put("claims", claimList);
        tag.put("residents", roster.save());
        tag.putLong("censusDay", lastCensusDay);
        return tag;
    }

    public static Village load(CompoundTag tag) {
        Village village = new Village(
                tag.getUUID("id"),
                BlockPos.of(tag.getLong("center")),
                tag.getInt("radius"),
                new VillageEconomy(tag.getInt("treasury"), tag.getInt("food"), tag.getLong("lastDay")));
        village.buySpentToday = tag.getInt("buySpent");
        village.buyTrackingDay = tag.contains("buyDay") ? tag.getLong("buyDay") : Long.MIN_VALUE;
        if (tag.contains("survey")) {
            CompoundTag s = tag.getCompound("survey");
            village.cachedSurvey = new EnvironmentSurvey(
                    s.getInt("capacity"), s.getInt("workers"), s.getInt("population"));
            village.lastSurveyDay = tag.getLong("surveyDay");
        }
        CompoundTag storesTag = tag.getCompound("stores");
        for (String itemId : storesTag.getAllKeys()) {
            int count = storesTag.getInt(itemId);
            if (count > 0) {
                village.stores.add(itemId, count);
            }
        }
        ListTag claimList = tag.getList("claims", Tag.TAG_COMPOUND);
        for (int i = 0; i < claimList.size(); i++) {
            ShopClaim claim = ShopClaim.load(claimList.getCompound(i));
            village.claims.put(claim.stand(), claim);
        }
        village.roster.load(tag.getList("residents", Tag.TAG_COMPOUND));
        village.lastCensusDay = tag.contains("censusDay")
                ? tag.getLong("censusDay") : Long.MIN_VALUE;
        return village;
    }
}
