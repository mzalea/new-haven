package com.newhaven.hearthfolk.role.herbalist;

import com.newhaven.hearthfolk.economy.Season;
import com.newhaven.hearthfolk.shop.StoreItems;
import com.newhaven.hearthfolk.village.Village;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/**
 * The Herbalist's stagecraft (spec §5.3, behaviors note §3.6): a per-Herbalist
 * state machine the {@link HerbalistDriver} owns, mirror of the Butcher's
 * {@code ButcherTheater}. Two beats:
 *
 * <ul>
 *   <li><b>BerryRound</b> (dawn) — a perimeter walk over up to {@value #MAX_STOPS}
 *       stops resolved once per day from real flora (§1b daily revalidation).
 *       Ripe sweet-berry bushes (age ≥ {@value HerbalistFlora#PICKABLE_AGE}) and
 *       berrying cave vines are swung at, poof {@code happy_villager}, and their
 *       berries picked for real (the bush drops to age 1, the vine's {@code
 *       BERRIES} flips false — both honest and regrowing); flower stops are pure
 *       flavor — walk and poof, nothing taken, the world is never stripped. No
 *       stops → the round never starts (production honestly zero).</li>
 *   <li><b>BrewLoop</b> (morning + afternoon) — stand at the claimed
 *       brewing-stand POI: {@code bubble} always, an occasional {@code witch}
 *       wisp, the brewing-stand brew sound every ~{@value #BREW_SOUND_INTERVAL}
 *       ticks; the hand holds a glass bottle and swaps to the brewed potion once
 *       the first batch lands (the "late in the band" reveal). Each
 *       ~{@value #BREW_CYCLE} ticks one {@link HerbalistWork#brewOne} credits a
 *       brew to the stores, up to the flora-gated day cap. Zero flora → stand
 *       and stir, credit nothing (§3.6). No claimed stand → no brew theater and
 *       no production (the generic job-site beat fallback is the ambient tier's,
 *       future unification noted in STATUS).</li>
 * </ul>
 *
 * <p>State lives here, not in the brain (mixin-free); {@link #release} restores
 * an empty hand on every non-theater action, chunk-unload, and death so no
 * equipment is ever orphaned.
 */
public final class HerbalistTheater {

    private static final double AT_TARGET_SQ = 2.25;
    private static final double WALK_SPEED = 0.5;
    private static final double AT_STAND_SQ = 6.25;

    /** Perimeter stops per round (behaviors note §3.6: 3–5). */
    static final int MAX_STOPS = 5;
    static final int BREW_SOUND_INTERVAL = 200;
    static final int BREW_CYCLE = 300;
    static final int WITCH_INTERVAL = 90;

    /** What a round stop is, and how (if at all) it is picked. */
    private enum Kind { BUSH, VINE, FLOWER }

    /** One round stop: a flora block and its kind. */
    private record Stop(BlockPos pos, Kind kind) {
        boolean pickable() {
            return kind != Kind.FLOWER;
        }
    }

    // --- day state -----------------------------------------------------------
    private long day = Long.MIN_VALUE;
    private int brewedToday;
    private boolean roundDone;
    private int floraToday = -1; // -1 = not yet surveyed this day

    // --- berry round ---------------------------------------------------------
    private List<Stop> roundStops;
    private boolean roundResolved;
    private int stopIndex;

    // --- brew loop -----------------------------------------------------------
    private int brewTimer;
    private int soundTimer;
    private int witchTimer;
    private String lastBrewId;
    private boolean handDressed;

    /** Reset the per-day flags/counters when the world day rolls (§1b). */
    public void rollDay(long currentDay) {
        if (currentDay != day) {
            day = currentDay;
            brewedToday = 0;
            roundDone = false;
            floraToday = -1;
            roundStops = null;
            roundResolved = false;
            stopIndex = 0;
        }
    }

    public boolean roundDone() {
        return roundDone;
    }

    public int brewedToday() {
        return brewedToday;
    }

    /** The brew most recently produced by this stand, if any. */
    public Optional<String> lastBrew() {
        return Optional.ofNullable(lastBrewId);
    }

    // --- BerryRound (dawn) ---------------------------------------------------

    /**
     * True while the dawn round has at least one stop today (resolved once per
     * day, §1b). False → the plan idles the dawn band, gather production is
     * honestly zero.
     */
    public boolean hasBerryTargets(ServerLevel level, Village village) {
        resolveRound(level, village);
        return !roundStops.isEmpty();
    }

    private void resolveRound(ServerLevel level, Village village) {
        if (!roundResolved) {
            HerbalistFlora.FloraScan scan = HerbalistFlora.scan(level, village, MAX_STOPS);
            List<Stop> stops = new ArrayList<>();
            for (BlockPos bush : scan.pickableBushes()) {
                stops.add(new Stop(bush, Kind.BUSH));
            }
            for (BlockPos vine : scan.pickableVines()) {
                stops.add(new Stop(vine, Kind.VINE));
            }
            for (BlockPos flower : scan.flowerStops()) {
                stops.add(new Stop(flower, Kind.FLOWER));
            }
            roundStops = stops;
            roundResolved = true;
        }
    }

    /**
     * Walk the round stops in order; at each, swing and poof, and pick a ripe
     * bush for real (crediting berries). Advances to the next stop on arrival;
     * marks the round done past the last stop.
     */
    public boolean tickBerryRound(ServerLevel level, Villager herbalist, Village village,
                                  int elapsedTicks) {
        resolveRound(level, village);
        if (stopIndex >= roundStops.size()) {
            roundDone = true;
            release(herbalist);
            return false;
        }
        Stop stop = roundStops.get(stopIndex);
        Vec3 center = Vec3.atBottomCenterOf(stop.pos());
        herbalist.getLookControl().setLookAt(center.x, stop.pos().getY() + 0.5, center.z);
        if (herbalist.distanceToSqr(center) > AT_TARGET_SQ) {
            herbalist.getNavigation().moveTo(center.x, center.y, center.z, WALK_SPEED);
            return false;
        }
        herbalist.getNavigation().stop();
        herbalist.swing(InteractionHand.MAIN_HAND);
        level.sendParticles(ParticleTypes.HAPPY_VILLAGER,
                stop.pos().getX() + 0.5, stop.pos().getY() + 0.7, stop.pos().getZ() + 0.5,
                5, 0.3, 0.3, 0.3, 0.0);
        boolean picked = switch (stop.kind()) {
            case BUSH -> {
                if (HerbalistFlora.pickBush(level, stop.pos())) {
                    HerbalistWork.depositBerries(village); // bush really dropped to age 1
                    yield true;
                }
                yield false;
            }
            case VINE -> {
                if (HerbalistFlora.pickVine(level, stop.pos())) {
                    HerbalistWork.depositGlowBerries(village); // BERRIES flipped false, vine intact
                    yield true;
                }
                yield false;
            }
            case FLOWER -> false; // pure flavor — walk and poof, nothing taken
        };
        stopIndex++;
        if (stopIndex >= roundStops.size()) {
            roundDone = true;
            release(herbalist);
        }
        return picked;
    }

    /** Round stops resolved for the day (test window; empty before resolution). */
    public int roundStopCountForTest() {
        return roundStops == null ? 0 : roundStops.size();
    }

    // --- BrewLoop (morning + afternoon) --------------------------------------

    /**
     * One brew-theater slice of {@code elapsedTicks}. Returns true when a brew
     * actually credited (the driver marks the registry dirty). No claimed stand
     * → release and no production.
     */
    public boolean tickBrew(ServerLevel level, Villager herbalist, Village village,
                            Season season, int elapsedTicks) {
        Optional<BlockPos> site = jobSite(level, herbalist);
        if (site.isEmpty()) {
            release(herbalist);
            return false;
        }
        BlockPos stand = site.get();
        herbalist.getLookControl().setLookAt(
                stand.getX() + 0.5, stand.getY() + 0.5, stand.getZ() + 0.5);
        if (herbalist.distanceToSqr(Vec3.atCenterOf(stand)) > AT_STAND_SQ) {
            Vec3 standAt = Vec3.atBottomCenterOf(stand);
            herbalist.getNavigation().moveTo(standAt.x, standAt.y, standAt.z, WALK_SPEED);
            return false;
        }
        herbalist.getNavigation().stop();

        if (floraToday < 0) {
            floraToday = HerbalistFlora.surveyCapacity(level, village); // once per day (§3.5)
        }
        dressHand(herbalist);
        emitBrewAmbience(level, stand, elapsedTicks);

        brewTimer -= elapsedTicks;
        if (brewTimer <= 0) {
            brewTimer = BREW_CYCLE;
            if (brewedToday < HerbalistBrew.brewCapacity(floraToday, season)) {
                lastBrewId = HerbalistWork.brewOne(village, brewedToday);
                brewedToday++;
                return true;
            }
        }
        return false;
    }

    private void emitBrewAmbience(ServerLevel level, BlockPos stand, int elapsedTicks) {
        level.sendParticles(ParticleTypes.BUBBLE,
                stand.getX() + 0.5, stand.getY() + 1.0, stand.getZ() + 0.5,
                3, 0.2, 0.1, 0.2, 0.0);
        witchTimer -= elapsedTicks;
        if (witchTimer <= 0) {
            witchTimer = WITCH_INTERVAL;
            level.sendParticles(ParticleTypes.WITCH,
                    stand.getX() + 0.5, stand.getY() + 1.1, stand.getZ() + 0.5,
                    2, 0.2, 0.2, 0.2, 0.0);
        }
        soundTimer -= elapsedTicks;
        if (soundTimer <= 0) {
            soundTimer = BREW_SOUND_INTERVAL;
            level.playSound(null, stand, SoundEvents.BREWING_STAND_BREW,
                    SoundSource.NEUTRAL, 0.5f, 1.0f);
        }
    }

    /**
     * Held-item honesty: a glass bottle while brewing, swapped to the potion
     * actually produced once the first batch of the day lands (the reveal late
     * in the band). Potions carry their brew via {@link StoreItems}.
     */
    private void dressHand(Villager herbalist) {
        ItemStack held = brewedToday > 0 && lastBrewId != null
                ? StoreItems.toStack(lastBrewId, 1)
                : new ItemStack(Items.GLASS_BOTTLE);
        if (held.isEmpty()) {
            held = new ItemStack(Items.GLASS_BOTTLE);
        }
        herbalist.setItemSlot(EquipmentSlot.MAINHAND, held);
        handDressed = true;
    }

    // --- shared --------------------------------------------------------------

    /** Release the theater stance cleanly. Idempotent — safe on MEET, REST, unload, death. */
    public void release(Villager herbalist) {
        herbalist.getNavigation().stop();
        if (handDressed) {
            herbalist.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
            handDressed = false;
        }
    }

    /** The claimed brewing-stand POI via the vanilla {@code JOB_SITE} memory — zero scanning. */
    public static Optional<BlockPos> jobSite(ServerLevel level, Villager herbalist) {
        return herbalist.getBrain().getMemory(MemoryModuleType.JOB_SITE)
                .filter(gp -> gp.dimension().equals(level.dimension()))
                .map(gp -> gp.pos());
    }
}
