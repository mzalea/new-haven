package com.newhaven.tempo;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A resolved per-category tempo knob: a default multiplier plus optional overrides keyed by
 * concrete id or by tag. Parsing is pure (no Minecraft), so the config surface unit-tests.
 *
 * <p>Config entries are {@code "key=value"} strings (the shape a NeoForge {@code ModConfigSpec}
 * string list can hold). A {@code key} beginning with {@code '#'} is a tag; otherwise it is a
 * concrete registry id. Malformed entries are skipped rather than failing the whole config, so
 * one typo in the pack's tempo config never bricks world load.
 *
 * <p>Resolution order (see {@code TempoTuning}): a concrete-id override wins over any tag
 * override, which wins over the category default.
 */
public final class TempoOverrides {

    private final double defaultValue;
    /** id string ("minecraft:wheat") → multiplier. */
    private final Map<String, Double> byId;
    /** tag string without leading '#' ("minecraft:crops") → multiplier. */
    private final Map<String, Double> byTag;

    private TempoOverrides(double defaultValue, Map<String, Double> byId, Map<String, Double> byTag) {
        this.defaultValue = defaultValue;
        this.byId = byId;
        this.byTag = byTag;
    }

    public double defaultValue() {
        return defaultValue;
    }

    public Map<String, Double> byId() {
        return byId;
    }

    public Map<String, Double> byTag() {
        return byTag;
    }

    /** Parse a default + a list of {@code "key=value"} entries; malformed entries are dropped. */
    public static TempoOverrides parse(double defaultValue, List<? extends String> entries) {
        Map<String, Double> byId = new LinkedHashMap<>();
        Map<String, Double> byTag = new LinkedHashMap<>();
        if (entries != null) {
            for (String raw : entries) {
                if (raw == null) {
                    continue;
                }
                String entry = raw.trim();
                if (entry.isEmpty() || entry.startsWith("//") || entry.startsWith("#") && !entry.contains("=")) {
                    continue;
                }
                int eq = entry.indexOf('=');
                if (eq <= 0 || eq == entry.length() - 1) {
                    continue;
                }
                String key = entry.substring(0, eq).trim();
                String valueText = entry.substring(eq + 1).trim();
                double value;
                try {
                    value = Double.parseDouble(valueText);
                } catch (NumberFormatException ex) {
                    continue;
                }
                if (value < 0.0 || Double.isNaN(value) || Double.isInfinite(value)) {
                    continue;
                }
                if (key.startsWith("#")) {
                    String tag = key.substring(1).trim();
                    if (!tag.isEmpty()) {
                        byTag.put(tag, value);
                    }
                } else {
                    byId.put(key, value);
                }
            }
        }
        return new TempoOverrides(defaultValue, byId, byTag);
    }

    /**
     * Resolve for an object whose concrete id is {@code id} and whose tag membership is answered
     * by {@code inTag}. Concrete-id override wins, then first matching tag override, then default.
     */
    public double resolve(String id, java.util.function.Predicate<String> inTag) {
        Double direct = byId.get(id);
        if (direct != null) {
            return direct;
        }
        for (Map.Entry<String, Double> tag : byTag.entrySet()) {
            if (inTag.test(tag.getKey())) {
                return tag.getValue();
            }
        }
        return defaultValue;
    }
}
