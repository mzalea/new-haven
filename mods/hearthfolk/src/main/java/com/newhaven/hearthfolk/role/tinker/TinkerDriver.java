package com.newhaven.hearthfolk.role.tinker;

import com.newhaven.hearthfolk.HearthfolkAttachments;
import com.newhaven.hearthfolk.HearthfolkMod;
import com.newhaven.hearthfolk.economy.Season;
import com.newhaven.hearthfolk.role.RoleInstaller;
import com.newhaven.hearthfolk.role.ambient.AmbientBeatRow;
import com.newhaven.hearthfolk.role.ambient.JobSiteBeat;
import com.newhaven.hearthfolk.role.farmer.SeasonBridge;
import com.newhaven.hearthfolk.village.DayClock;
import com.newhaven.hearthfolk.village.Village;
import com.newhaven.hearthfolk.village.VillageRegistry;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Drives the Tinker's anvil beat (spec §5.4.2) on a throttled server tick. The
 * clang itself is the generic {@link JobSiteBeat} — swing, {@code crit} sparks,
 * {@code block.anvil.use} on interval — fed the {@link #ANVIL_ROW} data row; the
 * Tinker-specific {@link TinkerTheater} overlay (tool display, rare heavy strike,
 * daily forge) runs right after. The Tinker is a working role, so the ambient
 * tier deliberately skips it ({@code AmbientBeats} classifies it {@code
 * WORKING_ROLE}); this driver runs the same job-site behavior for it directly —
 * reuse over a parallel implementation.
 *
 * <p>Scanned near <em>players</em> like the ambient driver, not by the village
 * leash: the beat's whole output is particles and positional sound only a nearby
 * client perceives, and the forge is awake-fidelity (tools accrue only while
 * watched — no closed-form asleep resolution in v1, STATUS.md). Each beat is told
 * the {@code (from, to]} game-time window so a swing or sound boundary between
 * samples is never missed.
 */
@EventBusSubscriber(modid = HearthfolkMod.MOD_ID)
public final class TinkerDriver {

    /** Sample this often — well under the 60–100 tick swing cadence (matches the ambient driver). */
    static final int SCAN_INTERVAL = 10;
    /** Only Tinkers this close to a player run the beat (particles/sound range). */
    static final int AMBIENT_RADIUS = 48;

    /**
     * The anvil clang as a job-site data row: {@code crit} sparks at the anvil
     * face, {@code block.anvil.use} on a ~160-tick interval (±25% per-villager
     * jitter is applied by {@link com.newhaven.hearthfolk.role.ambient.BeatSchedule}).
     * The held item is empty here — {@link TinkerTheater} owns the hand so the
     * rotating tool display is not fought.
     */
    static final AmbientBeatRow ANVIL_ROW = new AmbientBeatRow(
            "hearthfolk:tinker",
            "minecraft:crit",
            "minecraft:block.anvil.use",
            160,
            Optional.empty(),
            Optional.empty());

    /** One overlay state machine per live Tinker, keyed by UUID. */
    private static final Map<UUID, TinkerTheater> ACTIVE = new HashMap<>();

    private TinkerDriver() {}

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (server.getTickCount() % SCAN_INTERVAL != 0) {
            return;
        }
        for (ServerLevel level : server.getAllLevels()) {
            tickLevel(level);
        }
    }

    private static void tickLevel(ServerLevel level) {
        if (level.players().isEmpty()) {
            return;
        }
        long toTick = level.getGameTime();
        long fromTick = toTick - SCAN_INTERVAL;
        long currentDay = level.getDayTime() / DayClock.TICKS_PER_DAY;
        DayClock.Band band = DayClock.bandAt(level.getDayTime());
        Season season = SeasonBridge.current(level); // one read per level per scan (§3.7)
        VillageRegistry registry = VillageRegistry.get(level);

        boolean dirty = false;
        Set<Integer> seen = new HashSet<>();
        for (ServerPlayer player : level.players()) {
            AABB box = player.getBoundingBox().inflate(AMBIENT_RADIUS);
            for (Villager villager : level.getEntitiesOfClass(Villager.class, box)) {
                if (!seen.add(villager.getId())) {
                    continue; // already handled via another player this scan
                }
                if (!villager.getData(HearthfolkAttachments.ROLE_STATE)
                        .isInstalled(RoleInstaller.TINKER, RoleInstaller.TINKER_VERSION)) {
                    continue;
                }
                dirty |= tickTinker(level, registry, villager, fromTick, toTick, band, season, currentDay);
            }
        }
        if (dirty) {
            registry.setDirty();
        }
    }

    private static boolean tickTinker(ServerLevel level, VillageRegistry registry, Villager tinker,
                                      long fromTick, long toTick, DayClock.Band band,
                                      Season season, long currentDay) {
        TinkerTheater theater = ACTIVE.computeIfAbsent(tinker.getUUID(), u -> new TinkerTheater());
        theater.rollDay(currentDay);
        // The shared clang first (swing / crit / anvil.use), then the smith's overlay.
        JobSiteBeat.tick(tinker, level, ANVIL_ROW, fromTick, toTick, band, season);
        Village village = registry.findContaining(tinker.blockPosition()).orElse(null);
        return theater.overlay(level, tinker, village, band, season, SCAN_INTERVAL);
    }

    /**
     * Clean interruption on chunk-unload and death: drop the tracking entry and
     * release the stance so a saved/removed Tinker never keeps a held tool.
     */
    @SubscribeEvent
    public static void onEntityLeave(EntityLeaveLevelEvent event) {
        if (event.getEntity() instanceof Villager villager) {
            TinkerTheater theater = ACTIVE.remove(villager.getUUID());
            if (theater != null) {
                theater.release(villager);
            }
        }
    }
}
