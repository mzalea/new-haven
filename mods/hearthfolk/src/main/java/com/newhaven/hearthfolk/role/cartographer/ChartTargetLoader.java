package com.newhaven.hearthfolk.role.cartographer;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Server datapack reload listener for {@code data/<namespace>/chart_targets/
 * <name>.json} (spec §5.5, behaviors §3.8). Parses each file with {@link
 * ChartTargetCodec} and republishes the result into {@link ChartTargets}.
 * Registered on {@code AddReloadListenerEvent} (via {@link
 * com.newhaven.hearthfolk.role.HearthfolkReloadListeners}) so it runs on server
 * start and every {@code /reload}.
 *
 * <p>A file that fails to parse is logged and skipped, never crashing the reload
 * — the same discipline as {@link com.newhaven.hearthfolk.role.StockLoader}.
 */
public final class ChartTargetLoader extends SimpleJsonResourceReloadListener {

    private static final Logger LOGGER = LoggerFactory.getLogger(ChartTargetLoader.class);
    private static final Gson GSON = new Gson();
    private static final String DIRECTORY = "chart_targets";

    public ChartTargetLoader() {
        super(GSON, DIRECTORY);
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager,
                         ProfilerFiller profiler) {
        List<ChartTarget> loaded = new ArrayList<>();
        for (Map.Entry<ResourceLocation, JsonElement> file : files.entrySet()) {
            ChartTargetCodec.parse(file.getValue(), file.getKey().toString())
                    .ifPresent(loaded::add);
        }
        ChartTargets.replace(loaded);
        LOGGER.info("loaded {} sea-chart target(s)", loaded.size());
    }
}
