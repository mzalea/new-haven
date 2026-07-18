package com.newhaven.hearthfolk.role.fisher;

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
 * Drives the Fisher's WORK theater (spec §4.2.2) on a throttled server tick,
 * mixin-free and without touching {@code makeBrain} — the same pattern as the
 * Farmer's {@link com.newhaven.hearthfolk.role.farmer.TheaterDriver}, but the
 * Fisher earns its own driver because the beat is a stateful stagecraft loop
 * (walk → cast → catch → reveal) rather than a single deposit effect.
 *
 * <p>Per Fisher it snapshots the world, asks the pure {@link FishPlan} what to
 * do, and executes: {@code SEEK_SPOT} runs {@link LocateFishingSpot} at most
 * once a day; {@code FISH} advances the {@link FisherGoFish} stagecraft;
 * {@code DEPOSIT_CATCH} banks the catch via {@link FishWork}; every other action
 * releases the fishing stance so the held rod returns to an empty hand.
 *
 * <p>The village-level economy reconcile (survey, wake, day-roll) stays in the
 * shared {@code TheaterDriver}; deposits made here feed the awake-day ledger
 * honestly through {@link Village#depositToStores} exactly like the Farmer's.
 */
@EventBusSubscriber(modid = HearthfolkMod.MOD_ID)
public final class FisherDriver {

    /** Stagecraft cadence — fine enough for a lively particle/sound loop. */
    static final int INTERVAL_TICKS = 4;
    /** §3.6 hibernation bubble: custom behavior only runs this near a player. */
    static final int WAKE_RADIUS = 128;

    /** One stagecraft state machine per live Fisher, keyed by UUID. */
    private static final Map<UUID, FisherGoFish> ACTIVE = new HashMap<>();

    private FisherDriver() {}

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
        boolean raining = level.isRaining();
        boolean dirty = false;
        for (Village village : registry.all()) {
            if (!hasNearbyPlayer(level, village)) {
                continue; // hibernating: no audience, no theater (§3.6)
            }
            Season season = SeasonBridge.current(level);
            AABB leash = new AABB(village.center()).inflate(village.radius());
            for (Villager villager : level.getEntitiesOfClass(Villager.class, leash)) {
                if (!villager.getData(HearthfolkAttachments.ROLE_STATE)
                        .isInstalled(RoleInstaller.FISHER, RoleInstaller.FISHER_VERSION)) {
                    continue;
                }
                dirty |= tickFisher(level, village, villager, season, currentDay, raining);
            }
        }
        if (dirty) {
            registry.setDirty();
        }
    }

    private static boolean tickFisher(ServerLevel level, Village village, Villager villager,
                                      Season season, long currentDay, boolean raining) {
        FisherGoFish state = ACTIVE.computeIfAbsent(villager.getUUID(), u -> new FisherGoFish());
        FishSnapshot snapshot = new FishSnapshot(season, DayClock.bandAt(level.getDayTime()),
                FishWork.carriedCatch(villager), FishWork.DEPOSIT_THRESHOLD,
                state.hasSpot(currentDay), level.isThundering());

        switch (FishPlan.next(snapshot)) {
            case SEEK_SPOT -> {
                // One-shot per day: only scan if we haven't already looked today.
                if (!state.hasSpot(currentDay)) {
                    state.rememberSpot(LocateFishingSpot.find(level, village), currentDay);
                }
            }
            case FISH -> {
                if (state.hasSpot(currentDay)) {
                    return state.tick(level, villager, raining, INTERVAL_TICKS);
                }
                state.release(villager); // no spot: degrade cleanly, catch honestly zero
            }
            case DEPOSIT_CATCH -> {
                state.release(villager);
                return FishWork.deposit(villager, village) > 0;
            }
            // GO_MEET, REST, IDLE: hand the villager back to vanilla scheduling.
            default -> state.release(villager);
        }
        return false;
    }

    /**
     * Clean interruption on chunk-unload and death (spec §4.2.2): drop the
     * tracking entry and release the stance so a saved/removed Fisher never
     * keeps an orphaned rod in hand.
     */
    @SubscribeEvent
    public static void onEntityLeave(EntityLeaveLevelEvent event) {
        if (event.getEntity() instanceof Villager villager) {
            FisherGoFish state = ACTIVE.remove(villager.getUUID());
            if (state != null) {
                state.release(villager);
            }
        }
    }

    private static boolean hasNearbyPlayer(ServerLevel level, Village village) {
        BlockPos c = village.center();
        return level.hasNearbyAlivePlayer(c.getX() + 0.5, c.getY() + 0.5, c.getZ() + 0.5, WAKE_RADIUS);
    }
}
