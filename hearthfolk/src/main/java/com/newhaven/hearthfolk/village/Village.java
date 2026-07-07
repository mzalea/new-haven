package com.newhaven.hearthfolk.village;

import com.newhaven.hearthfolk.economy.EnvironmentSurvey;
import com.newhaven.hearthfolk.economy.Ledger;
import com.newhaven.hearthfolk.economy.LedgerConfig;
import com.newhaven.hearthfolk.economy.Season;
import com.newhaven.hearthfolk.economy.VillageEconomy;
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

    private void growToInclude(BlockPos stand) {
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

    // --- persistence -----------------------------------------------------

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putUUID("id", id);
        tag.putLong("center", center.asLong());
        tag.putInt("radius", radius);
        tag.putInt("treasury", economy.treasury());
        tag.putInt("food", economy.foodStock());
        tag.putLong("lastDay", economy.lastSimulatedDay());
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
        return tag;
    }

    public static Village load(CompoundTag tag) {
        Village village = new Village(
                tag.getUUID("id"),
                BlockPos.of(tag.getLong("center")),
                tag.getInt("radius"),
                new VillageEconomy(tag.getInt("treasury"), tag.getInt("food"), tag.getLong("lastDay")));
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
        return village;
    }
}
