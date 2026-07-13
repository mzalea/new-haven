package com.newhaven.foodeffects;

/** Resolved `(WaterClass, ClimateBand)` pair for a fished-in biome. */
public record BiomeCell(String waterClass, String climateBand) {

    /** Key used in {@code cell_crate_tiers}: {@code water_class.climate_band}. */
    public String key() {
        return waterClass + "." + climateBand;
    }
}
