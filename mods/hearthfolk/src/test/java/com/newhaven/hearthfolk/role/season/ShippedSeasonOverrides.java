package com.newhaven.hearthfolk.role.season;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * Test-side stand-in for {@link SeasonOverrideLoader}: parses the shipped
 * {@code data/hearthfolk/season_overrides/<role>.json} files off the classpath
 * with the real codec and seeds {@link SeasonOverrides}. Unit tests that
 * exercise season-dependent logic seed through here, so they assert against
 * the very rows the mod ships — the parity gate runs on real data, not
 * fixtures.
 */
public final class ShippedSeasonOverrides {

    private ShippedSeasonOverrides() {}

    /** Seed {@link SeasonOverrides} with the shipped files for the given roles. */
    public static void seed(String... roles) {
        Map<String, RoleSeasonOverrides> parsed = new HashMap<>();
        for (String role : roles) {
            parsed.put(role, parse(role));
        }
        SeasonOverrides.replace(parsed);
    }

    /** Parse one shipped role file exactly as the datapack loader would. */
    public static RoleSeasonOverrides parse(String role) {
        String path = "/data/hearthfolk/season_overrides/" + role + ".json";
        try (InputStream in = ShippedSeasonOverrides.class.getResourceAsStream(path)) {
            if (in == null) {
                throw new IllegalStateException("shipped data file missing from classpath: " + path);
            }
            JsonObject root = JsonParser
                    .parseReader(new InputStreamReader(in, StandardCharsets.UTF_8))
                    .getAsJsonObject();
            return SeasonOverrideCodec.parse(root, "hearthfolk:" + role);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
