package com.newhaven.hearthfolk.role.butcher;

import com.newhaven.hearthfolk.HearthfolkAttachments;
import com.newhaven.hearthfolk.HearthfolkMod;
import com.newhaven.hearthfolk.economy.Season;
import com.newhaven.hearthfolk.role.RoleInstaller;
import com.newhaven.hearthfolk.role.farmer.SeasonBridge;
import com.newhaven.hearthfolk.village.DayClock;
import com.newhaven.hearthfolk.village.Village;
import com.newhaven.hearthfolk.village.VillageRegistry;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Drives the Butcher's WORK theater (spec §5.1.2) on a throttled server tick —
 * the same mixin-free pattern as the Fisher's driver: per Butcher, snapshot
 * the world, ask the pure {@link ButcherPlan} what to do, execute through the
 * per-villager {@link ButcherTheater} state machine.
 *
 * <p>The village-level economy reconcile (survey, wake, day-roll) stays in the
 * shared {@code TheaterDriver}; that driver also settles the Butcher's asleep
 * cooking in closed form on wake, so both fidelities meet at the same stores.
 * Awake conversions fire here, one hearth cycle at a time.
 */
@EventBusSubscriber(modid = HearthfolkMod.MOD_ID)
public final class ButcherDriver {

    /** Stagecraft cadence — swings and smoke read fine on a 10-tick grid. */
    static final int INTERVAL_TICKS = 10;
    /** §3.6 hibernation bubble: custom behavior only runs this near a player. */
    static final int WAKE_RADIUS = 128;

    /** One theater state machine per live Butcher, keyed by UUID. */
    private static final Map<UUID, ButcherTheater> ACTIVE = new HashMap<>();

    private ButcherDriver() {}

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
        boolean dirty = false;
        for (Village village : registry.all()) {
            if (!hasNearbyPlayer(level, village)) {
                continue; // hibernating: no audience, no theater (§3.6)
            }
            Season season = SeasonBridge.current(level);
            AABB leash = new AABB(village.center()).inflate(village.radius());
            for (Villager villager : level.getEntitiesOfClass(Villager.class, leash)) {
                if (!villager.getData(HearthfolkAttachments.ROLE_STATE)
                        .isInstalled(RoleInstaller.BUTCHER, RoleInstaller.BUTCHER_VERSION)) {
                    continue;
                }
                dirty |= tickButcher(level, village, villager, season, currentDay);
            }
        }
        if (dirty) {
            registry.setDirty();
        }
    }

    private static boolean tickButcher(ServerLevel level, Village village, Villager villager,
                                       Season season, long currentDay) {
        ButcherTheater theater = ACTIVE.computeIfAbsent(villager.getUUID(), u -> new ButcherTheater());
        theater.rollDay(currentDay);
        ButcherSnapshot snapshot = new ButcherSnapshot(
                DayClock.bandAt(level.getDayTime()),
                theater.marketWalkDone() || theater.hasMarketTarget(level, village, villager),
                theater.marketWalkDone(),
                theater.hasDishToDisplay(village),
                theater.displayDone());

        switch (ButcherPlan.next(snapshot)) {
            case MARKET_WALK -> theater.tickMarketWalk(villager, INTERVAL_TICKS);
            case HEARTH_LOOP -> {
                return theater.tickHearth(level, villager, village, season, INTERVAL_TICKS);
            }
            case MEAL_DISPLAY -> theater.tickDisplay(level, villager, village, INTERVAL_TICKS);
            // GO_MEET, REST, IDLE: hand the villager back to vanilla scheduling.
            default -> theater.release(villager);
        }
        return false;
    }

    /**
     * Clean interruption on chunk-unload and death: drop the tracking entry and
     * release the stance so a saved/removed Butcher never keeps a held item.
     */
    @SubscribeEvent
    public static void onEntityLeave(EntityLeaveLevelEvent event) {
        if (event.getEntity() instanceof Villager villager) {
            ButcherTheater theater = ACTIVE.remove(villager.getUUID());
            if (theater != null) {
                theater.release(villager);
            }
        }
    }

    private static boolean hasNearbyPlayer(ServerLevel level, Village village) {
        BlockPos c = village.center();
        return level.hasNearbyAlivePlayer(c.getX() + 0.5, c.getY() + 0.5, c.getZ() + 0.5, WAKE_RADIUS);
    }
}
