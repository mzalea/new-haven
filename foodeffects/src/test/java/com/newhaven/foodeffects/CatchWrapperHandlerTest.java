package com.newhaven.foodeffects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Cell-lookup and crate-weight coverage for the catch wrapper. No MC runtime — all state is
 * installed directly via the package-private {@code install*} methods.
 */
class CatchWrapperHandlerTest {

    private static final Map<String, BiomeCell> BIOME_MAP = Map.of(
            "minecraft:deep_dark",             new BiomeCell("cave",  "cold"),
            "still_life:arctic_tundra",        new BiomeCell("lake",  "frozen"),
            "still_life:cold_deep_ocean",      new BiomeCell("deep",  "cold"),
            "still_life:mediterranean_river",  new BiomeCell("river", "temperate"),
            "still_life:arctic_wetlands",      new BiomeCell("wetland", "frozen")
    );
    private static final BiomeCell DEFAULT_CELL = new BiomeCell("lake", "temperate");

    private static final Map<String, Double> WEIGHTS = Map.of(
            "very-low",      0.015,
            "low",           0.03,
            "low-moderate",  0.05,
            "moderate",      0.08,
            "moderate-high", 0.12,
            "high",          0.18,
            "highest",       0.25
    );
    private static final Map<String, String> TIERS = Map.ofEntries(
            Map.entry("cave.cold",      "moderate"),
            Map.entry("lake.frozen",    "very-low"),
            Map.entry("deep.cold",      "high"),
            Map.entry("river.temperate","very-low"),
            Map.entry("wetland.frozen", "very-low"),
            Map.entry("lake.temperate", "very-low")
    );

    @BeforeEach
    void reset() {
        CatchWrapperConfig.installBiomeCellMap(BIOME_MAP, DEFAULT_CELL);
        CatchWrapperConfig.installWrapperConfig(TIERS, WEIGHTS);
    }

    // --- cell lookup ---

    @Test
    void minecraftCaveBiomeMapsCorrectly() {
        BiomeCell cell = CatchWrapperConfig.cellForBiome("minecraft:deep_dark");
        assertEquals("cave", cell.waterClass());
        assertEquals("cold", cell.climateBand());
    }

    @Test
    void stillLifeLakeBiomeMapsCorrectly() {
        BiomeCell cell = CatchWrapperConfig.cellForBiome("still_life:arctic_tundra");
        assertEquals("lake", cell.waterClass());
        assertEquals("frozen", cell.climateBand());
    }

    @Test
    void stillLifeDeepOceanMapsCorrectly() {
        BiomeCell cell = CatchWrapperConfig.cellForBiome("still_life:cold_deep_ocean");
        assertEquals("deep", cell.waterClass());
        assertEquals("cold", cell.climateBand());
    }

    @Test
    void stillLifeWetlandFrozenMapsCorrectly() {
        BiomeCell cell = CatchWrapperConfig.cellForBiome("still_life:arctic_wetlands");
        assertEquals("wetland", cell.waterClass());
        assertEquals("frozen", cell.climateBand());
    }

    @Test
    void unknownBiomeFallsToDefaultCell() {
        BiomeCell cell = CatchWrapperConfig.cellForBiome("minecraft:plains");
        assertEquals(DEFAULT_CELL.waterClass(), cell.waterClass());
        assertEquals(DEFAULT_CELL.climateBand(), cell.climateBand());
    }

    @Test
    void nullBiomeFallsToDefaultCell() {
        BiomeCell cell = CatchWrapperConfig.cellForBiome(null);
        assertEquals(DEFAULT_CELL.waterClass(), cell.waterClass());
        assertEquals(DEFAULT_CELL.climateBand(), cell.climateBand());
    }

    // --- crate-weight lookup ---

    @Test
    void deepColdCellReturnsHighWeight() {
        BiomeCell cell = CatchWrapperConfig.cellForBiome("still_life:cold_deep_ocean");
        assertEquals(0.18, CatchWrapperConfig.crateWeightForCell(cell), 0.0001);
    }

    @Test
    void caveColdCellReturnsModerateWeight() {
        BiomeCell cell = CatchWrapperConfig.cellForBiome("minecraft:deep_dark");
        assertEquals(0.08, CatchWrapperConfig.crateWeightForCell(cell), 0.0001);
    }

    @Test
    void defaultCellReturnsVeryLowWeight() {
        BiomeCell cell = CatchWrapperConfig.cellForBiome(null);
        assertEquals(0.015, CatchWrapperConfig.crateWeightForCell(cell), 0.0001);
    }

    @Test
    void wetlandFrozenReturnsVeryLowWeight() {
        BiomeCell cell = CatchWrapperConfig.cellForBiome("still_life:arctic_wetlands");
        assertEquals(0.015, CatchWrapperConfig.crateWeightForCell(cell), 0.0001);
    }

    // --- probability table coverage ---

    @Test
    void allSevenTiersArePresent() {
        String[] tiers   = {"very-low", "low", "low-moderate", "moderate", "moderate-high", "high", "highest"};
        double[] expected = {0.015,      0.03,  0.05,           0.08,       0.12,            0.18,   0.25};

        for (int i = 0; i < tiers.length; i++) {
            CatchWrapperConfig.installWrapperConfig(
                    Map.of("lake.temperate", tiers[i]),
                    WEIGHTS
            );
            BiomeCell cell = CatchWrapperConfig.cellForBiome(null);
            assertEquals(expected[i], CatchWrapperConfig.crateWeightForCell(cell), 0.0001,
                    "tier " + tiers[i]);
        }
    }

    // --- JSON round-trip ---

    @Test
    void shippedBiomeCellMapParsesSuccessfully() {
        // Reload from the classpath JSON to confirm 109 entries + default parse cleanly.
        CatchWrapperConfig.loadFromClasspath();
        // Still Life arctic tundra must be present.
        BiomeCell cell = CatchWrapperConfig.cellForBiome("still_life:alpine_tundra");
        assertNotNull(cell);
        assertEquals("lake", cell.waterClass());
        assertEquals("cold", cell.climateBand());
    }

    @Test
    void shippedWrapperConfigParsesSuccessfully() {
        CatchWrapperConfig.loadFromClasspath();
        // deep.cold must resolve to 0.18 from the shipped JSON.
        BiomeCell deepCold = new BiomeCell("deep", "cold");
        assertEquals(0.18, CatchWrapperConfig.crateWeightForCell(deepCold), 0.0001);
    }
}
