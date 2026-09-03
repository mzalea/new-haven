package com.newhaven.core.wildlife;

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
 * Server datapack reload listener for {@code data/newhaven_core/wildlife/*.json}. Parses each file
 * with {@link WildlifeRulesetCodec} and republishes into {@link WildlifeRuleset}. Registered on
 * {@code AddReloadListenerEvent} so it runs on server start and every {@code /reload} — the same
 * lifecycle as Hearthfolk's {@code SeasonOverrideLoader}, which is the pattern this mirrors.
 *
 * <p>The file named {@code defaults} is the global tuning; every other file is a per-biome ruleset
 * keyed by its {@code "biome"} field. A file that fails to parse is logged and skipped, never crashing
 * the reload — so a bad hand-edit degrades to "that biome falls back to vanilla", not a broken server.
 */
public final class WildlifeRulesetLoader extends SimpleJsonResourceReloadListener {

    private static final Logger LOGGER = LoggerFactory.getLogger(WildlifeRulesetLoader.class);
    private static final Gson GSON = new GsonBuilder().create();
    private static final String DIRECTORY = "wildlife";

    public WildlifeRulesetLoader() {
        super(GSON, DIRECTORY);
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager,
                         ProfilerFiller profiler) {
        Map<String, BiomeRules> biomes = new HashMap<>();
        for (Map.Entry<ResourceLocation, JsonElement> file : files.entrySet()) {
            ResourceLocation id = file.getKey();
            try {
                BiomeRules rules = WildlifeRulesetCodec.parseBiome(file.getValue().getAsJsonObject(),
                        id.toString());
                biomes.put(rules.biome(), rules);
            } catch (RuntimeException e) {
                LOGGER.error("failed to load wildlife ruleset {}: {}; skipping", id, e.getMessage());
            }
        }
        WildlifeRuleset.replace(biomes);
        WildlifeRuleset.logLoad();
    }
}
