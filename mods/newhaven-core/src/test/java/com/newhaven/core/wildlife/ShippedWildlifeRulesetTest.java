package com.newhaven.core.wildlife;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Parity gate on the shipped ruleset: every {@code data/newhaven_core/wildlife/*.json} the mod ships
 * must parse with the real codec into a governed biome with at least one spawn row — so a hand-edit
 * that breaks a file is caught in CI, not discovered live as a silently-vanilla biome. Mirrors
 * Hearthfolk's shipped-data parity approach, walking the classpath instead of a fixed role list.
 */
class ShippedWildlifeRulesetTest {

    private static final String DIR = "/data/newhaven_core/wildlife";

    @Test
    void everyShippedRulesetFileParsesAndGovernsSomething() throws Exception {
        URL url = ShippedWildlifeRulesetTest.class.getResource(DIR);
        assertNotNull(url, "shipped wildlife ruleset directory missing from classpath: " + DIR);
        Path root = Path.of(url.toURI());

        int count = 0;
        try (Stream<Path> files = Files.walk(root)) {
            for (Path p : (Iterable<Path>) files.filter(f -> f.toString().endsWith(".json"))::iterator) {
                JsonObject root0;
                try (var in = Files.newInputStream(p)) {
                    root0 = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8))
                            .getAsJsonObject();
                }
                BiomeRules rules = WildlifeRulesetCodec.parseBiome(root0, p.getFileName().toString());
                assertFalse(rules.biome().isBlank(), p + " must name a biome");
                boolean any = rules.governs("creature") || rules.governs("ambient")
                        || rules.governs("water_ambient") || rules.governs("water_creature")
                        || rules.governs("monster");
                assertTrue(any, p + " must govern at least one category");
                // Every listed row must resolve to a plausible id + positive counts.
                for (String cat : List.of("creature", "ambient", "water_ambient", "water_creature", "monster")) {
                    List<SpawnEntry> spawns = rules.spawns(cat);
                    if (spawns != null) {
                        for (SpawnEntry e : spawns) {
                            assertTrue(e.weight() > 0 && e.min() > 0 && e.max() >= e.min(),
                                    p + " row " + e.entity() + " has bad weight/min/max");
                        }
                    }
                }
                count++;
            }
        }
        assertTrue(count >= 100, "expected the full generated ruleset (~109 biomes), found " + count);
    }
}
