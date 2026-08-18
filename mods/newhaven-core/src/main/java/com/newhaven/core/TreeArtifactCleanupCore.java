package com.newhaven.core;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;

/**
 * The floating-tree-artifact removal rules, with no Minecraft type of any kind, so they can be
 * unit-tested against a hand-built block map (see {@code TreeArtifactCleanupTest}). {@link
 * TreeArtifactCleanup} supplies the live world through {@link KindSource} and applies the decisions;
 * every judgment about what is debris lives here.
 *
 * <p>Blocks are classified into six {@link #AIR kinds}; positions are packed to {@code long} with the
 * same bit layout Minecraft's {@code BlockPos.asLong} uses, so keys are interchangeable with the caller.
 */
final class TreeArtifactCleanupCore {

    // Block kinds. Vertical neighbours never cross a chunk, so only horizontal exploration hits UNKNOWN
    // (an unloaded neighbour chunk we must not force-load).
    static final int AIR = 0, LEAF = 1, BRANCH = 2, K_LOG = 3, GROUND = 4, UNKNOWN = 5;

    // A single flood-fill larger than this is a real megastructure, not debris — a defensive backstop.
    static final int MAX_COMPONENT = 8192;

    private static final int[][] NEI = {
            {1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}
    };

    private TreeArtifactCleanupCore() {}

    /** Reads the kind at a world position; production is a live-chunk view, the test a fixed map. */
    interface KindSource {
        int kindAt(int x, int y, int z);
    }

    // Self-contained (x,y,z)<->long packing matching BlockPos.asLong's layout (X/Z 26 bits, Y 12).
    static long pack(int x, int y, int z) {
        return ((long) (x & 0x3FFFFFF) << 38) | ((long) (z & 0x3FFFFFF) << 12) | (y & 0xFFF);
    }

    static int ux(long p) {
        return (int) (p >> 38);
    }

    static int uz(long p) {
        return (int) (p << 26 >> 38);
    }

    static int uy(long p) {
        return (int) (p << 52 >> 52);
    }

    /** Flood a {@code {branch,log}} component; if it isn't grounded (and doesn't reach an unloaded
     *  chunk) its branch blocks are debris — collected into {@code removeBranches}. */
    static void classifyWoodComponent(KindSource grid, long seed, LongOpenHashSet visited,
                                      LongArrayList removeBranches) {
        LongArrayList comp = new LongArrayList();
        LongArrayList branches = new LongArrayList();
        LongArrayList stack = new LongArrayList();
        stack.add(seed);
        visited.add(seed);
        boolean grounded = false;
        boolean touchesUnknown = false;
        boolean capped = false;
        while (!stack.isEmpty()) {
            long p = stack.removeLong(stack.size() - 1);
            int x = ux(p), y = uy(p), z = uz(p);
            comp.add(p);
            int self = grid.kindAt(x, y, z);
            if (self == K_LOG) {
                grounded = true;
            } else if (self == BRANCH) {
                branches.add(p);
                if (grid.kindAt(x, y - 1, z) == GROUND) {
                    grounded = true; // branch resting on soil = trunk base
                }
            }
            if (comp.size() > MAX_COMPONENT) {
                capped = true;
                break;
            }
            for (int[] d : NEI) {
                int nx = x + d[0], ny = y + d[1], nz = z + d[2];
                int nk = grid.kindAt(nx, ny, nz);
                if (nk == UNKNOWN) {
                    touchesUnknown = true;
                    continue;
                }
                if (nk != BRANCH && nk != K_LOG) {
                    continue;
                }
                long np = pack(nx, ny, nz);
                if (visited.add(np)) {
                    stack.add(np);
                }
            }
        }
        if (!grounded && !touchesUnknown && !capped) {
            removeBranches.addAll(branches); // floating wood with no trunk under it
        }
        // Grounded / border-touching branches are simply left in place; the leaf pass treats any branch
        // that is NOT in removeBranches as a valid anchor, so a trunk just across a chunk edge still
        // supports its overhanging leaves even though this flood never reached it.
    }

    /** Flood a leaf cluster; keep it if grounded, within {@code radius} of a trunk, or reaching an
     *  unloaded chunk. Otherwise its leaves are debris. */
    static void classifyLeafComponent(KindSource grid, long seed, int radius, LongOpenHashSet visited,
                                      LongOpenHashSet orphanBranches, LongArrayList removeLeaves) {
        LongArrayList comp = new LongArrayList();
        LongArrayList stack = new LongArrayList();
        stack.add(seed);
        visited.add(seed);
        boolean grounded = false;
        boolean touchesUnknown = false;
        boolean capped = false;
        while (!stack.isEmpty()) {
            long p = stack.removeLong(stack.size() - 1);
            int x = ux(p), y = uy(p), z = uz(p);
            comp.add(p);
            if (grid.kindAt(x, y - 1, z) == GROUND) {
                grounded = true;
            }
            if (comp.size() > MAX_COMPONENT) {
                capped = true;
                break;
            }
            for (int[] d : NEI) {
                int nx = x + d[0], ny = y + d[1], nz = z + d[2];
                int nk = grid.kindAt(nx, ny, nz);
                if (nk == UNKNOWN) {
                    touchesUnknown = true;
                    continue;
                }
                if (nk != LEAF) {
                    continue;
                }
                long np = pack(nx, ny, nz);
                if (visited.add(np)) {
                    stack.add(np);
                }
            }
        }
        if (grounded || touchesUnknown || capped) {
            return; // bush, or reaches unknown territory — keep
        }
        if (supportedByTrunk(grid, comp, radius, orphanBranches)) {
            return;
        }
        removeLeaves.addAll(comp);
    }

    /** True if any leaf in {@code comp} has a trunk within Chebyshev {@code radius} — a log, or any
     *  branch that is not itself a confirmed orphan (so a grounded trunk just across a chunk edge, which
     *  the wood flood never reached, still counts). If the search reaches an unloaded chunk before
     *  finding support, err on the side of keeping. */
    static boolean supportedByTrunk(KindSource grid, LongArrayList comp, int radius,
                                    LongOpenHashSet orphanBranches) {
        boolean sawUnknown = false;
        for (long p : comp) {
            int cx = ux(p), cy = uy(p), cz = uz(p);
            for (int dy = -radius; dy <= radius; dy++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    for (int dx = -radius; dx <= radius; dx++) {
                        int x = cx + dx, y = cy + dy, z = cz + dz;
                        int k = grid.kindAt(x, y, z);
                        if (k == K_LOG) {
                            return true;
                        }
                        if (k == BRANCH && !orphanBranches.contains(pack(x, y, z))) {
                            return true; // a branch we did not condemn = a real, anchored trunk
                        }
                        if (k == UNKNOWN) {
                            sawUnknown = true;
                        }
                    }
                }
            }
        }
        return sawUnknown; // support might sit in an unloaded neighbour — keep to be safe
    }
}
