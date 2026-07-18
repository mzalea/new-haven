package com.newhaven.hearthfolk.economy;

/**
 * Turns a surveyed capacity into a daily production figure (spec §3.5):
 * {@code dailyYield = f(capacity) × seasonMult × workers}. Pure and integer-only
 * so the ledger's conservation math never drifts.
 *
 * <p>{@code f} is linear in capacity up to a per-worker soft cap — diminishing
 * returns keep production in "convenient, never free" territory (Law 5): more
 * farmland helps until one farmer is saturated, then extra farmland needs extra
 * farmers. Monotonic non-decreasing in every input, which the invariant tests
 * lean on.
 */
public final class CapacityCurve {

    private CapacityCurve() {}

    /**
     * @param survey the cached environment survey (capacity + workers)
     * @param seasonMultPercent season yield multiplier (100 = ×1.0)
     * @param config tuning constants
     * @return non-negative food units produced this day
     */
    public static int dailyYield(EnvironmentSurvey survey, int seasonMultPercent, LedgerConfig config) {
        if (survey.workers() == 0 || seasonMultPercent == 0) {
            return 0;
        }
        int perWorkerRaw = Math.min(
                survey.producerCapacity() * config.yieldPerCapacity(),
                config.perWorkerYieldCap());
        long scaled = (long) perWorkerRaw * survey.workers() * seasonMultPercent / 100L;
        return (int) Math.min(scaled, Integer.MAX_VALUE);
    }
}
