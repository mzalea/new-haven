package com.newhaven.hearthfolk.role.butcher;

import com.newhaven.hearthfolk.HearthfolkAttachments;
import com.newhaven.hearthfolk.economy.Season;
import com.newhaven.hearthfolk.role.RoleInstaller;
import com.newhaven.hearthfolk.role.StockTables;
import com.newhaven.hearthfolk.role.fisher.FishingSpot;
import com.newhaven.hearthfolk.role.fisher.LocateFishingSpot;
import com.newhaven.hearthfolk.village.Village;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/**
 * The Butcher's stagecraft (spec §5.1.2, behaviors note §3.3): a per-Butcher
 * state machine the {@link ButcherDriver} owns, mirror of the Fisher's
 * {@code FisherGoFish}. Three beats:
 *
 * <ul>
 *   <li><b>MarketWalk</b> (dawn) — walk to the Fisher's real {@code FISHING_SPOT}
 *       (fall back to the Fisher himself with no spot) or the Farmer (alternate
 *       days when both exist), stand, one swing, done. Pure flavor in v1;
 *       becomes barter theater when v2 barter lands. Neither role exists → the
 *       meeting point; no meeting point → the beat skips (hearth starts
 *       early).</li>
 *   <li><b>HearthLoop</b> (morning + afternoon) — stand at the claimed smoker
 *       POI: swing ~{@value #SWING_INTERVAL} ticks, cosy smoke every second
 *       swing, smoker sizzle on its own interval; the held item alternates
 *       raw-in / cooked-out on a ~{@value #HELD_CYCLE} tick cycle, picked from
 *       what the stores actually hold (honesty in the hand). Each
 *       ~{@value #COOK_CYCLE} ticks one {@link ButcherWork#cookOne} conversion
 *       fires, up to the day's cap — awake days convert exactly what this
 *       theater cycles. Empty stores → stand, no swings, no smoke (§3.3: the
 *       village visibly runs out of inputs). No claimed smoker → no hearth
 *       theater and no cooking (the generic ambient fallback row arrives with
 *       the job-site-beat lane).</li>
 *   <li><b>MealDisplay</b> (midday) — carry the most recently cooked dish to
 *       the meeting point and hold it ~{@value #DISPLAY_TICKS} ticks.
 *       Displayed, never offered. No meeting point → display beside his own
 *       smoker; no dish yet → skip.</li>
 * </ul>
 *
 * <p>State lives here, not in the brain (mixin-free); {@link #release}
 * restores an empty hand on every non-theater action, chunk-unload, and death
 * so no equipment is ever orphaned.
 */
public final class ButcherTheater {

    /** Within this squared distance of a target the Butcher has "arrived". */
    private static final double AT_TARGET_SQ = 2.25;
    private static final double WALK_SPEED = 0.5;

    static final int SWING_INTERVAL = 80;
    static final int SOUND_INTERVAL = 120;
    static final int HELD_CYCLE = 400;
    static final int COOK_CYCLE = 400;
    static final int MARKET_STAND_TICKS = 100;
    static final int DISPLAY_TICKS = 600;

    // --- day state -----------------------------------------------------------
    private long day = Long.MIN_VALUE;
    private int cookedToday;
    private boolean marketDone;
    private boolean displayDone;
    private String lastDishId;

    // --- beat state ----------------------------------------------------------
    private BlockPos marketTarget;
    private boolean marketTargetResolved;
    private int marketStandTicks = -1;
    private BlockPos displayTarget;
    private int displayTicks = -1;
    private int swingTimer;
    private int soundTimer;
    private int heldTimer;
    private int cookTimer;
    private boolean swingParticle;
    private boolean holdingCooked;
    private boolean handDressed;

    /** Reset the per-day flags/counters when the world day rolls (daily revalidation, §1b). */
    public void rollDay(long currentDay) {
        if (currentDay != day) {
            day = currentDay;
            cookedToday = 0;
            marketDone = false;
            displayDone = false;
            marketTarget = null;
            marketTargetResolved = false;
            marketStandTicks = -1;
            displayTarget = null;
            displayTicks = -1;
        }
    }

    public boolean marketWalkDone() {
        return marketDone;
    }

    /** The market-walk target actually resolved (test window; null before resolution). */
    public BlockPos marketTargetForTest() {
        return marketTarget;
    }

    public boolean displayDone() {
        return displayDone;
    }

    public int cookedToday() {
        return cookedToday;
    }

    /** The dish most recently cooked by this butcher's hearth, if any. */
    public Optional<String> lastDish() {
        return Optional.ofNullable(lastDishId);
    }

    // --- MarketWalk (dawn) ----------------------------------------------------

    /**
     * True while a market-walk destination exists for today (resolved once per
     * day, §1b daily revalidation). False → the plan starts the hearth early.
     */
    public boolean hasMarketTarget(ServerLevel level, Village village, Villager butcher) {
        if (!marketTargetResolved) {
            marketTarget = resolveMarketTarget(level, village, butcher, day).orElse(null);
            marketTargetResolved = true;
        }
        return marketTarget != null;
    }

    /**
     * Walk to the resolved target, stand {@value #MARKET_STAND_TICKS} ticks,
     * one swing, done for the day. Pure flavor — no ledger effect.
     */
    public void tickMarketWalk(Villager butcher, int elapsedTicks) {
        if (marketTarget == null) {
            marketDone = true;
            return;
        }
        Vec3 center = Vec3.atBottomCenterOf(marketTarget);
        if (marketStandTicks < 0) {
            if (butcher.distanceToSqr(center) > AT_TARGET_SQ) {
                butcher.getNavigation().moveTo(center.x, center.y, center.z, WALK_SPEED);
                return;
            }
            butcher.getNavigation().stop();
            butcher.swing(InteractionHand.MAIN_HAND);
            marketStandTicks = MARKET_STAND_TICKS;
            return;
        }
        marketStandTicks -= elapsedTicks;
        if (marketStandTicks <= 0) {
            marketDone = true;
        }
    }

    /**
     * The §3.3 fallback chain, in order: a Fisher's spot, the Farmer's fields
     * (v1: the Farmer himself) — alternating by day parity when both exist —
     * then the meeting point, then nothing. The Fisher leg walks to the real
     * {@link com.newhaven.hearthfolk.role.fisher.FishingSpot} the Fisher works
     * (located fresh, §4.2.2), falling back to the Fisher himself when no spot
     * qualifies — the environment contract: no dock/water, walk to the Fisher.
     */
    static Optional<BlockPos> resolveMarketTarget(ServerLevel level, Village village,
                                                  Villager butcher, long day) {
        Villager fisher = findRole(level, village, RoleInstaller.FISHER, butcher);
        Villager farmer = findRole(level, village, RoleInstaller.FARMER, butcher);
        Villager host = (fisher != null && farmer != null)
                ? (day % 2 == 0 ? fisher : farmer)
                : (fisher != null ? fisher : farmer);
        if (host == fisher && fisher != null) {
            return Optional.of(LocateFishingSpot.find(level, village)
                    .map(FishingSpot::stand)
                    .orElseGet(fisher::blockPosition));
        }
        if (host != null) {
            return Optional.of(host.blockPosition());
        }
        return meetingPoint(level, butcher);
    }

    private static Villager findRole(ServerLevel level, Village village,
                                     ResourceLocation role, Villager self) {
        for (Villager v : level.getEntitiesOfClass(Villager.class,
                new net.minecraft.world.phys.AABB(village.center()).inflate(village.radius()))) {
            if (v != self && v.getData(HearthfolkAttachments.ROLE_STATE)
                    .role().map(role::equals).orElse(false)) {
                return v;
            }
        }
        return null;
    }

    // --- HearthLoop (morning + afternoon) --------------------------------------

    /**
     * One hearth-theater slice of {@code elapsedTicks}. Returns true when a
     * conversion actually fired (the driver marks the registry dirty).
     */
    public boolean tickHearth(ServerLevel level, Villager butcher, Village village,
                              Season season, int elapsedTicks) {
        Optional<BlockPos> site = jobSite(level, butcher);
        if (site.isEmpty()) {
            // No claimed smoker: no hearth theater, no cooking. The generic
            // JobSiteBeat can't stand in either — it anchors on the same
            // JOB_SITE memory that is missing here (NEEDS-CAPTAIN Butcher 4).
            release(butcher);
            return false;
        }
        BlockPos smoker = site.get();
        butcher.getLookControl().setLookAt(
                smoker.getX() + 0.5, smoker.getY() + 0.5, smoker.getZ() + 0.5);
        if (butcher.distanceToSqr(Vec3.atCenterOf(smoker)) > 6.25) {
            Vec3 standAt = Vec3.atBottomCenterOf(smoker);
            butcher.getNavigation().moveTo(standAt.x, standAt.y, standAt.z, WALK_SPEED);
            return false;
        }
        butcher.getNavigation().stop();

        if (!ButcherWork.hasRawInput(village)) {
            // Empty larder: stand at the cold smoker, swings skipped (§3.3) —
            // running out of inputs is the economy being legible, not an error.
            undress(butcher);
            return false;
        }
        dressHand(level, butcher, village, elapsedTicks);

        swingTimer -= elapsedTicks;
        if (swingTimer <= 0) {
            swingTimer = SWING_INTERVAL;
            butcher.swing(InteractionHand.MAIN_HAND);
            swingParticle = !swingParticle;
            if (swingParticle) {
                level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE,
                        smoker.getX() + 0.5, smoker.getY() + 1.1, smoker.getZ() + 0.5,
                        3, 0.1, 0.05, 0.1, 0.004);
            }
        }
        soundTimer -= elapsedTicks;
        if (soundTimer <= 0) {
            // ±25% per-villager jitter so two hearths never sizzle in phase.
            soundTimer = SOUND_INTERVAL
                    + (int) ((butcher.getUUID().hashCode() % 31 + level.random.nextInt(31))
                            * SOUND_INTERVAL / 120);
            level.playSound(null, smoker, SoundEvents.SMOKER_SMOKE,
                    SoundSource.NEUTRAL, 0.5f, 1.0f);
        }

        cookTimer -= elapsedTicks;
        if (cookTimer <= 0) {
            cookTimer = COOK_CYCLE;
            if (cookedToday < ButcherCook.dailyCap(ButcherCook.COOK_CAP, season)) {
                Optional<ButcherCook.Conversion> cooked = ButcherWork.cookOne(village);
                if (cooked.isPresent()) {
                    cookedToday++;
                    lastDishId = cooked.get().dishId();
                    return true;
                }
            }
        }
        return false;
    }

    // --- MealDisplay (midday) ---------------------------------------------------

    /** True when there is a dish to show: today's cook or dishes already in stores. */
    public boolean hasDishToDisplay(Village village) {
        return lastDishId != null || ButcherWork.hasDishInStores(village);
    }

    /**
     * Carry the latest dish to the meeting point (fallback: beside his own
     * smoker; neither → skip) and hold it for ~{@value #DISPLAY_TICKS} ticks.
     * Pull, never push — nothing is offered, nothing leaves the stores.
     */
    public void tickDisplay(ServerLevel level, Villager butcher, Village village,
                            int elapsedTicks) {
        if (displayTarget == null) {
            Optional<BlockPos> target = meetingPoint(level, butcher)
                    .or(() -> jobSite(level, butcher));
            if (target.isEmpty()) {
                displayDone = true; // nowhere to stand: skip cleanly (§1b)
                return;
            }
            displayTarget = target.get();
        }
        Vec3 center = Vec3.atBottomCenterOf(displayTarget);
        if (displayTicks < 0) {
            if (butcher.distanceToSqr(center) > AT_TARGET_SQ) {
                holdDish(level, butcher, village); // the carry narrates the walk
                butcher.getNavigation().moveTo(center.x, center.y, center.z, WALK_SPEED);
                return;
            }
            butcher.getNavigation().stop();
            displayTicks = DISPLAY_TICKS;
        }
        holdDish(level, butcher, village);
        displayTicks -= elapsedTicks;
        if (displayTicks <= 0) {
            displayDone = true;
            release(butcher);
        }
    }

    /** The display target actually chosen (test window; null before resolution). */
    public BlockPos displayTargetForTest() {
        return displayTarget;
    }

    // --- shared ------------------------------------------------------------------

    /**
     * Release the theater stance (clean interruption): stop navigating and
     * restore the empty hand. Idempotent — safe on MEET, REST, unload, death.
     */
    public void release(Villager butcher) {
        butcher.getNavigation().stop();
        undress(butcher);
    }

    private void undress(Villager butcher) {
        if (handDressed) {
            butcher.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
            handDressed = false;
        }
    }

    /**
     * Raw-in / cooked-out held-item honesty (§5.1.2): the raw phase shows a raw
     * item the stores really hold; the cooked phase shows the dish the ledger
     * just credited. Alternates on a ~{@value #HELD_CYCLE} tick cycle.
     */
    private void dressHand(ServerLevel level, Villager butcher, Village village, int elapsedTicks) {
        heldTimer -= elapsedTicks;
        if (heldTimer <= 0) {
            heldTimer = HELD_CYCLE;
            holdingCooked = !holdingCooked;
        }
        String id = holdingCooked ? displayableDish(village) : firstRawInStores(village);
        if (id == null) {
            id = holdingCooked ? firstRawInStores(village) : displayableDish(village);
        }
        setHand(level, butcher, id);
    }

    private void holdDish(ServerLevel level, Villager butcher, Village village) {
        setHand(level, butcher, displayableDish(village));
    }

    private void setHand(ServerLevel level, Villager butcher, String itemId) {
        ItemStack stack = ItemStack.EMPTY;
        if (itemId != null) {
            ResourceLocation rl = ResourceLocation.tryParse(itemId);
            Item item = rl == null ? Items.AIR : BuiltInRegistries.ITEM.get(rl);
            if (item != Items.AIR) {
                stack = new ItemStack(item);
            }
        }
        butcher.setItemSlot(EquipmentSlot.MAINHAND, stack);
        handDressed = !stack.isEmpty();
    }

    private String displayableDish(Village village) {
        if (lastDishId != null && village.stores().count(lastDishId) > 0) {
            return lastDishId;
        }
        for (var entry : StockTables.sells(RoleInstaller.BUTCHER.getPath()).entries()) {
            if (village.stores().count(entry.itemId()) > 0) {
                return entry.itemId();
            }
        }
        return lastDishId;
    }

    private static String firstRawInStores(Village village) {
        for (ButcherCook.Recipe recipe : ButcherCook.RECIPES) {
            for (String raw : recipe.rawInputs()) {
                if (village.stores().count(raw) > 0) {
                    return raw;
                }
            }
        }
        return null;
    }

    /** The claimed smoker POI via the vanilla {@code JOB_SITE} memory — zero scanning. */
    public static Optional<BlockPos> jobSite(ServerLevel level, Villager butcher) {
        return butcher.getBrain().getMemory(MemoryModuleType.JOB_SITE)
                .filter(gp -> gp.dimension().equals(level.dimension()))
                .map(gp -> gp.pos());
    }

    /** The village bell via the vanilla {@code MEETING_POINT} memory. */
    static Optional<BlockPos> meetingPoint(ServerLevel level, Villager butcher) {
        return butcher.getBrain().getMemory(MemoryModuleType.MEETING_POINT)
                .filter(gp -> gp.dimension().equals(level.dimension()))
                .map(gp -> gp.pos());
    }
}
