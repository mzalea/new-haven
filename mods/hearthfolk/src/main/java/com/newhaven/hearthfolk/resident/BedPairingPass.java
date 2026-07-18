package com.newhaven.hearthfolk.resident;

import com.newhaven.hearthfolk.village.Village;
import com.newhaven.hearthfolk.village.VillageRegistry;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.Villager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The nightly home-pairing pass (residents design §5): applies the pure
 * {@link BedPairing} plan to one village so each resident claims the free bed
 * nearest his job site. Runs census-adjacent — after {@link ResidentCensus}
 * has healed claims, so the roster and the entities' brains agree going in.
 *
 * <p>Purely behavioral, no worldgen: the free-bed pool is whatever home POIs
 * the generated layout offers, read live from the {@link PoiManager} with
 * {@link PoiManager.Occupancy#HAS_SPACE} — a bed an ambient villager has
 * ticketed is not free, so ambient claims are never evicted. Rostered beds are
 * subtracted as well, covering residents whose POI ticket has drifted.
 *
 * <p>Only loaded, living residents are re-paired: an absent or zombified
 * resident is not sleeping here tonight, and moving his claim while his brain
 * still holds the old bed would just be re-healed backwards by the next
 * census. Environment contract: no free beds, or none meaningfully closer —
 * clean skip, everyone sleeps where they already do.
 */
public final class BedPairingPass {

    private static final Logger LOGGER = LoggerFactory.getLogger(BedPairingPass.class);

    private BedPairingPass() {}

    /**
     * Run one pairing pass over a village. Returns the number of re-paired
     * residents (0 = the pairing was already a fixed point). Marks the
     * registry dirty itself when anything changed.
     */
    public static int run(ServerLevel level, Village village) {
        List<Resident> roster = village.roster().all();

        Set<BlockPos> rosteredBeds = new HashSet<>();
        for (Resident resident : roster) {
            resident.bedPos().ifPresent(rosteredBeds::add);
        }
        List<BedPairing.Pos> freeBeds = level.getPoiManager()
                .getInRange(type -> type.is(PoiTypes.HOME), village.center(),
                        village.radius(), PoiManager.Occupancy.HAS_SPACE)
                .map(poi -> poi.getPos().immutable())
                .filter(pos -> !rosteredBeds.contains(pos))
                .map(BedPairingPass::toPos)
                .toList();

        List<BedPairing.Sleeper> sleepers = new ArrayList<>();
        Map<java.util.UUID, Villager> entities = new HashMap<>();
        for (Resident resident : roster) {
            if (resident.jobSitePos().isEmpty() || resident.deceased() || resident.zombified()) {
                continue;
            }
            Entity entity = level.getEntity(resident.entityUuid());
            if (!(entity instanceof Villager villager) || !villager.isAlive()) {
                continue;
            }
            entities.put(resident.residentId(), villager);
            // A rostered bed only counts while its home POI still exists — a
            // destroyed bed makes the resident bedless, so the pass re-pairs
            // him instead of comparing distances against a phantom.
            Optional<BlockPos> ownBed = resident.bedPos().filter(pos ->
                    level.getPoiManager().exists(pos, type -> type.is(PoiTypes.HOME)));
            sleepers.add(new BedPairing.Sleeper(resident.residentId(),
                    toPos(resident.jobSitePos().get()),
                    ownBed.map(BedPairingPass::toPos)));
        }

        Optional<Double> meanBefore = meanBedToJobDistance(village);
        List<BedPairing.Move> moves = BedPairing.plan(sleepers, freeBeds,
                meetingPoint(level, village));
        for (BedPairing.Move move : moves) {
            Resident resident = village.roster().byId(move.residentId()).orElseThrow();
            BlockPos to = toBlockPos(move.to());
            village.roster().put(resident.withBed(to));

            Villager villager = entities.get(move.residentId());
            move.from().map(BedPairingPass::toBlockPos)
                    .ifPresent(from -> releaseTicket(level, from));
            ResidentCensus.claim(level, villager, MemoryModuleType.HOME, to);
        }
        if (!moves.isEmpty()) {
            VillageRegistry.get(level).setDirty();
            // The pairing quality metric: mean bed→job distance, before → after.
            LOGGER.info("home pairing village {}: {} resident(s) re-paired, mean bed->job {} -> {}",
                    village.id().toString().substring(0, 8), moves.size(),
                    format(meanBefore), format(meanBedToJobDistance(village)));
        }
        return moves.size();
    }

    /**
     * The tiebreak anchor for equidistant beds (§5 stretch): the nearest bell
     * POI when the layout has one, else the village center — the environment
     * contract's predicate-plus-fallback chain.
     */
    private static Optional<BedPairing.Pos> meetingPoint(ServerLevel level, Village village) {
        return Optional.of(level.getPoiManager()
                .findClosest(type -> type.is(PoiTypes.MEETING), village.center(),
                        village.radius(), PoiManager.Occupancy.ANY)
                .map(BlockPos::immutable)
                .map(BedPairingPass::toPos)
                .orElseGet(() -> toPos(village.center())));
    }

    private static String format(Optional<Double> mean) {
        return mean.map(d -> String.format("%.1f", d)).orElse("n/a");
    }

    /**
     * Give the vacated bed's POI ticket back, if one is held there — without
     * this the old bed reads occupied forever and never re-enters anyone's
     * free pool. Guarded on occupancy: if the ticket already lapsed (broken
     * bed, death release), there is nothing to give back.
     */
    private static void releaseTicket(ServerLevel level, BlockPos bed) {
        boolean occupied = level.getPoiManager()
                .getInRange(type -> type.is(PoiTypes.HOME), bed, 1,
                        PoiManager.Occupancy.IS_OCCUPIED)
                .anyMatch(poi -> poi.getPos().equals(bed));
        if (occupied) {
            level.getPoiManager().release(bed);
        }
    }

    private static BedPairing.Pos toPos(BlockPos pos) {
        return new BedPairing.Pos(pos.getX(), pos.getY(), pos.getZ());
    }

    private static BlockPos toBlockPos(BedPairing.Pos pos) {
        return new BlockPos(pos.x(), pos.y(), pos.z());
    }

    /** Mean bed→job distance over pairable residents — the pairing quality metric. */
    public static Optional<Double> meanBedToJobDistance(Village village) {
        double total = 0;
        int counted = 0;
        for (Resident resident : village.roster().all()) {
            if (resident.bedPos().isPresent() && resident.jobSitePos().isPresent()) {
                total += toPos(resident.bedPos().get()).dist(toPos(resident.jobSitePos().get()));
                counted++;
            }
        }
        return counted == 0 ? Optional.empty() : Optional.of(total / counted);
    }
}
