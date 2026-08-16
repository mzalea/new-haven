package com.newhaven.core;

import static com.newhaven.core.TreeArtifactCleanupCore.BRANCH;
import static com.newhaven.core.TreeArtifactCleanupCore.GROUND;
import static com.newhaven.core.TreeArtifactCleanupCore.K_LOG;
import static com.newhaven.core.TreeArtifactCleanupCore.LEAF;
import static com.newhaven.core.TreeArtifactCleanupCore.UNKNOWN;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Pure test of the floating-artifact removal rules — no Minecraft world, just a hand-built block map
 * fed through the same flood-fills production uses. Proves the exact guarantee: only branches with no
 * trunk under them and leaves with no ground/trunk support are removed; grounded trees, bushes, offset
 * canopies, and anything reaching an unloaded chunk survive.
 */
class TreeArtifactCleanupTest {

    private static final int RADIUS = 6;

    /** A block world the test fully controls; anything not set is air. */
    private static final class MapWorld implements TreeArtifactCleanupCore.KindSource {
        private final Map<Long, Integer> kinds = new HashMap<>();

        MapWorld put(int x, int y, int z, int kind) {
            kinds.put(TreeArtifactCleanupCore.pack(x, y, z), kind);
            return this;
        }

        @Override
        public int kindAt(int x, int y, int z) {
            return kinds.getOrDefault(TreeArtifactCleanupCore.pack(x, y, z), TreeArtifactCleanupCore.AIR);
        }

        long[] seedsOf(int... wanted) {
            LongArrayList out = new LongArrayList();
            for (Map.Entry<Long, Integer> e : kinds.entrySet()) {
                for (int w : wanted) {
                    if (e.getValue() == w) {
                        out.add((long) e.getKey());
                    }
                }
            }
            return out.toLongArray();
        }
    }

    private static final class Result {
        final LongOpenHashSet removedBranches = new LongOpenHashSet();
        final LongOpenHashSet removedLeaves = new LongOpenHashSet();

        boolean branchRemoved(int x, int y, int z) {
            return removedBranches.contains(TreeArtifactCleanupCore.pack(x, y, z));
        }

        boolean leafRemoved(int x, int y, int z) {
            return removedLeaves.contains(TreeArtifactCleanupCore.pack(x, y, z));
        }
    }

    /** Run the wood pass then the leaf pass exactly as {@code sweep} does, over every seed in the map. */
    private static Result run(MapWorld world) {
        Result r = new Result();
        LongOpenHashSet visitedWood = new LongOpenHashSet();
        LongArrayList removeBranches = new LongArrayList();
        for (long seed : world.seedsOf(BRANCH, K_LOG)) {
            if (!visitedWood.contains(seed)) {
                TreeArtifactCleanupCore.classifyWoodComponent(world, seed, visitedWood, removeBranches);
            }
        }
        LongOpenHashSet orphanBranches = new LongOpenHashSet(removeBranches);
        LongOpenHashSet visitedLeaf = new LongOpenHashSet();
        LongArrayList removeLeaves = new LongArrayList();
        for (long seed : world.seedsOf(LEAF)) {
            if (!visitedLeaf.contains(seed)) {
                TreeArtifactCleanupCore.classifyLeafComponent(world, seed, RADIUS, visitedLeaf, orphanBranches, removeLeaves);
            }
        }
        r.removedBranches.addAll(removeBranches);
        r.removedLeaves.addAll(removeLeaves);
        return r;
    }

    @Test
    void floatingBranchFragment_isRemoved() {
        // Three branch blocks hanging in the air with nothing under them — the reported "sticks in the sky".
        MapWorld w = new MapWorld()
                .put(0, 100, 0, BRANCH)
                .put(1, 100, 0, BRANCH)
                .put(1, 101, 0, BRANCH);
        Result r = run(w);
        assertTrue(r.branchRemoved(0, 100, 0));
        assertTrue(r.branchRemoved(1, 100, 0));
        assertTrue(r.branchRemoved(1, 101, 0));
    }

    @Test
    void groundedTree_isKept() {
        // Branch trunk resting on soil — a real tree, never touched.
        MapWorld w = new MapWorld().put(0, 63, 0, GROUND);
        for (int y = 64; y <= 70; y++) {
            w.put(0, y, 0, BRANCH);
        }
        Result r = run(w);
        for (int y = 64; y <= 70; y++) {
            assertFalse(r.branchRemoved(0, y, 0), "trunk block y=" + y + " must survive");
        }
    }

    @Test
    void leafOnlyBush_isKept() {
        // Leaf cluster sitting on the ground with no log anywhere (a Still Life bush).
        MapWorld w = new MapWorld().put(5, 63, 5, GROUND)
                .put(5, 64, 5, LEAF).put(6, 64, 5, LEAF).put(5, 64, 6, LEAF).put(5, 65, 5, LEAF);
        Result r = run(w);
        assertTrue(r.removedLeaves.isEmpty(), "bush leaves must survive");
    }

    @Test
    void isolatedFloatingLeaf_isRemoved() {
        // A lone leaf in the void, no ground under it and no trunk within radius.
        MapWorld w = new MapWorld().put(0, 100, 0, LEAF).put(0, 100, 1, LEAF);
        Result r = run(w);
        assertTrue(r.leafRemoved(0, 100, 0));
        assertTrue(r.leafRemoved(0, 100, 1));
    }

    @Test
    void canopyOffsetFromLog_isKept() {
        // Leaves floating (air below) but a log trunk sits 3 blocks away — the azalea-over-trunk case.
        MapWorld w = new MapWorld()
                .put(0, 60, 0, GROUND).put(0, 61, 0, K_LOG).put(0, 62, 0, K_LOG).put(0, 63, 0, K_LOG)
                .put(3, 64, 0, LEAF).put(3, 64, 1, LEAF).put(4, 64, 0, LEAF);
        Result r = run(w);
        assertTrue(r.removedLeaves.isEmpty(), "canopy within support radius of a log must survive");
    }

    @Test
    void canopyOnGroundedBranch_isKept() {
        // DT tree: leaves anchored only by a grounded BRANCH (no log at all) within radius.
        MapWorld w = new MapWorld().put(0, 63, 0, GROUND);
        for (int y = 64; y <= 70; y++) {
            w.put(0, y, 0, BRANCH);
        }
        w.put(2, 70, 0, LEAF).put(2, 70, 1, LEAF).put(3, 70, 0, LEAF); // offset crown, air below
        Result r = run(w);
        assertTrue(r.removedLeaves.isEmpty(), "crown near a grounded branch must survive");
        for (int y = 64; y <= 70; y++) {
            assertFalse(r.branchRemoved(0, y, 0));
        }
    }

    @Test
    void leafNearOrphanBranch_isStillRemoved() {
        // A floating leaf next to a floating (orphan) branch: the branch does NOT anchor it, so both go.
        MapWorld w = new MapWorld()
                .put(0, 100, 0, BRANCH).put(1, 100, 0, BRANCH) // orphan branch, air below
                .put(3, 100, 0, LEAF).put(3, 100, 1, LEAF);    // leaf within radius of the orphan branch
        Result r = run(w);
        assertTrue(r.branchRemoved(0, 100, 0), "orphan branch removed");
        assertTrue(r.leafRemoved(3, 100, 0), "leaf anchored only by an orphan branch is not supported");
    }

    @Test
    void branchReachingUnloadedChunk_isKept() {
        // A branch component that touches an unloaded neighbour might connect to a trunk we can't see.
        MapWorld w = new MapWorld()
                .put(0, 100, 0, BRANCH).put(1, 100, 0, BRANCH)
                .put(2, 100, 0, UNKNOWN); // border into an unloaded chunk
        Result r = run(w);
        assertTrue(r.removedBranches.isEmpty(), "border-spanning wood must never be half-deleted");
    }

    @Test
    void leafReachingUnloadedChunk_isKept() {
        // A leaf cluster whose support search would enter an unloaded chunk is kept, to be safe.
        MapWorld w = new MapWorld()
                .put(0, 100, 0, LEAF).put(0, 100, 1, LEAF)
                .put(3, 100, 0, UNKNOWN);
        Result r = run(w);
        assertTrue(r.removedLeaves.isEmpty(), "leaf near unloaded territory is kept");
    }

    @Test
    void leafAnchoredByDetachedGroundedBranch_isKept() {
        // The border case: a leaf fringe whose only trunk is a grounded branch it is NOT connected to
        // (models a DT trunk just across a chunk edge). A non-condemned branch within radius anchors it.
        MapWorld w = new MapWorld().put(10, 63, 10, GROUND).put(10, 64, 10, BRANCH) // standalone grounded trunk
                .put(13, 64, 10, LEAF).put(13, 64, 11, LEAF);                       // fringe 3 away, air below
        Result r = run(w);
        assertTrue(r.removedBranches.isEmpty(), "grounded trunk kept");
        assertTrue(r.removedLeaves.isEmpty(), "fringe anchored by a non-orphan branch is kept");
    }

    @Test
    void separateComponents_areJudgedIndependently() {
        // A grounded tree and, far away, a floating fragment — only the fragment goes.
        MapWorld w = new MapWorld().put(0, 63, 0, GROUND);
        for (int y = 64; y <= 68; y++) {
            w.put(0, y, 0, BRANCH);
        }
        w.put(40, 100, 40, BRANCH).put(41, 100, 40, BRANCH);
        Result r = run(w);
        assertFalse(r.branchRemoved(0, 64, 0), "real tree kept");
        assertTrue(r.branchRemoved(40, 100, 40), "distant fragment removed");
        assertEquals(2, r.removedBranches.size());
    }
}
