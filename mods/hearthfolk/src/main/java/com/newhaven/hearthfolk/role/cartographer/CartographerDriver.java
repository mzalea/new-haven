package com.newhaven.hearthfolk.role.cartographer;

import com.newhaven.hearthfolk.HearthfolkAttachments;
import com.newhaven.hearthfolk.HearthfolkMod;
import com.newhaven.hearthfolk.economy.Season;
import com.newhaven.hearthfolk.role.RoleInstaller;
import com.newhaven.hearthfolk.role.ambient.AmbientBeatRegistry;
import com.newhaven.hearthfolk.role.ambient.AmbientBeatRow;
import com.newhaven.hearthfolk.role.ambient.JobSiteBeat;
import com.newhaven.hearthfolk.role.farmer.SeasonBridge;
import com.newhaven.hearthfolk.village.DayClock;
import com.newhaven.hearthfolk.village.Village;
import com.newhaven.hearthfolk.village.VillageRegistry;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Drives the Cartographer's day beats (spec §5.5, behaviors §3.8) on the same
 * throttled, mixin-free {@code ServerTickEvent.Post} pattern as the other role
 * drivers — no economy here (charts are built lazily at interact time by {@link
 * SeaChartOffers}, with the cold build amortized through {@link
 * SeaChartOffers#prewarmOne} one target per sample), so this driver is otherwise
 * pure standing theater:
 *
 * <ul>
 *   <li><b>MORNING</b> — {@link SurveyIdle}: gaze out to sea with a map, standing
 *       spot resolved once per day by the environment-contract predicate chain.
 *       In winter the survey moves indoors (§5) and the job-site beat covers it.</li>
 *   <li><b>MIDDAY / AFTERNOON</b> — the shared ambient {@link JobSiteBeat} at the
 *       cartography table (data row {@code ambient_beats/cartographer.json}); the
 *       beat itself drops the AFTERNOON swings for the winter fireside.</li>
 *   <li><b>DAWN / DUSK / NIGHT</b> — release the held map to vanilla scheduling.</li>
 * </ul>
 *
 * <p>Runs only inside the §3.6 hibernation bubble (a nearby player): the whole
 * output is a held item, a look direction, particles, and sound, which only a
 * nearby client perceives.
 */
@EventBusSubscriber(modid = HearthfolkMod.MOD_ID)
public final class CartographerDriver {

    /** Sample cadence — matches the ambient driver so the job-site beat reads right. */
    static final int INTERVAL_TICKS = 10;
    /** §3.6 hibernation bubble: custom behavior only runs this near a player. */
    static final int WAKE_RADIUS = 128;

    /** Per-cartographer cached survey spot, keyed by villager UUID. */
    private static final Map<UUID, State> STATE = new HashMap<>();

    private CartographerDriver() {}

    private static final class State {
        long spotDay = Long.MIN_VALUE;
        Optional<BlockPos> spot = Optional.empty();
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (server.getTickCount() % INTERVAL_TICKS != 0) {
            return;
        }
        for (ServerLevel level : server.getAllLevels()) {
            tickLevel(level);
        }
    }

    private static void tickLevel(ServerLevel level) {
        VillageRegistry registry = VillageRegistry.get(level);
        if (registry.count() == 0) {
            return;
        }
        long currentDay = level.getDayTime() / DayClock.TICKS_PER_DAY;
        long toTick = level.getGameTime();
        long fromTick = toTick - INTERVAL_TICKS;
        DayClock.Band band = DayClock.bandAt(level.getDayTime());
        for (Village village : registry.all()) {
            BlockPos c = village.center();
            if (!level.hasNearbyAlivePlayer(c.getX() + 0.5, c.getY() + 0.5, c.getZ() + 0.5, WAKE_RADIUS)) {
                continue; // hibernating — no audience, no theater (§3.6)
            }
            Season season = SeasonBridge.current(level);
            AABB leash = new AABB(village.center()).inflate(village.radius());
            boolean prewarmed = false;
            for (Villager villager : level.getEntitiesOfClass(Villager.class, leash)) {
                if (!villager.getData(HearthfolkAttachments.ROLE_STATE)
                        .isInstalled(RoleInstaller.CARTOGRAPHER, RoleInstaller.CARTOGRAPHER_VERSION)) {
                    continue;
                }
                if (!prewarmed) {
                    // §5.5.2: amortize the cold chart build (locate + render, ~350 ms
                    // per target) into one target per sample while the player is still
                    // approaching, so the first interact never pays it all at once.
                    SeaChartOffers.prewarmOne(level, villager.blockPosition(), village.id());
                    prewarmed = true;
                }
                tickCartographer(level, village, villager, band, season, currentDay, fromTick, toTick);
            }
        }
    }

    private static void tickCartographer(ServerLevel level, Village village, Villager villager,
                                         DayClock.Band band, Season season, long currentDay,
                                         long fromTick, long toTick) {
        switch (band) {
            case MORNING -> {
                if (season == Season.WINTER) {
                    jobSiteBeat(level, villager, band, season, fromTick, toTick);
                } else {
                    Optional<BlockPos> spot = surveySpot(level, village, villager, currentDay);
                    if (spot.isPresent()) {
                        SurveyIdle.tick(villager, spot.get());
                    } else {
                        SurveyIdle.release(villager); // (c) clean skip
                    }
                }
            }
            case MIDDAY, AFTERNOON -> jobSiteBeat(level, villager, band, season, fromTick, toTick);
            default -> SurveyIdle.release(villager); // DAWN / DUSK / NIGHT → vanilla
        }
    }

    /** Cache the survey spot once per day (bounded scan, behaviors §1b daily revalidation). */
    private static Optional<BlockPos> surveySpot(ServerLevel level, Village village,
                                                 Villager villager, long currentDay) {
        State state = STATE.computeIfAbsent(villager.getUUID(), k -> new State());
        if (state.spotDay != currentDay) {
            state.spot = SurveyIdle.findStandingSpot(level, village, villager);
            state.spotDay = currentDay;
        }
        return state.spot;
    }

    private static void jobSiteBeat(ServerLevel level, Villager villager, DayClock.Band band,
                                    Season season, long fromTick, long toTick) {
        AmbientBeatRow row = AmbientBeatRegistry.rowFor(VillagerProfession.CARTOGRAPHER);
        JobSiteBeat.tick(villager, level, row, fromTick, toTick, band, season);
    }

    /**
     * Clean interruption on chunk-unload and death: drop tracking and release the
     * held map so a saved/removed Cartographer never keeps an orphaned map.
     */
    @SubscribeEvent
    public static void onEntityLeave(EntityLeaveLevelEvent event) {
        if (event.getEntity() instanceof Villager villager) {
            if (STATE.remove(villager.getUUID()) != null) {
                SurveyIdle.release(villager);
            }
        }
    }
}
