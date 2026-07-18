package com.newhaven.hearthfolk.role.butcher;

import com.newhaven.hearthfolk.economy.Season;
import com.newhaven.hearthfolk.role.RoleInstaller;
import com.newhaven.hearthfolk.role.StockTables;
import com.newhaven.hearthfolk.village.Village;
import java.util.List;
import java.util.Optional;

/**
 * The Butcher's economy beat (spec §5.1.2): apply {@link ButcherCook} plans to
 * a village's stores through {@link Village#convertInStores} — the only
 * mutation path, so conservation holds wherever a conversion comes from. Both
 * fidelities settle through the same plan arithmetic (§3.6): awake days cook
 * one dish per hearth cycle as the theater actually performs it
 * ({@link #cookOne}); asleep days resolve the identical conversion closed-form
 * ({@link #resolveAsleepDays}). Same stores in, same dishes out.
 *
 * <p>Mirror of {@code FarmWork}/{@code FishWork}: kept separate from the
 * stagecraft so the economy effect unit-tests and RCON-asserts without
 * pathfinding timing.
 */
public final class ButcherWork {

    private ButcherWork() {}

    /**
     * Cook a single dish from the stores — one hearth cycle of the awake
     * theater. Empty if nothing is cookable (no raw input → no dishes). The
     * caller enforces the daily cap; this just performs one honest conversion.
     */
    public static Optional<ButcherCook.Conversion> cookOne(Village village) {
        List<ButcherCook.Conversion> plan = ButcherCook.planDay(village.stores().view(), 1);
        if (plan.isEmpty()) {
            return Optional.empty();
        }
        ButcherCook.Conversion c = plan.get(0);
        if (village.convertInStores(c.rawId(), c.dishId(), 1) == 0) {
            return Optional.empty(); // stores moved under us — plan again next cycle
        }
        return Optional.of(c);
    }

    /**
     * Resolve a hibernation gap's cooking in closed form (§3.6/§5.1.2): each
     * asleep day converts {@code min(rawAvailable, cookCap × seasonMult ×
     * butchers)}, day by day against the real stores, until the gap is settled
     * or the raw input runs out. Assumes a constant season across the gap,
     * same as {@code Ledger.resolveDays}. Returns the total dishes cooked.
     */
    public static int resolveAsleepDays(Village village, Season season, long days, int butchers) {
        if (days <= 0 || butchers <= 0) {
            return 0;
        }
        int perDay = ButcherCook.dailyCap(ButcherCook.COOK_CAP, season) * butchers;
        int cooked = 0;
        for (long d = 0; d < days; d++) {
            List<ButcherCook.Conversion> plan = ButcherCook.planDay(village.stores().view(), perDay);
            if (plan.isEmpty()) {
                break; // raw input exhausted — the rest of the gap cooks nothing
            }
            for (ButcherCook.Conversion c : plan) {
                cooked += village.convertInStores(c.rawId(), c.dishId(), 1);
            }
        }
        return cooked;
    }

    /** True if the stores hold any dish the Butcher sells — display stock. */
    public static boolean hasDishInStores(Village village) {
        for (var entry : StockTables.sells(RoleInstaller.BUTCHER.getPath()).entries()) {
            if (village.stores().count(entry.itemId()) > 0) {
                return true;
            }
        }
        return false;
    }

    /** True if the stores hold any raw input the hearth could cook. */
    public static boolean hasRawInput(Village village) {
        return !ButcherCook.planDay(village.stores().view(), 1).isEmpty();
    }
}
