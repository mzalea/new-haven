package com.newhaven.hearthfolk.resident;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.newhaven.hearthfolk.resident.BedPairing.Move;
import com.newhaven.hearthfolk.resident.BedPairing.Pos;
import com.newhaven.hearthfolk.resident.BedPairing.Sleeper;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * The home-pairing algorithm (residents design §5): nearest-free-bed
 * preference, the anti-thrash threshold, convergence to a fixed point, and
 * the never-evict rules — beds outside the free pool are simply never
 * assigned, so ambient and fellow-resident claims are safe by construction.
 */
class BedPairingTest {

    private static final UUID A = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    private static final UUID B = UUID.fromString("00000000-0000-0000-0000-00000000000b");

    private static Pos p(int x, int z) {
        return new Pos(x, 0, z);
    }

    /** Re-apply a plan to sleepers, as the pass would. */
    private static List<Sleeper> apply(List<Sleeper> sleepers, List<Move> moves,
                                       Set<Pos> pool) {
        List<Sleeper> out = new ArrayList<>();
        for (Sleeper s : sleepers) {
            Optional<Pos> bed = s.bed();
            for (Move m : moves) {
                if (m.residentId().equals(s.residentId())) {
                    m.from().ifPresent(pool::add);
                    pool.remove(m.to());
                    bed = Optional.of(m.to());
                }
            }
            out.add(new Sleeper(s.residentId(), s.jobSite(), bed));
        }
        return out;
    }

    @Test
    void bedlessResidentClaimsTheNearestFreeBed() {
        List<Move> moves = BedPairing.plan(
                List.of(new Sleeper(A, p(0, 0), Optional.empty())),
                List.of(p(20, 0), p(3, 0), p(10, 0)));
        assertEquals(1, moves.size());
        assertEquals(p(3, 0), moves.get(0).to());
        assertEquals(Optional.empty(), moves.get(0).from());
    }

    @Test
    void meaningfullyCloserBedWinsTheClaim() {
        List<Move> moves = BedPairing.plan(
                List.of(new Sleeper(A, p(0, 0), Optional.of(p(20, 0)))),
                List.of(p(2, 0)));
        assertEquals(1, moves.size());
        assertEquals(p(2, 0), moves.get(0).to());
        assertEquals(Optional.of(p(20, 0)), moves.get(0).from());
    }

    @Test
    void improvementBelowTheThresholdNeverMoves() {
        // 3 blocks closer — under the 4-block bar; churn is not worth it.
        assertTrue(BedPairing.plan(
                List.of(new Sleeper(A, p(0, 0), Optional.of(p(10, 0)))),
                List.of(p(7, 0))).isEmpty());
        // Exactly at the bar moves.
        assertEquals(1, BedPairing.plan(
                List.of(new Sleeper(A, p(0, 0), Optional.of(p(10, 0)))),
                List.of(p(10 - BedPairing.IMPROVEMENT_THRESHOLD_BLOCKS, 0))).size());
    }

    @Test
    void noFreeBedsIsACleanSkip() {
        assertTrue(BedPairing.plan(
                List.of(new Sleeper(A, p(0, 0), Optional.of(p(30, 0))),
                        new Sleeper(B, p(5, 5), Optional.empty())),
                List.of()).isEmpty());
    }

    @Test
    void aBedOutsideTheFreePoolIsNeverAssigned() {
        // The bed at (1,0) is claimed (ambient or fellow resident) — not in the
        // pool, so it must never appear as a move target.
        List<Move> moves = BedPairing.plan(
                List.of(new Sleeper(A, p(0, 0), Optional.empty()),
                        new Sleeper(B, p(0, 0), Optional.empty())),
                List.of(p(6, 0)));
        assertEquals(1, moves.size(), "only one free bed, only one claim");
        assertEquals(p(6, 0), moves.get(0).to());
    }

    @Test
    void aVacatedBedCascadesToALaterResidentInTheSamePass() {
        // A owns (10,0) but a bed at (1,0) is far better for his job at origin;
        // B's job sits right by A's old bed, which frees up mid-pass.
        List<Move> moves = BedPairing.plan(
                List.of(new Sleeper(A, p(0, 0), Optional.of(p(10, 0))),
                        new Sleeper(B, p(10, 1), Optional.empty())),
                List.of(p(1, 0)));
        assertEquals(2, moves.size());
        assertEquals(p(1, 0), moves.get(0).to());
        assertEquals(p(10, 0), moves.get(1).to(), "B claims the bed A vacated");
    }

    @Test
    void planIsAFixedPointAfterOneApplication() {
        List<Sleeper> sleepers = List.of(
                new Sleeper(A, p(0, 0), Optional.of(p(40, 0))),
                new Sleeper(B, p(30, 0), Optional.empty()));
        Set<Pos> pool = new HashSet<>(Set.of(p(2, 0), p(28, 0), p(15, 0)));

        List<Move> first = BedPairing.plan(sleepers, pool);
        List<Sleeper> after = apply(sleepers, first, pool);
        assertTrue(BedPairing.plan(after, pool).isEmpty(),
                "re-planning the pass's own output must plan nothing");
    }

    @Test
    void samePairingEveryNightNoSwapLoops() {
        // Two residents, two equidistant-ish beds: whatever the pass picks, it
        // must pick the same thing again and never trade beds back and forth.
        List<Sleeper> sleepers = List.of(
                new Sleeper(A, p(0, 0), Optional.of(p(0, 10))),
                new Sleeper(B, p(0, 0), Optional.of(p(10, 0))));
        Set<Pos> pool = new HashSet<>();
        List<Sleeper> night = sleepers;
        for (int i = 0; i < 3; i++) {
            List<Move> moves = BedPairing.plan(night, pool);
            assertTrue(moves.isEmpty(), "night " + i + " swapped equidistant beds");
        }
    }

    @Test
    void deterministicSameInputSamePlan() {
        List<Sleeper> sleepers = List.of(
                new Sleeper(A, p(0, 0), Optional.empty()),
                new Sleeper(B, p(0, 0), Optional.empty()));
        // Two beds at the same distance from both jobs: the tie must break the
        // same way every time (lowest position first), regardless of pool order.
        List<Move> one = BedPairing.plan(sleepers, List.of(p(0, 5), p(5, 0)));
        List<Move> two = BedPairing.plan(sleepers, List.of(p(5, 0), p(0, 5)));
        assertEquals(one, two, "free-bed input order must not change the plan");
        assertEquals(p(0, 5), one.get(0).to(), "ties break toward the lowest bed position");
    }

    @Test
    void meetingPointBreaksExactDistanceTies() {
        // Two beds exactly 5 blocks from the job; the meeting point sits by
        // (5,0), so the social side wins over the plain lowest-position rule.
        List<Move> moves = BedPairing.plan(
                List.of(new Sleeper(A, p(0, 0), Optional.empty())),
                List.of(p(0, 5), p(5, 0)),
                Optional.of(p(6, 0)));
        assertEquals(1, moves.size());
        assertEquals(p(5, 0), moves.get(0).to(),
                "the tie must break toward the meeting point");
        // Without a meeting point the same tie breaks toward the lowest position.
        assertEquals(p(0, 5), BedPairing.plan(
                List.of(new Sleeper(A, p(0, 0), Optional.empty())),
                List.of(p(0, 5), p(5, 0))).get(0).to());
    }

    @Test
    void residentKeepsHisBedWhenItIsAlreadyTheBest() {
        assertTrue(BedPairing.plan(
                List.of(new Sleeper(A, p(0, 0), Optional.of(p(1, 0)))),
                List.of(p(5, 0), p(9, 9))).isEmpty());
    }
}
