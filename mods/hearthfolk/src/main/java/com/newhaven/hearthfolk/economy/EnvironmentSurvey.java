package com.newhaven.hearthfolk.economy;

/**
 * A cached snapshot of the village's actual world state that drives daily yields
 * (spec §3.5, "Environment capacity — scarcity is real"). Re-run on village wake
 * and weekly, never per-tick. Poor terrain → genuinely poor village.
 *
 * <p>v1 (Farmer) uses {@code producerCapacity} = planted farmland blocks (a crop
 * growing on the farmland) within the village radius — empty fields contribute
 * zero (captain ruling 2026-07-10 §1). Fisher/Forester feed their own capacity
 * into the same field; the ledger doesn't care what produced the number.
 *
 * @param producerCapacity surveyed capacity units (Farmer: planted farmland)
 * @param workers          producer villagers of the lead role
 * @param population       total villagers consuming from stores
 */
public record EnvironmentSurvey(int producerCapacity, int workers, int population) {

    public EnvironmentSurvey {
        if (producerCapacity < 0 || workers < 0 || population < 0) {
            throw new IllegalArgumentException("survey values must be non-negative");
        }
    }
}
