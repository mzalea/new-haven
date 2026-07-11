package com.newhaven.hearthfolk.role;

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
 * Server datapack reload listener for {@code data/<namespace>/stock_tables/
 * <role>.json}. Parses each file with {@link StockCodec} and republishes the
 * result into {@link StockTables}. Registered on {@code AddReloadListenerEvent}
 * so it runs on server start and every {@code /reload}.
 *
 * <p>Files are keyed by their path segment (the role, e.g. {@code "farmer"}),
 * matching {@code ResourceLocation#getPath()} of the installed role ids. A file
 * that fails to parse is logged and skipped, never crashing the reload.
 */
public final class StockLoader extends SimpleJsonResourceReloadListener {

    private static final Logger LOGGER = LoggerFactory.getLogger(StockLoader.class);
    private static final Gson GSON = new GsonBuilder().create();
    private static final String DIRECTORY = "stock_tables";

    public StockLoader() {
        super(GSON, DIRECTORY);
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager,
                         ProfilerFiller profiler) {
        Map<String, RoleStock> loaded = new HashMap<>();
        for (Map.Entry<ResourceLocation, JsonElement> file : files.entrySet()) {
            ResourceLocation id = file.getKey();
            try {
                RoleStock stock = StockCodec.parse(file.getValue().getAsJsonObject(), id.toString());
                loaded.put(id.getPath(), stock);
                // Authoring-error tripwires (row-level errors are StockCodec's):
                // the map is keyed by filename, and only installed roles serve.
                StockCodec.roleFieldMismatch(file.getValue().getAsJsonObject(), id.getPath())
                        .ifPresent(declared -> LOGGER.warn(
                                "stock table {} declares role '{}' but is keyed by its filename;"
                                        + " it will serve '{}'", id, declared, id.getPath()));
                if (!RoleInstaller.rolePaths().contains(id.getPath())) {
                    LOGGER.warn("stock table {} matches no installed role;"
                            + " it serves no villager until a role '{}' exists", id, id.getPath());
                }
            } catch (RuntimeException e) {
                LOGGER.error("failed to load stock table {}: {}; skipping", id, e.getMessage());
            }
        }
        StockTables.replace(loaded);
        LOGGER.info("loaded {} stock table(s): {}", loaded.size(), loaded.keySet());
    }
}
