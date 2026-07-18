package com.newhaven.foodeffects;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The live, resolved view of {@code food_effects.json}: the parsed {@link FoodEntry} list plus a
 * resolved item-id → entry map for the eat handler's hot path. Loaded once from the classpath at
 * mod construction, and directly installable in tests. Until loaded it reports empty, so a
 * missing config never changes behavior (vanilla-neutral).
 */
public final class FoodEffectsRuntime {

    private static final Logger LOGGER = LoggerFactory.getLogger(FoodEffectsRuntime.class);
    private static final String CONFIG_PATH = "/data/foodeffects/food_effects.json";

    private static volatile List<FoodEntry> entries = List.of();
    private static volatile Map<ResourceLocation, FoodEntry> byItem = Map.of();

    private FoodEffectsRuntime() {}

    /** Read and install {@code food_effects.json} from the mod's classpath. */
    public static void loadFromClasspath() {
        String json = readClasspath(CONFIG_PATH);
        install(FoodEffectsData.parse(json));
        LOGGER.info("Food Effects: loaded {} configured item(s) from {}", entries.size(), CONFIG_PATH);
    }

    /**
     * Install a parsed entry list, rebuilding the resolved lookup. Public so GameTests can drive
     * the handlers against a synthetic config without touching the shipped JSON. The last entry
     * for a given item id wins.
     */
    public static void install(List<FoodEntry> parsed) {
        List<FoodEntry> copy = List.copyOf(parsed);
        Map<ResourceLocation, FoodEntry> map = new LinkedHashMap<>();
        for (FoodEntry entry : copy) {
            ResourceLocation id = ResourceLocation.tryParse(entry.item());
            if (id != null) {
                map.put(id, entry);
            }
        }
        entries = copy;
        byItem = Map.copyOf(map);
    }

    /** The parsed entries, in file order. */
    public static List<FoodEntry> entries() {
        return entries;
    }

    /** The entry configured for {@code id}, or {@code null} if none. */
    @Nullable
    public static FoodEntry forItem(ResourceLocation id) {
        return byItem.get(id);
    }

    @Nullable
    private static String readClasspath(String path) {
        try (InputStream in = FoodEffectsRuntime.class.getResourceAsStream(path)) {
            if (in == null) {
                LOGGER.warn("Food Effects: {} not found on the classpath; running vanilla-neutral", path);
                return null;
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (Exception ex) {
            LOGGER.warn("Food Effects: failed to read {}; running vanilla-neutral", path, ex);
            return null;
        }
    }
}
