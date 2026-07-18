package com.newhaven.hearthfolk.role.season;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Server datapack reload listener for {@code data/<namespace>/season_overrides/
 * <role>.json}. Parses each file with {@link SeasonOverrideCodec} and
 * republishes the result into {@link SeasonOverrides}. Registered on
 * {@code AddReloadListenerEvent} so it runs on server start and every
 * {@code /reload} — the same lifecycle as {@code StockLoader}.
 *
 * <p>Files are keyed by their path segment (the role, e.g. {@code "fisher"}),
 * matching {@code ResourceLocation#getPath()} of the installed role ids. A file
 * that fails to parse is logged and skipped, never crashing the reload.
 */
public final class SeasonOverrideLoader extends SimpleJsonResourceReloadListener {

    private static final Logger LOGGER = LoggerFactory.getLogger(SeasonOverrideLoader.class);
    private static final Gson GSON = new GsonBuilder().create();
    private static final String DIRECTORY = "season_overrides";

    public SeasonOverrideLoader() {
        super(GSON, DIRECTORY);
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager,
                         ProfilerFiller profiler) {
        Map<String, RoleSeasonOverrides> loaded = new HashMap<>();
        for (Map.Entry<ResourceLocation, JsonElement> file : files.entrySet()) {
            ResourceLocation id = file.getKey();
            try {
                RoleSeasonOverrides overrides =
                        SeasonOverrideCodec.parse(file.getValue().getAsJsonObject(), id.toString());
                loaded.put(id.getPath(), overrides);
            } catch (RuntimeException e) {
                LOGGER.error("failed to load season overrides {}: {}; skipping", id, e.getMessage());
            }
        }
        SeasonOverrides.replace(loaded);
        LOGGER.info("loaded {} season override file(s): {}", loaded.size(), loaded.keySet());
    }
}
