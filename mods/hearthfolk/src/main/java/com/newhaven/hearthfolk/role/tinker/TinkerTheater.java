package com.newhaven.hearthfolk.role.tinker;

import com.newhaven.hearthfolk.economy.Season;
import com.newhaven.hearthfolk.role.StockTable;
import com.newhaven.hearthfolk.role.StockTables;
import com.newhaven.hearthfolk.role.ambient.JobSiteBeat;
import com.newhaven.hearthfolk.village.DayClock;
import com.newhaven.hearthfolk.village.Village;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The Tinker's role-specific overlay (spec §5.4.2, behaviors note §3.7) that
 * rides on top of the generic {@link JobSiteBeat} clang: the shared beat swings,
 * throws {@code crit} sparks, and rings {@code block.anvil.use} on its interval;
 * this per-Tinker state machine layers the three things that are the smith's own
 * — the rotating {@code ToolDisplay}, the rare heavy {@code block.anvil.land}
 * strike, and the daily-capped forge production ({@link TinkerForge}). Reusing
 * the job-site behavior rather than re-implementing a parallel one is the roster
 * doctrine: least code wins.
 *
 * <p>State lives here, not in the brain (mixin-free), and its "working now"
 * predicate is exactly {@link JobSiteBeat}'s — same work bands, same winter
 * fireside drop, same claimed-POI and at-POI gates — so the display, strike, and
 * forge start and stop in lockstep with the clang. No claimed smithing POI → no
 * overlay and no forging, the environment contract's clean skip (§1b);
 * {@link #release} restores an empty hand on every non-work tick, chunk-unload,
 * and death so a tool is never orphaned in a saved Tinker's hand.
 */
public final class TinkerTheater {

    /** Rotate the tool "being worked" through this list (behaviors note §3.7). */
    private static final String[] DISPLAY_TOOLS = {
        "minecraft:iron_pickaxe", "minecraft:iron_axe", "minecraft:iron_shovel", "minecraft:shears"};

    /** Ticks a single tool stays in the hand before the next rotates in. */
    static final int DISPLAY_CYCLE = 1200;
    /** Ticks between forge deposits — one tool batch per cycle, up to the daily cap. */
    static final int FORGE_CYCLE = 400;
    /** Base ticks between the rare heavy {@code anvil.land} strike (jittered up). */
    static final int LAND_INTERVAL = 640;

    // --- day state -----------------------------------------------------------
    private long day = Long.MIN_VALUE;
    private int forgedToday;

    // --- beat state ----------------------------------------------------------
    private int displayTimer;
    private int displayIndex = -1;
    private int forgeTimer;
    private int landTimer = LAND_INTERVAL;
    private String dressedId;

    /** Reset the per-day forge count when the world day rolls (daily revalidation, §1b). */
    public void rollDay(long currentDay) {
        if (currentDay != day) {
            day = currentDay;
            forgedToday = 0;
        }
    }

    public int forgedToday() {
        return forgedToday;
    }

    /**
     * Run one sampled overlay window of {@code elapsed} ticks, called right after
     * {@link JobSiteBeat#tick}. Returns true when a forge deposit actually landed
     * (the driver marks the village registry dirty). Off-band, in winter fireside,
     * with no claimed POI, or while still commuting → the hand is released and
     * nothing forges, matching the clang's own gates.
     */
    public boolean overlay(ServerLevel level, Villager tinker, Village village,
                           DayClock.Band band, Season season, int elapsed) {
        boolean fireside = season == Season.WINTER && JobSiteBeat.isWinterFiresideBand(band);
        if (!JobSiteBeat.isWorkBand(band) || fireside) {
            release(tinker);
            return false;
        }
        Optional<BlockPos> site = jobSite(level, tinker);
        if (site.isEmpty()) {
            release(tinker); // no claimed smithing POI — clean skip (§1b)
            return false;
        }
        BlockPos poi = site.get();
        if (tinker.blockPosition().distSqr(poi) > JobSiteBeat.AT_POI_RANGE_SQ) {
            return false; // still commuting — JobSiteBeat keeps the look, no craft yet
        }

        rotateDisplay(tinker, elapsed);
        rareStrike(level, tinker, poi, elapsed);
        return forge(village, elapsed);
    }

    // --- ToolDisplay ---------------------------------------------------------

    private void rotateDisplay(Villager tinker, int elapsed) {
        displayTimer -= elapsed;
        if (displayTimer <= 0 || displayIndex < 0) {
            displayTimer = DISPLAY_CYCLE;
            displayIndex = (displayIndex + 1) % DISPLAY_TOOLS.length;
        }
        setHand(tinker, DISPLAY_TOOLS[displayIndex]);
    }

    // --- rare anvil.land strike ---------------------------------------------

    private void rareStrike(ServerLevel level, Villager tinker, BlockPos poi, int elapsed) {
        landTimer -= elapsed;
        if (landTimer <= 0) {
            // Jitter so two smiths' heavy strikes never ring in phase (behaviors §6).
            landTimer = LAND_INTERVAL + level.random.nextInt(LAND_INTERVAL / 2 + 1);
            level.playSound(null, poi.getX() + 0.5, poi.getY() + 0.5, poi.getZ() + 0.5,
                    SoundEvents.ANVIL_LAND, SoundSource.NEUTRAL, 0.6f, 0.9f);
        }
    }

    // --- forge production ----------------------------------------------------

    private boolean forge(Village village, int elapsed) {
        if (village == null) {
            return false;
        }
        forgeTimer -= elapsed;
        if (forgeTimer > 0) {
            return false;
        }
        forgeTimer = FORGE_CYCLE;
        StockTable sells = StockTables.sells("tinker");
        if (TinkerForge.forgeOne(village, sells, forgedToday).isPresent()) {
            forgedToday++;
            return true;
        }
        return false;
    }

    // --- shared --------------------------------------------------------------

    /** Restore an empty hand (clean interruption). Idempotent — safe every tick. */
    public void release(Villager tinker) {
        if (dressedId != null) {
            tinker.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
            dressedId = null;
        }
        displayIndex = -1; // re-show the first tool when work resumes
    }

    private void setHand(Villager tinker, String itemId) {
        if (itemId.equals(dressedId)) {
            return; // already holding it — no redundant equipment sync
        }
        ResourceLocation rl = ResourceLocation.tryParse(itemId);
        Item item = rl == null ? Items.AIR : BuiltInRegistries.ITEM.get(rl);
        if (item == Items.AIR) {
            return;
        }
        tinker.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(item));
        dressedId = itemId;
    }

    /** The claimed smithing POI via the vanilla {@code JOB_SITE} memory — zero scanning. */
    static Optional<BlockPos> jobSite(ServerLevel level, Villager tinker) {
        return tinker.getBrain().getMemory(MemoryModuleType.JOB_SITE)
                .filter(gp -> gp.dimension().equals(level.dimension()))
                .map(GlobalPos::pos);
    }
}
