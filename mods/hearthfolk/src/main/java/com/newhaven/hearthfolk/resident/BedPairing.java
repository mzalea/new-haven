package com.newhaven.hearthfolk.resident;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeSet;
import java.util.UUID;

/**
 * The pure home-pairing algorithm (residents design §5): residents should
 * sleep in the bed that makes sense for their job, so the nightly pass prefers
 * the free bed nearest each resident's job site. No Minecraft types —
 * unit-tests without booting the game.
 *
 * <p>Candidates are only <em>free</em> beds and the resident's own claimed
 * bed. Beds claimed by other residents or by ambient villagers never enter the
 * pool, so nobody is ever evicted (environment contract: the pass improves
 * pairings, it never takes). A bed a resident vacates returns to the pool
 * mid-pass, so one pass can cascade improvements.
 *
 * <p>Stability: sleepers are visited in roster order and ties break toward the
 * lowest bed position, so the same input always yields the same pairing. A
 * claimed resident only moves when the best free bed is at least
 * {@value #IMPROVEMENT_THRESHOLD_BLOCKS} blocks closer to his job than his own
 * bed — marginal differences never cause churn. The pass sweeps until
 * quiescent and provably terminates: every move either beds a bedless sleeper
 * (at most once each) or shortens that sleeper's bed→job distance by at least
 * the threshold, and distances are bounded below by zero, so the number of
 * moves is finite and re-running the pass on its own output plans nothing.
 */
public final class BedPairing {

    /**
     * A re-pairing must bring the bed at least this many blocks closer to the
     * job site (roughly a room's width) — the anti-thrash bar for "strictly
     * better".
     */
    public static final int IMPROVEMENT_THRESHOLD_BLOCKS = 4;

    /** A block position without Minecraft types; ordered for deterministic ties. */
    public record Pos(int x, int y, int z) implements Comparable<Pos> {

        public double dist(Pos other) {
            double dx = x - other.x;
            double dy = y - other.y;
            double dz = z - other.z;
            return Math.sqrt(dx * dx + dy * dy + dz * dz);
        }

        @Override
        public int compareTo(Pos o) {
            int c = Integer.compare(x, o.x);
            if (c != 0) {
                return c;
            }
            c = Integer.compare(y, o.y);
            return c != 0 ? c : Integer.compare(z, o.z);
        }
    }

    /** One pairing candidate: a resident with a job site and maybe a bed. */
    public record Sleeper(UUID residentId, Pos jobSite, Optional<Pos> bed) {}

    /** One planned claim change; {@code from} empty means a first claim. */
    public record Move(UUID residentId, Optional<Pos> from, Pos to) {}

    private BedPairing() {}

    /**
     * Plan the night's re-pairings. {@code sleepers} must be in roster order
     * (the deterministic visit order); {@code freeBeds} are beds claimed by
     * nobody. {@code meetingPoint} breaks exact distance ties toward the
     * village's social center (bell, else village center) — of two equally
     * close beds, the resident prefers the one nearer the square. Returns one
     * coalesced move per resident whose bed changed — empty when the current
     * pairing is already a fixed point.
     */
    public static List<Move> plan(List<Sleeper> sleepers, Collection<Pos> freeBeds) {
        return plan(sleepers, freeBeds, Optional.empty());
    }

    public static List<Move> plan(List<Sleeper> sleepers, Collection<Pos> freeBeds,
                                  Optional<Pos> meetingPoint) {
        TreeSet<Pos> pool = new TreeSet<>(freeBeds);
        Map<UUID, Optional<Pos>> current = new LinkedHashMap<>();
        Map<UUID, Pos> jobs = new LinkedHashMap<>();
        for (Sleeper sleeper : sleepers) {
            current.put(sleeper.residentId(), sleeper.bed());
            jobs.put(sleeper.residentId(), sleeper.jobSite());
        }

        boolean moved = true;
        while (moved) {
            moved = false;
            for (Map.Entry<UUID, Optional<Pos>> entry : current.entrySet()) {
                Pos job = jobs.get(entry.getKey());
                Pos best = nearest(pool, job, meetingPoint);
                if (best == null) {
                    continue; // no free beds: clean skip, sleeps where he already does
                }
                Optional<Pos> own = entry.getValue();
                if (own.isPresent()
                        && best.dist(job) + IMPROVEMENT_THRESHOLD_BLOCKS > own.get().dist(job)) {
                    continue; // not meaningfully closer — never thrash
                }
                own.ifPresent(pool::add);
                pool.remove(best);
                entry.setValue(Optional.of(best));
                moved = true;
            }
        }

        List<Move> moves = new ArrayList<>();
        for (Sleeper sleeper : sleepers) {
            Optional<Pos> ended = current.get(sleeper.residentId());
            if (ended.isPresent() && !ended.equals(sleeper.bed())) {
                moves.add(new Move(sleeper.residentId(), sleeper.bed(), ended.get()));
            }
        }
        return moves;
    }

    /**
     * The pool bed nearest the job. Exact ties (integer squared distances)
     * break toward the meeting point when one is known, then toward the
     * lowest bed position — deterministic either way.
     */
    private static Pos nearest(TreeSet<Pos> pool, Pos job, Optional<Pos> meetingPoint) {
        Pos best = null;
        long bestDistSq = Long.MAX_VALUE;
        for (Pos bed : pool) {
            long d = distSq(bed, job);
            if (d < bestDistSq
                    || (d == bestDistSq && meetingPoint.isPresent()
                            && distSq(bed, meetingPoint.get())
                                    < distSq(best, meetingPoint.get()))) {
                best = bed;
                bestDistSq = d;
            }
        }
        return best;
    }

    private static long distSq(Pos a, Pos b) {
        long dx = a.x() - b.x();
        long dy = a.y() - b.y();
        long dz = a.z() - b.z();
        return dx * dx + dy * dy + dz * dz;
    }
}
