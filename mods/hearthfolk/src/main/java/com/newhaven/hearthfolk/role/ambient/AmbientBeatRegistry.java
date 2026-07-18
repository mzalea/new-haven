package com.newhaven.hearthfolk.role.ambient;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.newhaven.hearthfolk.HearthfolkMod;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.core.registries.BuiltInRegistries;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Loads the ambient job-site rows from {@code data/hearthfolk/ambient_beats/*.json}
 * on every datapack reload (behaviors note §2). A datapack layer so the pack — or
 * a player — can skin a profession's beat without a code change, and so modded
 * professions from structure mods can get their own rows.
 *
 * <p>Each file is parsed by the pure {@link AmbientBeatCodec} (bad rows are logged
 * and skipped, never fatal) and keyed by its {@code profession} field, not its
 * filename, so a row for {@code minecraft:librarian} lands regardless of what the
 * file is called. {@link #rowFor} returns {@link AmbientBeatRow#FALLBACK} for any
 * profession without a row — the code-guaranteed floor means no villager is ever
 * inert, even with an empty or missing datapack.
 */
@EventBusSubscriber(modid = HearthfolkMod.MOD_ID)
public final class AmbientBeatRegistry extends SimpleJsonResourceReloadListener {

    private static final Logger LOG = LoggerFactory.getLogger(AmbientBeatRegistry.class);
    private static final Gson GSON = new Gson();
    private static final String DIRECTORY = "ambient_beats";

    /** Live rows, keyed by profession id. Replaced wholesale on each reload. */
    private static volatile Map<ResourceLocation, AmbientBeatRow> rows = Map.of();

    public AmbientBeatRegistry() {
        super(GSON, DIRECTORY);
    }

    @SubscribeEvent
    public static void onAddReloadListeners(AddReloadListenerEvent event) {
        event.addListener(new AmbientBeatRegistry());
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files,
                         ResourceManager resourceManager, ProfilerFiller profiler) {
        Map<ResourceLocation, AmbientBeatRow> loaded = new HashMap<>();
        for (Map.Entry<ResourceLocation, JsonElement> file : files.entrySet()) {
            AmbientBeatCodec.parse(file.getValue(), file.getKey().toString()).ifPresent(row -> {
                ResourceLocation profession = ResourceLocation.tryParse(row.profession());
                if (profession == null) {
                    return;
                }
                if (loaded.put(profession, row) != null) {
                    LOG.warn("Duplicate ambient beat row for profession {}", profession);
                }
            });
        }
        rows = Map.copyOf(loaded);
        LOG.info("Loaded {} ambient beat rows", rows.size());
    }

    /** The row for a profession, or {@link AmbientBeatRow#FALLBACK} if it has none. */
    public static AmbientBeatRow rowFor(VillagerProfession profession) {
        ResourceLocation id = BuiltInRegistries.VILLAGER_PROFESSION.getKey(profession);
        AmbientBeatRow row = id == null ? null : rows.get(id);
        return row != null ? row : AmbientBeatRow.FALLBACK;
    }
}
