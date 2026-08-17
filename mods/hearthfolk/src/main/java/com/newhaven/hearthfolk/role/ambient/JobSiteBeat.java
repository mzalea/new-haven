package com.newhaven.hearthfolk.role.ambient;

import com.newhaven.hearthfolk.economy.Season;
import com.newhaven.hearthfolk.village.DayClock;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The generic job-site ambient beat (behaviors note §2, spec §5.7): the single
 * behavior that makes every professioned villager without a working role visibly
 * work — the cheapest whole-village win before launch. Pure theater, no economy
 * anywhere in this tier (roster ruling 2026-07-10).
 *
 * <p>Runs in the same WORK slot {@code FarmWork} occupies and by the same
 * mixin-free means: {@link AmbientDriver} samples it on a throttled server tick
 * while a player is watching. Vanilla villager AI already commutes the villager
 * to its claimed {@code JOB_SITE} POI during work; this beat overlays the visible
 * craft on top — face the block, swing every 60–100 ticks, a data-row particle
 * every 2–3 swings, the data-row positional sound on its interval with
 * per-villager ±25% jitter, and the row's held item carried through the band.
 * At dusk it simply stops (the hand is cleared) and vanilla MEET takes over.
 *
 * <p>Environment contract (§1b): the only world feature this assumes is the
 * {@code JOB_SITE} POI the profession already guarantees. No POI yet (not claimed)
 * → the beat cleanly skips and the villager still commutes/MEETs/RESTs on vanilla
 * AI. Sitting is cut from the MVP (ruling §3): every beat is a standing beat.
 */
public final class JobSiteBeat {

    /** Emit particles/sound only once the villager is actually at its POI. */
    public static final int AT_POI_RANGE_SQ = 6 * 6;

    private JobSiteBeat() {}

    /** The daytime bands the ambient beat plays in (behaviors note §1 table). */
    public static boolean isWorkBand(DayClock.Band band) {
        return band == DayClock.Band.MORNING
                || band == DayClock.Band.MIDDAY
                || band == DayClock.Band.AFTERNOON;
    }

    /**
     * The one work band winter replaces with the shared fireside idle (behaviors
     * note §2/§5). Modeled here rather than as a datapack {@code SeasonOverride}
     * row (that system isn't built) — winter simply drops this band's swings so
     * the villager idles by vanilla, no error.
     */
    public static boolean isWinterFiresideBand(DayClock.Band band) {
        return band == DayClock.Band.AFTERNOON;
    }

    /**
     * Run one sampled window of the beat. {@code fromTick} is the previous scan's
     * game time and {@code toTick} is now, so a throttled driver never misses a
     * swing or sound boundary that fell between samples.
     */
    public static void tick(Villager villager, ServerLevel level, AmbientBeatRow row,
                            long fromTick, long toTick, DayClock.Band band, Season season) {
        boolean fireside = season == Season.WINTER && isWinterFiresideBand(band);
        if (!isWorkBand(band) || fireside) {
            clearHeld(villager, row); // dusk/night/fireside — hand back to vanilla
            return;
        }

        Optional<BlockPos> jobSite = villager.getBrain().getMemory(MemoryModuleType.JOB_SITE)
                .map(GlobalPos::pos);
        if (jobSite.isEmpty()) {
            return; // no claimed POI yet — clean skip, vanilla still runs (§1b)
        }
        BlockPos poi = jobSite.get();

        // Held-item honesty for the whole band, commute included.
        setHeld(villager, row);
        villager.getLookControl().setLookAt(poi.getX() + 0.5, poi.getY() + 0.5, poi.getZ() + 0.5);

        if (villager.blockPosition().distSqr(poi) > AT_POI_RANGE_SQ) {
            return; // still walking over — no craft particles from across the village
        }

        BeatSchedule schedule = new BeatSchedule(seedFor(villager), row.soundIntervalTicks());
        if (schedule.swingDue(fromTick, toTick)) {
            villager.swing(InteractionHand.MAIN_HAND);
            if (schedule.particleOnSwingAt(toTick)) {
                spawnParticle(level, row.particle(), poi);
            }
        }
        if (schedule.soundDue(fromTick, toTick)) {
            playSound(level, row.sound(), poi);
        }
    }

    // --- equipment ---------------------------------------------------------

    private static void setHeld(Villager villager, AmbientBeatRow row) {
        if (row.heldItem().isEmpty()) {
            clearHeld(villager, row);
            return;
        }
        Item item = itemOf(row.heldItem().get());
        if (item == Items.AIR) {
            return;
        }
        ItemStack held = villager.getItemBySlot(EquipmentSlot.MAINHAND);
        if (!held.is(item)) {
            villager.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(item));
        }
    }

    /** Clear the hand, but only the item this beat put there (never vanilla's). */
    private static void clearHeld(Villager villager, AmbientBeatRow row) {
        if (row.heldItem().isEmpty()) {
            return;
        }
        Item item = itemOf(row.heldItem().get());
        if (item != Items.AIR && villager.getItemBySlot(EquipmentSlot.MAINHAND).is(item)) {
            villager.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        }
    }

    // --- resolution + emission --------------------------------------------

    private static void spawnParticle(ServerLevel level, String particleId, BlockPos poi) {
        ResourceLocation id = ResourceLocation.tryParse(particleId);
        if (id == null) {
            return;
        }
        var type = BuiltInRegistries.PARTICLE_TYPE.get(id);
        if (type instanceof ParticleOptions options) {
            level.sendParticles(options,
                    poi.getX() + 0.5, poi.getY() + 1.0, poi.getZ() + 0.5,
                    3, 0.2, 0.2, 0.2, 0.0);
        }
    }

    private static void playSound(ServerLevel level, String soundId, BlockPos poi) {
        ResourceLocation id = ResourceLocation.tryParse(soundId);
        if (id == null) {
            return;
        }
        SoundEvent sound = BuiltInRegistries.SOUND_EVENT.get(id);
        if (sound != null) {
            level.playSound(null, poi.getX() + 0.5, poi.getY() + 0.5, poi.getZ() + 0.5,
                    sound, SoundSource.NEUTRAL, 0.7f, 1.0f);
        }
    }

    private static Item itemOf(String itemId) {
        ResourceLocation id = ResourceLocation.tryParse(itemId);
        return id == null ? Items.AIR : BuiltInRegistries.ITEM.get(id);
    }

    /** Stable per-villager seed so two smiths never phase-lock (behaviors note §6). */
    private static long seedFor(Villager villager) {
        return villager.getUUID().getLeastSignificantBits()
                ^ villager.getUUID().getMostSignificantBits();
    }
}
