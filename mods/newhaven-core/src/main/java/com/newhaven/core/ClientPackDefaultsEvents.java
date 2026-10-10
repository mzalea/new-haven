package com.newhaven.core;

import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.repository.PackRepository;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.slf4j.Logger;

/**
 * Client side of {@link ClientPackDefaults}: on the first tick after the game has loaded, turns on any
 * pack that is due, the same way the game applies options.txt at startup, saves options and reloads
 * resources once. The keys already applied live in config/newhaven_core-client-packs.txt, so a player
 * who turns a pack off again keeps it off.
 */
final class ClientPackDefaultsEvents {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String MARKER = "newhaven_core-client-packs.txt";
    private static boolean done;

    private ClientPackDefaultsEvents() {}

    @SubscribeEvent
    static void onTick(ClientTickEvent.Post event) {
        if (done) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.getOverlay() != null) return;                    // still loading resources
        done = true;
        Path marker = FMLPaths.CONFIGDIR.get().resolve(MARKER);
        Set<String> applied = new HashSet<>();
        try {
            if (Files.exists(marker)) applied.addAll(Files.readAllLines(marker, StandardCharsets.UTF_8));
        } catch (IOException e) {
            LOGGER.warn("Could not read {}; leaving resource packs as they are", marker, e);
            return;
        }
        PackRepository repo = mc.getResourcePackRepository();
        Optional<ClientPackDefaults.Change> change = ClientPackDefaults.next(mc.options.resourcePacks, repo.getAvailableIds(), applied);
        if (change.isEmpty()) return;
        boolean differs = !change.get().selected().equals(mc.options.resourcePacks);
        if (differs) {
            mc.options.resourcePacks.clear();
            mc.options.resourcePacks.addAll(change.get().selected());
            mc.options.loadSelectedResourcePacks(repo);
            mc.options.save();
        }
        try {
            Files.writeString(marker, change.get().key() + "\n", StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            LOGGER.warn("Could not record {} in {}; it will be offered again next start", change.get().key(), marker, e);
        }
        if (differs) {
            LOGGER.info("Turned on the pack's {} resource pack", change.get().key());
            mc.reloadResourcePacks();
        }
    }
}
