package com.newhaven.hearthfolk.role.shepherd;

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
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Drives the Shepherd's live flock beats (spec §5.2, behaviors §3.4) on the same
 * throttled, mixin-free {@code ServerTickEvent.Post} pattern as the Farmer's
 * {@link com.newhaven.hearthfolk.role.farmer.TheaterDriver}, but with real
 * entity effects: for each village inside the §3.6 hibernation bubble it surveys
 * the flock, evaluates the pure {@link ShepherdPlan}, and runs the corresponding
 * {@link ShepherdWork} effect — shearing a ready sheep, breeding a pair under the
 * cap, or depositing banked wool. Villages with no audience never enter the loop
 * (their days resolve abstractly through the ledger), so this stays cheap.
 *
 * <p>The pen predicate is cached per villager and revalidated daily (behaviors
 * §1b, the fishing-spot pattern): the fence flood-fill runs at most once per
 * shepherd per day, while the animal scan (cheap, leash-bounded) runs each beat.
 * Shearing and breeding carry short cooldowns so a whole flock isn't processed in
 * one tick; the vanilla shear-regrow and post-breed age cooldowns set the real
 * cadence on top.
 */
@EventBusSubscriber(modid = HearthfolkMod.MOD_ID)
public final class ShepherdDriver {

    /** Evaluate every second (20 ticks) — matches the Farmer driver's cadence. */
    static final int INTERVAL_TICKS = 20;
    /** §3.6 hibernation bubble: custom behavior only runs this near a player. */
    static final int WAKE_RADIUS = 128;
    /** Flock leash radius when no fence pen is detected (behaviors §3.4 fallback). */
    static final int LEASH_RADIUS = 16;
    /** Minimum ticks between shears — one sheep per ~600 ticks (behaviors §3.4). */
    static final int SHEAR_COOLDOWN = 600;
    /** Minimum ticks between breed attempts (natural age cooldown gates the rest). */
    static final int BREED_COOLDOWN = 200;

    /** Per-shepherd cached pen box + beat cooldowns, keyed by villager UUID. */
    private static final Map<UUID, State> STATE = new HashMap<>();

    private ShepherdDriver() {}

    private static final class State {
        long penDay = Long.MIN_VALUE;
        Optional<AABB> pen = Optional.empty();
        long lastShear = Long.MIN_VALUE;
        long lastBreed = Long.MIN_VALUE;
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (server.getTickCount() % INTERVAL_TICKS != 0) {
            return;
        }
        for (ServerLevel level : server.getAllLevels()) {
            tickLevel(server, level);
        }
    }

    private static void tickLevel(MinecraftServer server, ServerLevel level) {
        VillageRegistry registry = VillageRegistry.get(level);
        if (registry.count() == 0) {
            return;
        }
        long currentDay = level.getDayTime() / DayClock.TICKS_PER_DAY;
        boolean dirty = false;
        for (Village village : registry.all()) {
            BlockPos c = village.center();
            if (!level.hasNearbyAlivePlayer(c.getX() + 0.5, c.getY() + 0.5, c.getZ() + 0.5, WAKE_RADIUS)) {
                continue; // hibernating — the ledger resolves this village abstractly
            }
            Season season = SeasonBridge.current(level);
            AABB leash = new AABB(village.center()).inflate(village.radius());
            for (Villager villager : level.getEntitiesOfClass(Villager.class, leash)) {
                if (!villager.getData(HearthfolkAttachments.ROLE_STATE)
                        .isInstalled(RoleInstaller.SHEPHERD, RoleInstaller.SHEPHERD_VERSION)) {
                    continue;
                }
                dirty |= tickShepherd(server, level, village, villager, season, currentDay);
            }
        }
        if (dirty) {
            registry.setDirty();
        }
    }

    private static boolean tickShepherd(MinecraftServer server, ServerLevel level, Village village,
                                        Villager villager, Season season, long currentDay) {
        State state = STATE.computeIfAbsent(villager.getUUID(), k -> new State());
        BlockPos jobSite = jobSiteOf(villager);

        // Pen predicate: detect once, cache, revalidate daily (behaviors §1b).
        if (state.penDay != currentDay) {
            state.pen = FlockSurvey.detectPen(level, jobSite, FlockSurvey.PEN_MAX_RADIUS);
            state.penDay = currentDay;
        }
        FlockSurvey.Flock flock = FlockSurvey.scan(level, jobSite, LEASH_RADIUS, state.pen);

        ShepherdPlan.Action action = ShepherdPlan.next(
                ShepherdWork.snapshot(villager, level, season, flock));
        long now = server.getTickCount();
        boolean dirty = false;
        switch (action) {
            case SHEAR_FLOCK -> {
                setHeld(villager, Items.SHEARS.getDefaultInstance());
                // Autumn is the shearing rush (§5.2.3): halve the cooldown so the
                // flock is worked down faster before winter.
                int shearGap = season == Season.AUTUMN ? SHEAR_COOLDOWN / 2 : SHEAR_COOLDOWN;
                if (now - state.lastShear >= shearGap
                        && ShepherdWork.shearNearest(villager, flock, level) > 0) {
                    state.lastShear = now;
                }
            }
            case TEND_FLOCK -> {
                setHeld(villager, Items.WHEAT.getDefaultInstance());
                // Spring is breeding priority (§5.2.3): halve the attempt cadence.
                int breedGap = season == Season.SPRING ? BREED_COOLDOWN / 2 : BREED_COOLDOWN;
                if (now - state.lastBreed >= breedGap) {
                    state.lastBreed = now;
                    dirty = ShepherdWork.tryBreed(villager, village, flock, level, season,
                            ShepherdBreeding.DEFAULT_CAP);
                }
            }
            case DEPOSIT -> {
                setHeld(villager, Items.WHITE_WOOL.getDefaultInstance());
                dirty = ShepherdWork.deposit(villager, village) > 0;
            }
            default -> setHeld(villager, ItemStack.EMPTY); // commute / meet / rest / idle
        }
        return dirty;
    }

    /** The villager's claimed job-site block if known, else its current position. */
    private static BlockPos jobSiteOf(Villager villager) {
        return villager.getBrain().getMemory(MemoryModuleType.JOB_SITE)
                .map(GlobalPos::pos)
                .orElse(villager.blockPosition());
    }

    /** Light equipment theater — narrates the beat; never dropped on death. */
    private static void setHeld(Villager villager, ItemStack stack) {
        if (!ItemStack.matches(villager.getItemBySlot(EquipmentSlot.MAINHAND), stack)) {
            villager.setItemSlot(EquipmentSlot.MAINHAND, stack);
            villager.setDropChance(EquipmentSlot.MAINHAND, 0.0F);
        }
    }
}
